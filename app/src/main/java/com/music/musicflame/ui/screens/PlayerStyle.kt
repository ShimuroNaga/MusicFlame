@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

// ═════════════════════════════════════════════════════════════════════════════
//  ESTILOS DEL REPRODUCTOR EXPANDIDO (Ajustes > Apariencia > "Estilo del reproductor expandido")
//  CLASSIC es el de siempre y lo sigue dibujando FullScreenPlayer.kt tal cual. Los demás viven
//  en PlayerStylePulso / Acorde / FullCover / Retro / Vinyl.kt y reciben PlayerStyleParams.
// ═════════════════════════════════════════════════════════════════════════════

enum class PlayerStyle {
    CLASSIC, PULSO, ACORDE, FULL_COVER, RETRO, VINYL;

    companion object {
        // Los nombres viejos (METROLIST / BITCHORD / IPOD) se migran para no perder el estilo guardado.
        fun fromName(name: String?): PlayerStyle {
            val n = when (name) {
                "METROLIST" -> "PULSO"
                "BITCHORD" -> "ACORDE"
                "IPOD" -> "RETRO"
                else -> name
            }
            return values().firstOrNull { it.name == n } ?: CLASSIC
        }
    }
}

/** Estado compartido (Ajustes lo escribe, FullScreenPlayer lo lee) para que el cambio se vea al instante. */
object PlayerStyleHolder {
    private var holder: MutableState<PlayerStyle>? = null

    fun state(repo: com.music.musicflame.data.SettingsRepository): MutableState<PlayerStyle> {
        val current = holder
        if (current != null) return current
        return mutableStateOf(repo.getPlayerStyle()).also { holder = it }
    }
}

/**
 * Todo lo que hoy recibe el Column de la vista normal de FullScreenPlayer, empaquetado para
 * pasárselo igual a cada estilo. No hay lógica nueva acá: son las mismas referencias de siempre.
 */
@Stable
internal class PlayerStyleParams(
    val song: Song,
    val playerManager: MusicPlayerManager,
    val isPlaying: Boolean,
    val isFavorite: Boolean,
    val onCollapse: () -> Unit,
    val onPlayPause: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onSkipNext: () -> Unit,
    val onSkipPrevious: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val onSongListChange: (List<Song>) -> Unit,
    val pagerState: PagerState,
    val effectiveSongList: List<Song>,
    val coverStyle: PlayerCoverStyle,
    val effectiveHasBg: Boolean,
    val adaptiveContentColor: Color,
    val currentPositionMsState: MutableLongState,
    val isDraggingState: MutableState<Boolean>,
    val highlightsActive: Boolean,
    val momentsCtl: PlayerMoments,
    val displaySettings: PlayerDisplaySettings,
    val equalizer: PlayerEqualizerSettings,
    val hasRecordAudioPermission: Boolean,
    val showLyricsState: MutableState<Boolean>,
    val showQueueScreenState: MutableState<Boolean>,
    val showEqChooserState: MutableState<Boolean>
)

@Composable
internal fun PlayerStyleContent(style: PlayerStyle, p: PlayerStyleParams) {
    when (style) {
        PlayerStyle.CLASSIC -> Unit // lo dibuja FullScreenPlayer (Column original)
        PlayerStyle.PULSO -> PlayerStylePulso(p)
        PlayerStyle.ACORDE -> PlayerStyleAcorde(p)
        PlayerStyle.FULL_COVER -> PlayerStyleFullCover(p)
        PlayerStyle.RETRO -> PlayerStyleRetro(p)
        PlayerStyle.VINYL -> PlayerStyleVinyl(p)
    }
}

/** Padding horizontal/vertical que FullScreenPlayer aplica al contenido (FULL_COVER lo quita para ir de borde a borde). */
internal val PlayerContentHPad = 24.dp

// ───────────────────────── Datos de formato (MediaExtractor) ─────────────────────────

internal class AudioFormatInfo(
    /** Códec cuando se puede saber (MP3, FLAC, AAC, ALAC, OPUS...); si no, la extensión del archivo. */
    val codecLabel: String,
    /** Extensión del archivo en mayúsculas (M4A, MP3, FLAC...). */
    val containerLabel: String,
    val sampleRateHz: Int?
) {
    val sampleRateText: String?
        get() = sampleRateHz?.takeIf { it > 0 }?.let {
            if (it % 1000 == 0) "${it / 1000} kHz" else String.format(Locale.US, "%.1f kHz", it / 1000.0)
        }

    /** "44.1 kHz · M4A" (o solo el formato si no hay frecuencia). */
    val infoText: String get() = listOfNotNull(sampleRateText, containerLabel.takeIf { it.isNotBlank() }).joinToString(" · ")
}

