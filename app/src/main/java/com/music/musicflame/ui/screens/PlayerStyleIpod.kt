@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R
import com.music.musicflame.ui.components.AlbumArt
import com.music.musicflame.ui.components.AudioVisualizerBars
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * IPOD (siempre en vertical): pantalla LCD arriba y debajo una rueda circular.
 * La rueda se divide en TANTOS sectores como botones haya (la lista de WheelItem) y el botón
 * central hace play/pausa. Para agregar o quitar un botón basta tocar esa lista: los ángulos,
 * el dibujo y el área táctil se recalculan solos.
 */
@Composable
internal fun PlayerStyleIpod(p: PlayerStyleParams) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // La rueda necesita ≥240dp de diámetro para que cada sector (11) mida ≥48dp de arco.
        val wheelSize = minOf(maxWidth - 16.dp, 300.dp, maxHeight - 200.dp).coerceAtLeast(240.dp)
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IpodScreen(p, modifier = Modifier.weight(1f).fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))
            IpodWheel(p, size = wheelSize)
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

// ───────────────────────── Pantalla LCD ─────────────────────────

@Composable
private fun IpodScreen(p: PlayerStyleParams, modifier: Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    // LCD oscuro y texto claro, ambos derivados del primario del tema.
    val lcdBg = lerp(primary, Color.Black, 0.88f)
    val lcdFg = lerp(primary, Color.White, 0.78f)
    val mono = FontFamily.Monospace
    val shape = RoundedCornerShape(if (LocalUseRoundCorners.current) 14.dp else 2.dp)

    val formatInfo = rememberAudioFormatInfo(p.song)
    val clock = rememberClockText()
    val battery = rememberBatteryPercent()

    val queue = p.playerManager.queue.ifEmpty { p.effectiveSongList }
    val index = queue.indexOfFirst { it.id == p.song.id }
    val nextSong = if (index >= 0) queue.getOrNull(index + 1) else null
    val total = styleTotalDuration(p)

    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(lcdBg)
            .border(2.dp, lcdFg.copy(alpha = 0.35f), shape)
            .padding(10.dp)
    ) {
        // Si el LCD queda bajito se ocultan el espectro y "SIGUIENTE" (no se aprieta nada).
        val compact = maxHeight < 206.dp
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Estado · hora · batería
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (p.isPlaying) stringResource(R.string.ipod_state_play) else stringResource(R.string.ipod_state_pause),
                    fontFamily = mono, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lcdFg
                )
                Text(text = clock, fontFamily = mono, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lcdFg)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (battery != null) {
                        Text(text = "$battery%", fontFamily = mono, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lcdFg)
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IpodBatteryIcon(battery, lcdFg)
                }
            }

            // Carátula pequeña + título / artista / formato
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumArt(
                    albumArtUri = p.song.albumArtUri,
                    size = 72.dp,
                    cornerRadius = 8.dp,
                    shape = LocalAlbumArtShape.current,
                    filePath = p.song.path,
                    isCustomCover = p.song.hasCustomCover
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = p.song.title,
                        fontFamily = mono, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lcdFg,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(velocity = (-30).dp)
                    )
                    Text(
                        text = p.song.artist,
                        fontFamily = mono, fontSize = 12.sp, color = lcdFg.copy(alpha = 0.8f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    val label = formatInfo?.codecLabel
                    if (!label.isNullOrBlank()) {
                        StyleFormatChip(label, lcdFg, fontFamily = mono)
                    }
                }
            }

            if (!compact) {
                IpodSpectrum(p, lcdFg, Modifier.fillMaxWidth().height(36.dp))
            }

            StyleProgress(p, showTimes = false, thin = true, accent = lcdFg, bottomSpacing = 0.dp, contentColor = lcdFg)

            // Transcurrido · Pista N / total · restante
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StylePositionText(p.currentPositionMsState, lcdFg, fontSize = 11.sp, fontFamily = mono)
                if (index >= 0) {
                    Text(
                        text = stringResource(R.string.ipod_track_of, index + 1, queue.size),
                        fontFamily = mono, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = lcdFg
                    )
                }
                StylePositionText(
                    p.currentPositionMsState, lcdFg, fontSize = 11.sp, fontFamily = mono,
                    format = { pos -> "-" + formatDuration((total - pos).coerceAtLeast(0L)) }
                )
            }

            if (!compact && nextSong != null) {
                Text(
                    text = stringResource(R.string.ipod_next_up, nextSong.title),
                    fontFamily = mono, fontSize = 11.sp, color = lcdFg.copy(alpha = 0.8f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Barras del visualizador actual; sin permiso RECORD_AUDIO se dibujan barras estáticas bajas. */
@Composable
private fun IpodSpectrum(p: PlayerStyleParams, color: Color, modifier: Modifier) {
    val barCount = 20
    if (p.hasRecordAudioPermission) {
        AudioVisualizerBars(
            audioSessionId = p.playerManager.audioSessionId.value,
            isPlaying = p.isPlaying,
            hasRecordAudioPermission = true,
            color = color,
            modifier = modifier,
            barCount = barCount
        )
    } else {
        Canvas(modifier = modifier) {
            val barWidth = size.width / (barCount * 1.5f)
            val spacing = barWidth * 0.5f
            for (i in 0 until barCount) {
                val h = size.height * (0.10f + 0.08f * ((i * 7) % 5) / 4f)
                drawRect(
                    color = color,
                    topLeft = Offset(i * (barWidth + spacing), size.height - h),
                    size = Size(barWidth, h)
                )
            }
        }
    }
}

@Composable
private fun IpodBatteryIcon(percent: Int?, color: Color) {
    Canvas(modifier = Modifier.size(width = 22.dp, height = 11.dp)) {
        val stroke = 1.5.dp.toPx()
        val nub = 2.dp.toPx()
        val bodyW = size.width - nub
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(bodyW - stroke, size.height - stroke),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(width = stroke)
        )
        if (percent != null) {
            val pad = stroke + 1.dp.toPx()
            val fullW = bodyW - pad * 2f
            drawRect(
                color = color,
                topLeft = Offset(pad, pad),
                size = Size(fullW * (percent.coerceIn(0, 100) / 100f), size.height - pad * 2f)
            )
        }
        drawRect(color = color, topLeft = Offset(bodyW, size.height * 0.3f), size = Size(nub, size.height * 0.4f))
    }
}

@Composable
private fun rememberClockText(): String {
    val context = LocalContext.current
    val format = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    val text = produceState(initialValue = format.format(Date()), format) {
        while (true) {
            value = format.format(Date())
            delay(10_000)
        }
    }
    return text.value
}

@Composable
private fun rememberBatteryPercent(): Int? {
    val context = LocalContext.current
    val percent = produceState<Int?>(initialValue = null, context) {
        while (true) {
            // Con receiver null, registerReceiver devuelve el último broadcast "sticky" sin registrar nada.
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            value = if (level >= 0 && scale > 0) level * 100 / scale else null
            delay(30_000)
        }
    }
    return percent.value
}

// ───────────────────────── Rueda ─────────────────────────

private class WheelItem(
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val content: @Composable (Color) -> Unit
)

@Composable
private fun IpodWheel(p: PlayerStyleParams, size: Dp) {
    val primary = MaterialTheme.colorScheme.primary
    val moments by p.momentsCtl.momentsState
    val markStartMs by p.momentsCtl.markStartState
    val marking = markStartMs != null

    // Sentido horario empezando arriba. Quedan: MENU arriba, siguiente ≈ derecha, anterior ≈ izquierda.
    val items = listOf(
        WheelItem(onClick = p.onCollapse) { c ->
            Text(stringResource(R.string.ipod_menu), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c)
        },
        WheelItem(onClick = { p.showLyricsState.value = true }) { c ->
            Icon(Icons.Filled.Lyrics, stringResource(R.string.fp_lyrics), tint = c, modifier = Modifier.size(22.dp))
        },
        WheelItem(onClick = { p.showQueueScreenState.value = true }) { c ->
            Icon(Icons.Filled.QueueMusic, stringResource(R.string.q_title), tint = c, modifier = Modifier.size(22.dp))
        },
        WheelItem(onClick = p.onSkipNext) { c ->
            Icon(Icons.Filled.SkipNext, stringResource(R.string.fp_next), tint = c, modifier = Modifier.size(26.dp))
        },
        WheelItem(onClick = p.onToggleFavorite) { c ->
            Icon(
                if (p.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                stringResource(R.string.fp_favorite),
                tint = if (p.isFavorite) primary else c,
                modifier = Modifier.size(22.dp)
            )
        },
        WheelItem(onClick = p.onAddToPlaylist) { c ->
            Icon(Icons.Filled.PlaylistAdd, stringResource(R.string.fp_add_playlist), tint = c, modifier = Modifier.size(22.dp))
        },
        WheelItem(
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
        WheelItem(onClick = p.onSkipPrevious) { c ->
            Icon(Icons.Filled.SkipPrevious, stringResource(R.string.fp_previous), tint = c, modifier = Modifier.size(26.dp))
        },
        WheelItem(onClick = { p.showEqChooserState.value = true }) { c ->
            Icon(Icons.Filled.Equalizer, stringResource(R.string.fp_equalizer), tint = c, modifier = Modifier.size(22.dp))
        },
        WheelItem(onClick = { p.playerManager.toggleCycleMode() }) { c ->
            Icon(
                painterResource(id = p.playerManager.cycleIconRes),
                stringResource(R.string.fp_play_mode),
                tint = if (p.playerManager.cycleMode.value != 0) primary else c,
                modifier = Modifier.size(22.dp)
            )
        }
    )

    val count = items.size
    val sweep = 360f / count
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
        val shifted = ((deg + 90f + sweep / 2f) % 360f + 360f) % 360f
        return (shifted / sweep).toInt().coerceIn(0, count - 1)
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
                val start = -90f + i * sweep - sweep / 2f + gapDeg / 2f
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
            val angle = Math.toRadians((-90f + i * sweep).toDouble())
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
        Surface(
            onClick = p.onPlayPause,
            shape = CircleShape,
            color = primary,
            modifier = Modifier.size(centerDiameter)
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
    }
}
