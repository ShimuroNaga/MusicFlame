@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R
import com.music.musicflame.ui.components.AlbumArt
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * RETRO (siempre en vertical): flecha de ocultar en la esquina (sin marco: el contorno del boceto era el celular), una pantalla
 * con la carátula SIN blur (y el ecualizador elegido dibujado adentro), título/barra/tiempos y debajo la rueda.
 * La rueda se divide en TANTOS sectores como botones haya (la lista de WheelItem, cada uno con su
 * ángulo) y el botón central hace play/pausa. Siguiente y anterior quedan EXACTO a la derecha y a la
 * izquierda del botón central. Los ángulos, el dibujo y el área táctil se recalculan solos desde esa lista.
 */
@Composable
internal fun PlayerStyleRetro(p: PlayerStyleParams) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // La rueda necesita ≥240dp de diámetro para que el sector más angosto (36°) mida ≥48dp de arco.
        val wheelSize = minOf(maxWidth - 32.dp, 290.dp, maxHeight - 330.dp).coerceAtLeast(240.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Flecha de ocultar: en la esquina, como siempre.
            Row(modifier = Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                StyleHideButton(p, modifier = Modifier.offset(x = (-8).dp))
            }
            RetroScreen(p, modifier = Modifier.weight(1f).fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            RetroInfo(p)
            Spacer(modifier = Modifier.height(8.dp))
            RetroWheel(p, size = wheelSize)
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

// ───────────────────────── Pantalla (carátula + ecualizador) ─────────────────────────

@Composable
private fun RetroScreen(p: PlayerStyleParams, modifier: Modifier) {
    val shape = RoundedCornerShape(if (LocalUseRoundCorners.current) 16.dp else 2.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.Black)
            .border(2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), shape)
    ) {
        // Carátula sin blur, llenando toda la pantalla.
        Column(modifier = Modifier.fillMaxSize()) {
            StyleCover(p, coverFill = true, shapeOverride = RectangleShape)
        }
        // Ecualizador elegido, adaptado al tamaño de la pantalla (las barras/stickmen se apoyan abajo).
        // effectiveHasBg = true: sin el degradado de difuminado, que no pinta nada sobre una carátula.
        PlayerMirroredTopRow(p.equalizer, false)
        PlayerEqualizerLayers(
            eq = p.equalizer,
            showLyrics = false,
            isPlaying = p.isPlaying,
            hasRecordAudioPermission = p.hasRecordAudioPermission,
            playerManager = p.playerManager,
            effectiveHasBg = true,
            bgColor = Color.Transparent
        )
    }
}

/** Título, artista, barra de progreso y tiempos, entre la pantalla y la rueda. */
@Composable
private fun RetroInfo(p: PlayerStyleParams) {
    val fg = MaterialTheme.colorScheme.onSurface
    val mono = FontFamily.Monospace
    val queue = p.playerManager.queue.ifEmpty { p.effectiveSongList }
    val index = queue.indexOfFirst { it.id == p.song.id }
    val total = styleTotalDuration(p)

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = p.song.title,
            fontFamily = mono, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = fg,
            textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().basicMarquee(velocity = (-30).dp)
        )
        Text(
            text = p.song.artist,
            fontFamily = mono, fontSize = 13.sp, color = fg.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        StyleProgress(p, showTimes = false, thin = true, bottomSpacing = 0.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StylePositionText(p.currentPositionMsState, fg.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = mono)
            if (index >= 0) {
                Text(
                    text = stringResource(R.string.retro_track_of, index + 1, queue.size),
                    fontFamily = mono, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg.copy(alpha = 0.8f)
                )
            }
            StylePositionText(
                p.currentPositionMsState, fg.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = mono,
                format = { pos -> "-" + formatDuration((total - pos).coerceAtLeast(0L)) }
            )
        }
    }
}

// ───────────────────────── Rueda ─────────────────────────

/** [sweep] = grados que ocupa el sector en la rueda; la suma de todos tiene que dar 360. */
private class WheelItem(
    val sweep: Float,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val content: @Composable (Color) -> Unit
)