private fun codecLabelFor(mime: String, fallback: String): String = when (mime.lowercase(Locale.ROOT)) {
    "audio/mpeg" -> "MP3"
    "audio/flac" -> "FLAC"
    "audio/alac" -> "ALAC"
    "audio/mp4a-latm" -> "AAC"
    "audio/opus" -> "OPUS"
    "audio/vorbis" -> "OGG"
    "audio/raw" -> "WAV"
    else -> fallback
}

private fun readAudioFormatInfo(context: Context, path: String): AudioFormatInfo? {
    if (path.isBlank()) return null
    val extractor = MediaExtractor()
    return try {
        if (path.startsWith("content://")) extractor.setDataSource(context, Uri.parse(path), null)
        else extractor.setDataSource(path)
        val ext = path.substringAfterLast('.', "").uppercase(Locale.ROOT).takeIf { it.length in 2..5 } ?: ""
        var result: AudioFormatInfo? = null
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (!mime.startsWith("audio/")) continue
            val rate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else null
            result = AudioFormatInfo(codecLabelFor(mime, ext), ext, rate)
            break
        }
        result
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        null
    } finally {
        try { extractor.release() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
    }
}

/** Formato/frecuencia de la canción actual, leídos fuera del hilo principal. null = no se pudo leer (no mostrar nada). */
@Composable
internal fun rememberAudioFormatInfo(song: Song): AudioFormatInfo? {
    val context = LocalContext.current
    val info = produceState<AudioFormatInfo?>(initialValue = null, song.id, song.path) {
        value = null
        value = withContext(Dispatchers.IO) { readAudioFormatInfo(context, song.path) }
    }
    return info.value
}

// ───────────────────────── Botones reutilizables (misma lógica que PlayerActionRow) ─────────────────────────

@Composable
internal fun StyleIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    boxSize: Dp = 48.dp
) {
    IconButton(onClick = onClick, modifier = modifier.size(boxSize)) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun StyleHideButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    StyleIconButton(
        onClick = p.onCollapse,
        icon = Icons.Filled.KeyboardArrowDown,
        contentDescription = stringResource(R.string.fp_hide_player),
        tint = tint,
        iconSize = 36.dp,
        modifier = modifier
    )
}

@Composable
internal fun StyleCycleButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    IconButton(onClick = { p.playerManager.toggleCycleMode() }, modifier = modifier.size(48.dp)) {
        Icon(
            painter = painterResource(id = com.music.musicflame.ui.icons.styledRes(androidx.compose.ui.platform.LocalContext.current, p.playerManager.cycleIconRes)),
            contentDescription = stringResource(R.string.fp_play_mode),
            tint = if (p.playerManager.cycleMode.value != 0) MaterialTheme.colorScheme.primary else tint
        )
    }
}

@Composable
internal fun StylePlaylistButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    StyleIconButton(
        onClick = p.onAddToPlaylist,
        icon = Icons.Filled.PlaylistAdd,
        contentDescription = stringResource(R.string.fp_add_playlist),
        tint = tint,
        modifier = modifier
    )
}

/** MOMENTO: toque = marcar inicio/fin; mantener = guardar los últimos 15 s (igual que en la fila clásica). */
@Composable
internal fun StyleMomentButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    val moments by p.momentsCtl.momentsState
    val markStartMs by p.momentsCtl.markStartState
    val marking = markStartMs != null
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = { p.momentsCtl.onMomentTap() },
                onLongClick = { p.momentsCtl.onMomentLongPress() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (marking || moments.isNotEmpty()) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
            contentDescription = stringResource(R.string.fp_moment),
            tint = if (marking) MaterialTheme.colorScheme.primary
            else tint.copy(alpha = if (p.highlightsActive) 0.38f else 1f)
        )
    }
}

/** HIGHLIGHTS: toque = activar/desactivar; mantener = administrar todos los momentos. */
@Composable
internal fun StyleHighlightsButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = { p.momentsCtl.toggleHighlights(p.effectiveSongList, p.onSongListChange) },
                onLongClick = { p.momentsCtl.showAllMomentsDialogState.value = true }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = stringResource(R.string.fp_highlights),
            tint = if (p.highlightsActive) MaterialTheme.colorScheme.primary else tint
        )
    }
}

@Composable
internal fun StyleFavoriteButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    StyleIconButton(
        onClick = p.onToggleFavorite,
        icon = if (p.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        contentDescription = stringResource(R.string.fp_favorite),
        tint = if (p.isFavorite) MaterialTheme.colorScheme.primary else tint,
        modifier = modifier,
        iconSize = 28.dp
    )
}

@Composable
internal fun StyleEqButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    StyleIconButton(
        onClick = { p.showEqChooserState.value = true },
        icon = Icons.Filled.Equalizer,
        contentDescription = stringResource(R.string.fp_equalizer),
        tint = tint,
        modifier = modifier
    )
}

