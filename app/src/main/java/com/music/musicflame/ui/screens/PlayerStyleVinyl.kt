@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.AlbumArtShapeType
import com.music.musicflame.R
import com.music.musicflame.ui.components.AlbumArt
import kotlin.math.cos
import kotlin.math.sin

/**
 * VINYL (tocadiscos): el disco es la propia carátula (picture disc) con surcos translúcidos encima, grande y
 * asomando por el borde izquierdo; brazo a la derecha que avanza según posición / duración. El disco gira
 * solo mientras suena. No pinta ningún fondo propio: se ve el fondo normal de la app (o la imagen/GIF/blur
 * que el usuario haya elegido). Controles ordenados en dos líneas: transporte + grupo de accesos.
 * FullScreenPlayer le quita el padding lateral a este estilo (como FULL_COVER) para que el disco pueda salirse.
 *
 * Fusión con el diseño anterior: se conserva el lenguaje de tocadiscos clásico (etiqueta central con eje, brazo con
 * cabezal del color del tema, sombra del plato) y se suma un reflejo de luz fijo que no gira con el disco.
 */
@Composable
internal fun PlayerStyleVinyl(p: PlayerStyleParams) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Disco en la esquina superior izquierda: caja de proporción fija (ya no ocupa todo el alto sobrante),
            // así los controles quedan pegados debajo y el ecualizador gráfico del fondo queda libre abajo.
            VinylTurntable(p, modifier = Modifier.fillMaxWidth().aspectRatio(1.05f))
            VinylControls(p, modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerContentHPad))
        }
        // Ocultar reproductor, sobre un círculo translúcido para que se lea sobre la carátula.
        StyleHideButton(
            p,
            tint = rememberOverlayTextColor(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp, top = 4.dp)
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f), CircleShape)
        )
    }
}