@Composable
private fun RetroWheel(p: PlayerStyleParams, size: Dp) {
    val primary = MaterialTheme.colorScheme.primary
    val moments by p.momentsCtl.momentsState
    val markStartMs by p.momentsCtl.markStartState
    val marking = markStartMs != null

    // Sentido horario empezando en "siguiente", que queda EXACTO a la derecha del botón central; "anterior"
    // queda EXACTO a la izquierda. 10 sectores de 36°: abajo 4, arriba 4 (eq, ciclo, letra, cola).
    // La flecha de ocultar NO va en la rueda: vive en la esquina del cuerpo del Retro.
    val items = listOf(
        WheelItem(sweep = 36f, onClick = p.onSkipNext) { c ->
            Icon(Icons.Filled.SkipNext, stringResource(R.string.fp_next), tint = c, modifier = Modifier.size(28.dp))
        },
        WheelItem(sweep = 36f, onClick = p.onToggleFavorite) { c ->
            Icon(
                if (p.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                stringResource(R.string.fp_favorite),
                tint = if (p.isFavorite) primary else c,
                modifier = Modifier.size(22.dp)
            )
        },
        WheelItem(sweep = 36f, onClick = p.onAddToPlaylist) { c ->
            Icon(Icons.Filled.PlaylistAdd, stringResource(R.string.fp_add_playlist), tint = c, modifier = Modifier.size(22.dp))
        },
        WheelItem(
            sweep = 36f,
            onClick = { p.momentsCtl.onMomentTap() },
            onLongClick = { p.momentsCtl.onMomentLongPress() }
        ) { c ->
            Icon(
                if (marking || moments.isNotEmpty()) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                stringResource(R.string.fp_moment),
                tint = if (marking) primary else c.copy(alpha = if (p.highlightsActive) 0.38f else 1f),
                modifier = Modifier.size(22.dp)
            )
        },
        WheelItem(
            sweep = 36f,
            onClick = { p.momentsCtl.toggleHighlights(p.effectiveSongList, p.onSongListChange) },
            onLongClick = { p.momentsCtl.showAllMomentsDialogState.value = true }
        ) { c ->
            Icon(
                Icons.Filled.AutoAwesome,
                stringResource(R.string.fp_highlights),
                tint = if (p.highlightsActive) primary else c,
                modifier = Modifier.size(22.dp)
            )
        },
        WheelItem(sweep = 36f, onClick = p.onSkipPrevious) { c ->
            Icon(Icons.Filled.SkipPrevious, stringResource(R.string.fp_previous), tint = c, modifier = Modifier.size(28.dp))
        },
        WheelItem(sweep = 36f, onClick = { p.showEqChooserState.value = true }) { c ->
            Icon(Icons.Filled.Equalizer, stringResource(R.string.fp_equalizer), tint = c, modifier = Modifier.size(22.dp))
        },
        WheelItem(sweep = 36f, onClick = { p.playerManager.toggleCycleMode() }) { c ->
            Icon(
                painterResource(id = com.music.musicflame.ui.icons.styledRes(androidx.compose.ui.platform.LocalContext.current, p.playerManager.cycleIconRes)),
                stringResource(R.string.fp_play_mode),
                tint = if (p.playerManager.cycleMode.value != 0) primary else c,
                modifier = Modifier.size(22.dp)
            )
        },
        WheelItem(sweep = 36f, onClick = { p.showLyricsState.value = true }) { c ->
            Icon(Icons.Filled.Lyrics, stringResource(R.string.fp_lyrics), tint = c, modifier = Modifier.size(22.dp))
        },
        WheelItem(sweep = 36f, onClick = { p.showQueueScreenState.value = true }) { c ->
            Icon(Icons.Filled.QueueMusic, stringResource(R.string.q_title), tint = c, modifier = Modifier.size(22.dp))
        }
    )

    val count = items.size
    // Ángulo de inicio de cada sector (0° = derecha, horario); el sector 0 (siguiente) queda centrado a 0°.
    val starts = FloatArray(count)
    var acc = -items[0].sweep / 2f
    for (k in 0 until count) {
        starts[k] = acc
        acc += items[k].sweep
    }
    val gapDeg = 2.5f
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val outerR = sizePx / 2f
    val innerR = outerR * 0.40f
    val midR = (outerR + innerR) / 2f
    val ringWidth = outerR - innerR
    val ringColor = MaterialTheme.colorScheme.surfaceVariant
    val pressedColor = primary.copy(alpha = 0.35f)
    val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
    val currentItems by rememberUpdatedState(items)
    var pressed by remember { mutableIntStateOf(-1) }

    // Qué sector toca el dedo (o -1 si cae en el centro / fuera de la rueda).
    fun hit(x: Float, y: Float): Int {
        val dx = x - outerR
        val dy = y - outerR
        val r = sqrt(dx * dx + dy * dy)
        if (r < innerR || r > outerR) return -1
        val deg = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() // 0 = derecha, positivo = horario
        val rel = ((deg - starts[0]) % 360f + 360f) % 360f
        var edge = 0f
        for (k in 0 until count) {
            edge += items[k].sweep
            if (rel < edge) return k
        }
        return count - 1
    }

    val centerDiameter = with(density) { ((innerR - 4.dp.toPx()) * 2f).toDp() }

    Box(
        modifier = Modifier
            .size(size)
            .pointerInput(sizePx, count) {
                detectTapGestures(
                    onPress = { offset ->
                        pressed = hit(offset.x, offset.y)
                        tryAwaitRelease()
                        pressed = -1
                    },
                    onTap = { offset ->
                        val i = hit(offset.x, offset.y)
                        if (i >= 0) currentItems[i].onClick()
                    },
                    onLongPress = { offset ->
                        val i = hit(offset.x, offset.y)
                        if (i >= 0) currentItems[i].onLongClick?.invoke()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = ringWidth - 4.dp.toPx()
            val arcSize = Size(midR * 2f, midR * 2f)
            val topLeft = Offset(outerR - midR, outerR - midR)
            for (i in 0 until count) {
                val start = starts[i] + gapDeg / 2f
                val sweep = items[i].sweep
                drawArc(
                    color = ringColor,
                    startAngle = start,
                    sweepAngle = sweep - gapDeg,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
                if (pressed == i) {
                    drawArc(
                        color = pressedColor,
                        startAngle = start,
                        sweepAngle = sweep - gapDeg,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )
                }
            }
        }

        // Aro del ecualizador (círculo pulsante / ondas): detrás de los íconos y del botón central.
        StyleHalo(p, baseSize = centerDiameter)

        // Cada contenido va en el centro de su sector (sin captar toques: los resuelve hit()).
        items.forEachIndexed { i, item ->
            val angle = Math.toRadians((starts[i] + item.sweep / 2f).toDouble())
            val dx = (midR * cos(angle)).roundToInt()
            val dy = (midR * sin(angle)).roundToInt()
            Box(
                modifier = Modifier.offset { IntOffset(dx, dy) },
                contentAlignment = Alignment.Center
            ) {
                item.content(iconTint)
            }
        }

        // Botón central: play / pausa.
        RetroWheelSeccion2(p, size)
    }
}

@Composable
private fun RetroWheelSeccion2(
    p: PlayerStyleParams,
    size: Dp,
) {
    val primary = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val outerR = sizePx / 2f
    val innerR = outerR * 0.40f
    val centerDiameter = with(density) { ((innerR - 4.dp.toPx()) * 2f).toDp() }
    Surface(
        onClick = p.onPlayPause,
        shape = CircleShape,
        color = primary,
        modifier = Modifier.size(centerDiameter)
    ) {
        RetroWheelSeccion1(p)
    }
}

@Composable
private fun RetroWheelSeccion1(
    p: PlayerStyleParams,
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = if (p.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (p.isPlaying) stringResource(R.string.fp_pause) else stringResource(R.string.fp_play),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(40.dp)
        )
    }
}