@Composable
internal fun StyleLyricsButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    StyleIconButton(
        onClick = { p.showLyricsState.value = true },
        icon = Icons.Filled.Lyrics,
        contentDescription = stringResource(R.string.fp_lyrics),
        tint = tint,
        modifier = modifier
    )
}

@Composable
internal fun StyleQueueButton(p: PlayerStyleParams, tint: Color = p.adaptiveContentColor, modifier: Modifier = Modifier) {
    StyleIconButton(
        onClick = { p.showQueueScreenState.value = true },
        icon = Icons.Filled.QueueMusic,
        contentDescription = stringResource(R.string.q_title),
        tint = tint,
        modifier = modifier
    )
}

// ───────────────────────── Piezas compartidas de layout ─────────────────────────

/** PlayerCoverPager (el de siempre) en modo "solo carátula": mismos gestos, mismo cache de imágenes. */
@Composable
internal fun ColumnScope.StyleCover(
    p: PlayerStyleParams,
    coverSize: Dp? = null,
    coverFill: Boolean = false,
    shapeOverride: Shape? = null
) {
    PlayerCoverPager(
        pagerState = p.pagerState,
        effectiveSongList = p.effectiveSongList,
        coverStyle = p.coverStyle,
        effectiveHasBg = p.effectiveHasBg,
        adaptiveContentColor = p.adaptiveContentColor,
        coverSize = coverSize,
        showTitleArtist = false,
        coverFill = coverFill,
        shapeOverride = shapeOverride
    )
}

/** Ocupa el espacio sobrante (weight 1) y dibuja una carátula cuadrada que siempre cabe, sin importar el alto. */
@Composable
internal fun ColumnScope.StyleCoverArea(p: PlayerStyleParams, widthFraction: Float = 1f) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
        val side = minOf(maxWidth * widthFraction, maxHeight)
        Column(modifier = Modifier.fillMaxSize()) {
            StyleCover(p, coverSize = side)
        }
    }
}

/** PlayerProgressSection (barra + tira de Momentos) con las opciones de estilo. */
@Composable
internal fun StyleProgress(
    p: PlayerStyleParams,
    showTimes: Boolean = true,
    thin: Boolean = true,
    remaining: Boolean = false,
    accent: Color? = null,
    bottomSpacing: Dp = 8.dp,
    contentColor: Color = p.adaptiveContentColor
) {
    PlayerProgressSection(
        playerManager = p.playerManager,
        song = p.song,
        currentPositionMsState = p.currentPositionMsState,
        adaptiveContentColor = contentColor,
        highlightsActive = p.highlightsActive,
        momentsCtl = p.momentsCtl,
        displaySettings = p.displaySettings,
        isDraggingState = p.isDraggingState,
        showTimes = showTimes,
        thin = thin,
        remainingMode = remaining,
        accentColor = accent,
        bottomSpacing = bottomSpacing
    )
}

/**
 * Anillo del ecualizador (círculo pulsante / ondas concéntricas) alrededor del botón de play/pausa.
 * Con [pillSize] (botón no circular, como la píldora de PULSO) los aros siguen la forma del botón.
 */
@Composable
internal fun StyleHalo(
    p: PlayerStyleParams,
    baseSize: Dp,
    modifier: Modifier = Modifier,
    pillSize: androidx.compose.ui.unit.DpSize? = null,
    content: @Composable () -> Unit = {}
) {
    PlayerPlayPauseHalo(
        isPlaying = p.isPlaying,
        hasRecordAudioPermission = p.hasRecordAudioPermission,
        playerManager = p.playerManager,
        eq = p.equalizer,
        modifier = modifier,
        baseSize = baseSize,
        ringOverflows = true,
        pillSize = pillSize,
        content = content
    )
}

internal fun styleTotalDuration(p: PlayerStyleParams): Long =
    if (p.playerManager.duration > 0) p.playerManager.duration else p.song.duration

/** Texto de tiempo que lee la posición ACÁ adentro (así solo este texto se recompone en cada tick). */
@Composable
internal fun StylePositionText(
    positionState: State<Long>,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 12.sp,
    fontFamily: FontFamily? = null,
    format: (Long) -> String = { formatDuration(it) }
) {
    Text(
        text = format(positionState.value),
        fontSize = fontSize,
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = modifier
    )
}

/** Etiqueta de formato NO interactiva (ej. "FLAC"). */
@Composable
internal fun StyleFormatChip(text: String, color: Color, modifier: Modifier = Modifier, fontFamily: FontFamily? = null) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = fontFamily,
        color = color,
        maxLines = 1,
        modifier = modifier
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

/** Color de texto sobre una imagen con scrim oscuro: casi blanco, teñido con el primario del tema. */
@Composable
internal fun rememberOverlayTextColor(): Color = lerp(MaterialTheme.colorScheme.primary, Color.White, 0.92f)
