package com.music.musicflame.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Círculo cromático: el ángulo es el tono (0..360) y la distancia al centro la saturación (0..1). */
@Composable
fun ColorWheel(
    hue: Float,
    sat: Float,
    value: Float,
    onChange: (hue: Float, sat: Float) -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 220.dp
) {
    val latest by rememberUpdatedState(onChange)
    Canvas(
        modifier
            .size(diameter)
            .pointerInput(Unit) {
                fun report(o: Offset) {
                    val r = size.width / 2f
                    val dx = o.x - r
                    val dy = o.y - size.height / 2f
                    val angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                    latest((angle + 360f) % 360f, (hypot(dx, dy) / r).coerceIn(0f, 1f))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val r = size.width / 2f
                    // Las esquinas del cuadro no son parte del círculo: ahí se deja desplazar el diálogo.
                    if (hypot(down.position.x - r, down.position.y - r) > r * 1.08f) return@awaitEachGesture
                    down.consume()
                    report(down.position)
                    drag(down.id) { change ->
                        change.consume()
                        report(change.position)
                    }
                }
            }
    ) {
        val radius = size.minDimension / 2f
        drawCircle(
            Brush.sweepGradient((0..6).map { Color.hsv((it * 60f) % 360f, 1f, 1f) }),
            radius
        )
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = radius), radius)
        drawCircle(Color.Black.copy(alpha = (1f - value).coerceIn(0f, 1f)), radius)
        val rad = Math.toRadians(hue.toDouble())
        val thumb = Offset(
            center.x + (cos(rad) * sat * radius).toFloat(),
            center.y + (sin(rad) * sat * radius).toFloat()
        )
        drawCircle(Color.Black.copy(alpha = 0.4f), 12.dp.toPx(), thumb, style = Stroke(1.dp.toPx()))
        drawCircle(Color.White, 10.dp.toPx(), thumb, style = Stroke(3.dp.toPx()))
    }
}
