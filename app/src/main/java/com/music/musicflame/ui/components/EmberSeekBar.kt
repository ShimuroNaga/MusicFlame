package com.music.musicflame.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Línea de progreso "brasa": lo reproducido queda encendido y la punta es una llama con chispas.
 * Se puede tocar y arrastrar. Los colores salen del color primario del tema o de la paleta.
 */
@Composable
fun EmberSeekBar(
    progress: State<Float>,
    enabled: Boolean,
    playing: Boolean,
    onSeekStart: () -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isEnabled by rememberUpdatedState(enabled)
    val start by rememberUpdatedState(onSeekStart)
    val change by rememberUpdatedState(onSeekChange)
    val end by rememberUpdatedState(onSeekEnd)
    var width by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }

    // La llama solo se anima si suena o se arrastra (en pausa no gasta batería)
    val phase: State<Float> = if (playing || dragging) {
        rememberInfiniteTransition(label = "ember").animateFloat(
            0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "phase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val coal = lerp(primary, Color.Black, 0.45f)
    val hot = lerp(primary, Color.White, 0.55f)
    val ash = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

    Box(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (isEnabled) {
                        start()
                        change(offset.x / width)
                        end()
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (isEnabled) {
                            dragging = true
                            start()
                            change(offset.x / width)
                        }
                    },
                    onDragEnd = { if (dragging) { dragging = false; end() } },
                    onDragCancel = { if (dragging) { dragging = false; end() } },
                    onHorizontalDrag = { pointer, _ ->
                        if (dragging) {
                            pointer.consume()
                            change(pointer.position.x / width)
                        }
                    }
                )
            }
            .drawBehind {
                val t = (if (dragging) 12.dp else 7.dp).toPx()
                val top = size.height - t - 3.dp.toPx()
                val x = size.width * progress.value.coerceIn(0f, 1f)
                val wave = sin(phase.value * 2 * PI).toFloat()

                drawRect(ash, Offset(0f, top), Size(size.width, t))
                drawRect(coal, Offset(0f, top), Size(x, t))
                // Zona caliente cerca de la punta
                val glow = 72.dp.toPx()
                val steps = 8
                for (i in 0 until steps) {
                    val left = (x - glow + glow / steps * i).coerceAtLeast(0f)
                    val right = (x - glow + glow / steps * (i + 1)).coerceAtLeast(0f)
                    drawRect(
                        lerp(coal, primary, (i + 1f) / steps),
                        Offset(left, top), Size(right - left, t)
                    )
                }

                fun flame(half: Float, height: Float, color: Color) {
                    val bottom = top + t
                    val path = Path().apply {
                        moveTo(x - half, bottom)
                        quadraticTo(x - half, top, x + wave * 2.dp.toPx(), top - height - wave * 2.dp.toPx())
                        quadraticTo(x + half, top, x + half * 0.7f, bottom)
                        close()
                    }
                    drawPath(path, color)
                }
                flame(8.dp.toPx(), 13.dp.toPx(), primary)
                flame(4.dp.toPx(), 7.dp.toPx(), hot)

                if (playing || dragging) {
                    for (i in 0 until 5) {
                        val life = (phase.value + i / 5f) % 1f
                        drawCircle(
                            hot.copy(alpha = 1f - life),
                            radius = 1.5.dp.toPx(),
                            center = Offset(
                                x - life * (14 + i * 5).dp.toPx(),
                                top - life * (6 + (i % 3) * 4).dp.toPx()
                            )
                        )
                    }
                }
            }
    )
}