/** Plato: disco grande que se sale por la izquierda + brazo a la derecha. */
@Composable
private fun VinylTurntable(p: PlayerStyleParams, modifier: Modifier) {
    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val w = maxWidth
        val h = maxHeight
        val diameter = minOf(w * 1.3f, h)
        // Borde derecho del disco al 86% del ancho; el centro queda a la izquierda y parte del disco se recorta.
        val discX = w * 0.86f - diameter
        val discY = 0.dp // pegado arriba (antes centrado en vertical)
        val discModifier = Modifier
            .requiredSize(diameter)
            .offset(x = discX, y = discY)
        // Sombra del plato (fija, no gira): da profundidad al disco sobre cualquier fondo.
        Box(modifier = discModifier.shadow(16.dp, CircleShape, clip = false))
        VinylDisc(p, modifier = discModifier)
        // Reflejo de luz fijo encima del disco giratorio (como un disco real bajo una lámpara).
        VinylSheen(modifier = discModifier)
        VinylTonearm(p, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun VinylDisc(p: PlayerStyleParams, modifier: Modifier) {
    // Giro con Animatable: mientras suena da vueltas de 6 s; en pausa la animación se cancela y el disco queda
    // quieto donde estaba (no gasta nada en pausa y al reanudar sigue desde el mismo ángulo).
    val angle = remember { Animatable(0f) }
    val playing = p.isPlaying
    LaunchedEffect(playing) {
        if (playing) {
            while (true) {
                val remaining = 360f - angle.value
                angle.animateTo(360f, tween((6000 * remaining / 360f).toInt().coerceAtLeast(1), easing = LinearEasing))
                angle.snapTo(0f)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .graphicsLayer { rotationZ = angle.value }
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        // La carátula ocupa TODO el disco (picture disc).
        AlbumArt(
            albumArtUri = p.song.albumArtUri,
            size = maxWidth,
            cornerRadius = 0.dp,
            shape = AlbumArtShapeType.CIRCLE,
            filePath = p.song.path,
            isCustomCover = p.song.hasCustomCover
        )
        // Surcos translúcidos + borde + agujero del eje, encima de la carátula y girando con ella.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            var f = 0.30f
            while (f < 0.97f) {
                drawCircle(Color.White.copy(alpha = 0.16f), radius = r * f, style = Stroke(width = 1.dp.toPx()))
                f += 0.045f
            }
            drawCircle(Color.White.copy(alpha = 0.35f), radius = r * 0.985f, style = Stroke(width = 2.dp.toPx()))
            // Etiqueta central (anillo oscuro translúcido) + agujero del eje, como en el vinilo clásico.
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = r * 0.16f)
            drawCircle(Color.White.copy(alpha = 0.30f), radius = r * 0.16f, style = Stroke(width = 1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.045f)
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = r * 0.045f, style = Stroke(width = 1.dp.toPx()))
        }
    }
}

/** Reflejo de luz: dos destellos opuestos que NO giran (el disco gira por debajo). */
@Composable
private fun VinylSheen(modifier: Modifier) {
    Canvas(modifier = modifier.clip(CircleShape)) {
        val shine = Color.White.copy(alpha = 0.14f)
        val clear = Color.Transparent
        drawCircle(
            brush = Brush.sweepGradient(
                0.00f to clear, 0.07f to shine, 0.14f to clear,
                0.50f to clear, 0.57f to shine, 0.64f to clear,
                1.00f to clear
            )
        )
    }
}

/** Brazo: ángulo proporcional a posición / duración (9° = surco exterior, 24° = surco interior). */
@Composable
private fun VinylTonearm(p: PlayerStyleParams, modifier: Modifier) {
    val total = styleTotalDuration(p)
    val positionState = p.currentPositionMsState
    val armColor = Color(0xFFE6E6EA)
    val baseColor = Color(0xFF2A2A2E)
    // Cabezal con el color del tema (como el diseño anterior), para que combine con el resto de la app.
    val headColor = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // La posición se lee ACÁ (fase de dibujo): cada tick solo redibuja el brazo.
        val progress = if (total > 0) (positionState.longValue.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        val angle = Math.toRadians((9f + 15f * progress).toDouble())
        val pivot = Offset(w * 0.93f, h * 0.06f)
        // Largo: la aguja cae sobre el surco exterior al principio y avanza hacia adentro.
        val length = h * 0.72f
        val needle = Offset(
            pivot.x - length * sin(angle).toFloat(),
            pivot.y + length * cos(angle).toFloat()
        )
        val head = Offset(
            pivot.x - length * 0.90f * sin(angle).toFloat(),
            pivot.y + length * 0.90f * cos(angle).toFloat()
        )
        // Sombra suave del brazo sobre el disco.
        val sh = Offset(w * 0.006f, h * 0.010f)
        drawLine(Color.Black.copy(alpha = 0.25f), pivot + sh, needle + sh, strokeWidth = w * 0.018f, cap = StrokeCap.Round)
        // Base redondeada y pivote.
        drawRoundRect(
            baseColor,
            topLeft = Offset(pivot.x - w * 0.07f, pivot.y - h * 0.035f),
            size = androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.10f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.05f)
        )
        drawLine(armColor, pivot, needle, strokeWidth = w * 0.018f, cap = StrokeCap.Round)
        drawLine(headColor, head, needle, strokeWidth = w * 0.04f, cap = StrokeCap.Round)
        drawCircle(armColor, radius = w * 0.03f, center = pivot)
        drawCircle(baseColor, radius = w * 0.012f, center = pivot)
    }
}

@Composable
private fun VinylControls(p: PlayerStyleParams, modifier: Modifier) {
    val formatInfo = rememberAudioFormatInfo(p.song)
    val content = p.adaptiveContentColor
    Column(
        modifier = modifier.padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Título y artista, alineados a la izquierda como en el tocadiscos de referencia.
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = p.song.title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().basicMarquee(velocity = (-30).dp)
            )
            Text(
                text = p.song.artist,
                fontSize = 15.sp,
                color = content.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Formato/frecuencia, no interactivo (si MediaExtractor falla, no se muestra).
        val info = formatInfo?.infoText
        if (!info.isNullOrBlank()) {
            Text(
                text = info,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = content.copy(alpha = 0.7f),
                maxLines = 1
            )
        }

        StyleProgress(p, showTimes = true, thin = true, bottomSpacing = 0.dp)

        // Línea 1 · transporte: favorito · anterior · play/pausa (con el aro del ecualizador) · siguiente · modo.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleFavoriteButton(p)
            StyleIconButton(
                onClick = p.onSkipPrevious,
                icon = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(R.string.fp_previous),
                tint = content,
                iconSize = 34.dp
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
                tint = content,
                iconSize = 34.dp
            )
            StyleCycleButton(p)
        }

        // Línea 2 · el resto de accesos agrupados en una sola píldora:
        // playlist · momentos · highlights · letra · cola · ecualizador.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(content.copy(alpha = 0.08f))
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StylePlaylistButton(p)
            StyleMomentButton(p)
            StyleHighlightsButton(p)
            StyleLyricsButton(p)
            StyleQueueButton(p)
            StyleEqButton(p)
        }
    }
}
