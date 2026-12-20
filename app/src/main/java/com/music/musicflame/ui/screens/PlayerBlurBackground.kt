package com.music.musicflame.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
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
// Fuente (prioridad): a) carátula de la canción (blur + color extraído) > b) imagen de fondo (propia o global) > c) neutro.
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
    onCustomBgFailed: () -> Unit,
    // ACORDE necesita el fondo difuminado aunque Ajustes esté en "Clásico".
    forceBlur: Boolean = false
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

    return remember(mode, customBg, global, coverModel, coverFailed, forceBlur) {
        when {
            mode != PlayerBackgroundMode.BLUR && !forceBlur -> null
            // Prioridad: carátula > imagen de fondo (propia o global) > neutro.
            coverModel != null && !coverFailed -> PlayerBlurSource.Cover(coverModel) { coverFailed = true }
            customBg != null -> PlayerBlurSource.Custom(customBg) { currentOnCustomBgFailed() }
            global != null -> global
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

// Carátula: se carga diminuta (64 px) y se estira a pantalla completa; el blur la suaviza.
// Además se extrae su color dominante y se usa como degradado de fondo (se anima al cambiar de canción).
@Composable
private fun BlurredCover(source: PlayerBlurSource.Cover) {
    val context = LocalContext.current
    val request = remember(source.model) {
        ImageRequest.Builder(context)
            .data(source.model)
            .size(64, 64)
            .scale(Scale.FILL)
            .allowHardware(false) // necesario para poder leer los píxeles y sacar el color
            .crossfade(false)
            .build()
    }
    var dominant by remember(source.model) { mutableStateOf<Color?>(null) }
    val fallback = MaterialTheme.colorScheme.surface
    val tint by animateColorAsState(
        targetValue = dominant ?: fallback,
        animationSpec = tween(durationMillis = 500),
        label = "playerBlurTint"
    )
    Box(modifier = Modifier.fillMaxSize()) {
        // Capa 1: color extraído de la carátula (degradado vertical, más oscuro abajo).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(tint, tint.copy(red = tint.red * 0.45f, green = tint.green * 0.45f, blue = tint.blue * 0.45f))
                    )
                )
        )
        // Capa 2: la propia carátula difuminada.
        AsyncImage(
            model = request,
            imageLoader = SharedAlbumArtImageLoader.get(context),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().alpha(0.85f).blur(32.dp),
            contentScale = ContentScale.Crop,
            onSuccess = { state ->
                val bmp = (state.result.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null) dominant = dominantColorOf(bmp)
            },
            onError = { source.onFailed() }
        )
        // Capa 3: scrim para que controles y texto se lean bien.
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
    }
}

/**
 * Color "protagonista" de la carátula: promedio de una versión 16x16 donde los píxeles más
 * saturados/brillantes pesan más (así no sale un gris sucio). Se limita brillo/saturación para
 * que quede bien detrás de texto blanco. null si no se pudo leer la imagen.
 */
private fun dominantColorOf(bitmap: Bitmap): Color? = try {
    val src = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    val small = Bitmap.createScaledBitmap(src, 16, 16, true)
    val hsv = FloatArray(3)
    var r = 0.0; var g = 0.0; var b = 0.0; var total = 0.0
    for (y in 0 until 16) for (x in 0 until 16) {
        val px = small.getPixel(x, y)
        android.graphics.Color.colorToHSV(px, hsv)
        val w = 0.05 + hsv[1] * hsv[2]
        r += android.graphics.Color.red(px) * w
        g += android.graphics.Color.green(px) * w
        b += android.graphics.Color.blue(px) * w
        total += w
    }
    if (total <= 0.0) null else {
        val avg = android.graphics.Color.rgb((r / total).toInt(), (g / total).toInt(), (b / total).toInt())
        android.graphics.Color.colorToHSV(avg, hsv)
        Color.hsv(hsv[0], (hsv[1] * 1.15f).coerceIn(0f, 1f), hsv[2].coerceIn(0.35f, 0.8f))
    }
} catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
    null
}
