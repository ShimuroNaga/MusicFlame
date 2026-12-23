package com.music.musicflame.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

// Versiones de "Círculo pulsante" y "Ondas concéntricas" que siguen la forma del botón de
// play/pausa cuando NO es un círculo (la píldora del estilo Pulso). Mismos parámetros, mismo
// espectro y mismas animaciones que las versiones circulares; solo cambia que cada aro es una
// píldora (rectángulo con esquinas totalmente redondeadas) del tamaño del botón + una expansión.

private const val PILL_RIPPLE_COUNT = 4

/** Un contorno de píldora del tamaño del botón ([w] x [h]) agrandado [e] px por cada lado, centrado en el Canvas. */
private fun DrawScope.pillRing(w: Float, h: Float, e: Float, color: Color, strokeWidth: Float) {
    val rw = w + 2f * e
    val rh = h + 2f * e
    drawRoundRect(
        color = color,
        topLeft = Offset((size.width - rw) / 2f, (size.height - rh) / 2f),
        size = Size(rw, rh),
        cornerRadius = CornerRadius(rh / 2f),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}

@Composable
fun PulsePillEqualizerCanvas(
    spectrum: EqualizerLevelsState,
    color: Color,
    pillWidth: Dp,
    pillHeight: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        spectrum.tick

        var sum = 0f
        for (i in 0 until spectrum.barCount) sum += spectrum.displayLevels[i]
        val avgLevel = (sum / spectrum.barCount).coerceIn(0f, 1f)

        val w = pillWidth.toPx()
        val h = pillHeight.toPx()
        val maxE = h * 0.45f

        for (ring in 1..2) {
            pillRing(w, h, 3f + maxE * avgLevel * (ring / 2f), color.copy(alpha = color.alpha * (0.18f / ring)), 4f)
        }
        val strokeWidth = 6f + avgLevel * 14f
        pillRing(w, h, 3f + maxE * avgLevel, color, strokeWidth)
    }
}

@Composable
fun RipplesPillEqualizerCanvas(
    spectrum: EqualizerLevelsState,
    color: Color,
    pillWidth: Dp,
    pillHeight: Dp,
    modifier: Modifier = Modifier
) {
    val progress = remember { FloatArray(PILL_RIPPLE_COUNT) { it / PILL_RIPPLE_COUNT.toFloat() } }
    var localTick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            com.music.musicflame.data.AnimationTracker.tick("Ondas del botón")
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0f else (frameNanos - lastNanos) / 1_000_000_000f
                lastNanos = frameNanos
                var sum = 0f
                for (i in 0 until spectrum.barCount) sum += spectrum.displayLevels[i]
                val avgLevel = (sum / spectrum.barCount).coerceIn(0f, 1f)
                val speed = 0.22f + avgLevel * 0.55f
                for (i in 0 until PILL_RIPPLE_COUNT) progress[i] = (progress[i] + dt * speed) % 1f
            }
            localTick++
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        localTick

        var sum = 0f
        for (i in 0 until spectrum.barCount) sum += spectrum.displayLevels[i]
        val avgLevel = (sum / spectrum.barCount).coerceIn(0f, 1f)

        val w = pillWidth.toPx()
        val h = pillHeight.toPx()
        val expandRange = h * 0.8f * (0.75f + avgLevel * 0.25f)

        for (i in 0 until PILL_RIPPLE_COUNT) {
            val p = progress[i]
            val alpha = (1f - p) * (1f - p) * (0.5f + avgLevel * 0.5f)
            val strokeWidth = (10f * (1f - p) + 2f).coerceAtLeast(1.5f)
            pillRing(w, h, expandRange * p, color.copy(alpha = (color.alpha * alpha).coerceIn(0f, 1f)), strokeWidth)
        }
    }
}
