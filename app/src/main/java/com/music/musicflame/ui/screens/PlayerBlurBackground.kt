package com.music.musicflame.ui.screens

import android.content.Context
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.music.musicflame.data.FullPlayerBgConfig
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.data.Song
import com.music.musicflame.ui.components.PlayerBackgroundMode
import com.music.musicflame.ui.components.PlayerBackgroundModeHolder
import com.music.musicflame.ui.components.SharedAlbumArtImageLoader
import com.music.musicflame.ui.components.embeddedArtUriFor

// --- FONDO "BLUR" DEL REPRODUCTOR EXPANDIDO ---
// Fuente (prioridad): a) imagen de fondo del reproductor (propia o global) > b) carátula > c) neutro.
// minSdk = 31, así que Modifier.blur() siempre tiene efecto (no hace falta chequear la versión).

/**
 * Fuente del difuminado. La igualdad (equals) decide cuándo hay crossfade: la imagen de fondo
 * es fija, así que cambiar de canción NO cambia la fuente y no anima nada; la carátula sí cambia
 * con la canción. Los callbacks de error no cuentan para la igualdad.
 */
@Immutable
internal sealed interface PlayerBlurSource {
    class Custom(val config: FullPlayerBgConfig, val onFailed: () -> Unit) : PlayerBlurSource {
        override fun equals(other: Any?) = other is Custom && other.config == config
        override fun hashCode() = config.hashCode()
    }

    data class Global(val uri: String, val brightness: Float) : PlayerBlurSource

    class Cover(val model: Any, val onFailed: () -> Unit) : PlayerBlurSource {
        override fun equals(other: Any?) = other is Cover && other.model == model
        override fun hashCode() = model.hashCode()
    }

    data object Neutral : PlayerBlurSource
}

/** null = modo Clásico (el reproductor se dibuja exactamente como antes). */
@Composable
internal fun rememberPlayerBlurSource(
    context: Context,
    song: Song,
    customBg: FullPlayerBgConfig?,
    hasBackgroundImage: Boolean,
    onCustomBgFailed: () -> Unit
): PlayerBlurSource? {
    val repo = remember { SettingsRepository(context) }
    val mode = PlayerBackgroundModeHolder.state(repo).value
    val currentOnCustomBgFailed by rememberUpdatedState(onCustomBgFailed)

    // Fondo global: se lee una sola vez al abrir el reproductor (igual que el fondo propio).
    val global = remember(hasBackgroundImage) {
        if (!hasBackgroundImage) null
        else (repo.getPlayerGifUri() ?: repo.getBackgroundImageUri())
            ?.let { PlayerBlurSource.Global(it, repo.getBackgroundBrightness()) }
    }

    // Misma resolución de carátula que el pager (PlayerCover.kt): personalizada, luego la embebida del archivo.
    val coverModel: Any? = remember(song.id, song.albumArtUri, song.path, song.hasCustomCover) {
        when {
            song.hasCustomCover && song.albumArtUri != null -> song.albumArtUri
            song.path.isNotEmpty() -> embeddedArtUriFor(song.path)
            !song.hasCustomCover && song.albumArtUri != null -> song.albumArtUri
            else -> null
        }
    }
    var coverFailed by remember(coverModel) { mutableStateOf(false) }

    return remember(mode, customBg, global, coverModel, coverFailed) {
        when {
            mode != PlayerBackgroundMode.BLUR -> null
            customBg != null -> PlayerBlurSource.Custom(customBg) { currentOnCustomBgFailed() }
            global != null -> global
            coverModel != null && !coverFailed -> PlayerBlurSource.Cover(coverModel) { coverFailed = true }
            else -> PlayerBlurSource.Neutral
        }
    }
}

@Composable
internal fun PlayerBlurBackground(source: PlayerBlurSource) {
    Crossfade(
        targetState = source,
        modifier = Modifier.fillMaxSize(),
        animationSpec = tween(durationMillis = 500),
        label = "playerBlurBackground"
    ) { target ->
        when (target) {
            // a) Fondo propio del reproductor: misma capa de siempre (imagen + brillo + scrim), con blur.
            is PlayerBlurSource.Custom -> FullPlayerCustomBackground(
                config = target.config,
                onLoadFailed = target.onFailed,
                blurRadius = 20.dp
            )
            is PlayerBlurSource.Global -> BlurredGlobalImage(target)
            is PlayerBlurSource.Cover -> BlurredCover(target)
            PlayerBlurSource.Neutral -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            )
        }
    }
}

// a) Fondo global: copia difuminada de la imagen/GIF de MainContent, con su brillo, su scrim (0.2)
// y el oscurecimiento (0.65) que el reproductor Clásico ya ponía encima de ese fondo.
@Composable
private fun BlurredGlobalImage(source: PlayerBlurSource.Global) {
    val context = LocalContext.current
    val request = remember(source.uri) {
        ImageRequest.Builder(context)
            .data(source.uri)
            .decoderFactory(
                if (Build.VERSION.SDK_INT >= 28) coil.decode.ImageDecoderDecoder.Factory()
                else coil.decode.GifDecoder.Factory()
            )
            .build()
    }
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(20.dp),
            contentScale = ContentScale.Crop
        )
        FullPlayerBgBrightnessLayer(brightness = source.brightness)
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.2f)))
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)))
    }
}

// b) Carátula: se carga diminuta (64 px) y se estira a pantalla completa; el blur la suaviza.
@Composable
private fun BlurredCover(source: PlayerBlurSource.Cover) {
    val context = LocalContext.current
    val request = remember(source.model) {
        ImageRequest.Builder(context)
            .data(source.model)
            .size(64, 64)
            .scale(Scale.FILL)
            .crossfade(false)
            .build()
    }
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = request,
            imageLoader = SharedAlbumArtImageLoader.get(context),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(24.dp),
            contentScale = ContentScale.Crop,
            onError = { source.onFailed() }
        )
        // Scrim para que controles y texto se lean bien.
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
    }
}
