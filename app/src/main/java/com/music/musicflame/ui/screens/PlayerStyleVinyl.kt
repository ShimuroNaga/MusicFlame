@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.AlbumArtShapeType
import com.music.musicflame.R
import com.music.musicflame.ui.components.AlbumArt
import kotlin.math.cos
import kotlin.math.sin

/**
 * VINYL (siempre en vertical): disco arriba y controles abajo. El disco gira mientras suena y se frena
 * en pausa; el brazo se mueve de afuera hacia adentro según posición / duración.
 */
@Composable
internal fun PlayerStyleVinyl(p: PlayerStyleParams) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VinylTurntable(p, modifier = Modifier.weight(1f).fillMaxWidth())
            VinylControls(p, modifier = Modifier.fillMaxWidth())
        }
        // Ocultar reproductor, encima de todo.
        StyleHideButton(p, modifier = Modifier.align(Alignment.TopStart).offset(x = (-12).dp))
    }
}

/** Plato: disco que gira + brazo. El cuadrado de dibujo es el mayor que cabe en el espacio disponible. */
@Composable
private fun VinylTurntable(p: PlayerStyleParams, modifier: Modifier) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(modifier = Modifier.size(side)) {
            VinylDisc(p, modifier = Modifier.align(Alignment.Center).size(side * 0.92f))
            VinylTonearm(p, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun VinylDisc(p: PlayerStyleParams, modifier: Modifier) {
    // Giro continuo con rememberInfiniteTransition. En pausa se congela el ángulo (frozen) y al
    // reanudar se continúa desde ahí (resume), así el disco no salta de posición.
    com.music.musicflame.data.TrackAnimation("Giro del vinilo: vinylSpin")
    val infinite = rememberInfiniteTransition(label = "vinylSpin")
    val spin = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinylAngle"
    )
    var frozen by remember { mutableFloatStateOf(0f) }
    var resume by remember { mutableFloatStateOf(0f) }
    val playing = p.isPlaying
    LaunchedEffect(playing) {
        if (playing) resume = (((frozen - spin.value) % 360f) + 360f) % 360f
        else frozen = (spin.value + resume) % 360f
    }

    val vinylBlack = Color(0xFF111114)
    BoxWithConstraints(
        modifier = modifier
            .graphicsLayer { rotationZ = if (playing) (spin.value + resume) % 360f else frozen }
            .clip(CircleShape)
            .background(vinylBlack)
            .drawBehind {
                val r = size.minDimension / 2f
                var f = 0.40f
                while (f < 0.98f) {
                    drawCircle(Color.White.copy(alpha = 0.06f), radius = r * f, style = Stroke(width = 1.dp.toPx()))
                    f += 0.035f
                }
                drawCircle(Color.White.copy(alpha = 0.12f), radius = r * 0.985f, style = Stroke(width = 1.5.dp.toPx()))
            },
        contentAlignment = Alignment.Center
    ) {
        // Etiqueta central: la carátula recortada en círculo.
        AlbumArt(
            albumArtUri = p.song.albumArtUri,
            size = maxWidth * 0.44f,
            cornerRadius = 8.dp,
            shape = AlbumArtShapeType.CIRCLE,
            filePath = p.song.path,
            isCustomCover = p.song.hasCustomCover
        )
        // Agujero del eje.
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
        )
    }
}

/** Brazo: ángulo proporcional a posición / duración (5° = surco exterior, 32° = surco interior). */
@Composable
private fun VinylTonearm(p: PlayerStyleParams, modifier: Modifier) {
    val total = styleTotalDuration(p)
    val positionState = p.currentPositionMsState
    val armColor = p.adaptiveContentColor
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    val headColor = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val s = size.minDimension
        // La posición se lee ACÁ (fase de dibujo): cada tick solo redibuja el brazo.
        val progress = if (total > 0) (positionState.longValue.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        val angle = Math.toRadians((5f + 27f * progress).toDouble())
        val pivot = Offset(size.width * 0.88f, size.height * 0.08f)
        val length = s * 0.72f
        val needle = Offset(
            pivot.x - length * sin(angle).toFloat(),
            pivot.y + length * cos(angle).toFloat()
        )
        val head = Offset(
            pivot.x - length * 0.88f * sin(angle).toFloat(),
            pivot.y + length * 0.88f * cos(angle).toFloat()
        )
        drawCircle(baseColor, radius = s * 0.07f, center = pivot)
        drawLine(armColor.copy(alpha = 0.9f), pivot, needle, strokeWidth = s * 0.018f, cap = StrokeCap.Round)
        drawLine(headColor, head, needle, strokeWidth = s * 0.04f, cap = StrokeCap.Round)
        drawCircle(armColor.copy(alpha = 0.9f), radius = s * 0.035f, center = pivot)
    }
}

@Composable
private fun VinylControls(p: PlayerStyleParams, modifier: Modifier) {
    val formatInfo = rememberAudioFormatInfo(p.song)
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = p.song.title,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = p.adaptiveContentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().basicMarquee(velocity = (-30).dp)
            )
            Text(
                text = p.song.artist,
                fontSize = 16.sp,
                color = p.adaptiveContentColor.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Etiqueta de formato no interactiva (si MediaExtractor falla, no se muestra).
        val label = formatInfo?.codecLabel
        if (!label.isNullOrBlank()) {
            StyleFormatChip(label, p.adaptiveContentColor.copy(alpha = 0.8f))
        }

        StyleProgress(p, showTimes = true, thin = true, bottomSpacing = 0.dp)

        // Fila 1 · transporte: anterior · play/pausa (con el aro del ecualizador) · siguiente.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleIconButton(
                onClick = p.onSkipPrevious,
                icon = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(R.string.fp_previous),
                tint = p.adaptiveContentColor,
                iconSize = 36.dp,
                boxSize = 56.dp
            )
            StyleHalo(p, baseSize = 64.dp) {
                Surface(
                    onClick = p.onPlayPause,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (p.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (p.isPlaying) stringResource(R.string.fp_pause) else stringResource(R.string.fp_play),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
            StyleIconButton(
                onClick = p.onSkipNext,
                icon = Icons.Filled.SkipNext,
                contentDescription = stringResource(R.string.fp_next),
                tint = p.adaptiveContentColor,
                iconSize = 36.dp,
                boxSize = 56.dp
            )
        }

        // Fila 2 (5): favorito · ciclo · playlist · momentos · highlights.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleFavoriteButton(p)
            StyleCycleButton(p)
            StylePlaylistButton(p)
            StyleMomentButton(p)
            StyleHighlightsButton(p)
        }

        // Fila 3: letra · cola · ecualizador.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleLyricsButton(p)
            StyleQueueButton(p)
            StyleEqButton(p)
        }
    }
}
