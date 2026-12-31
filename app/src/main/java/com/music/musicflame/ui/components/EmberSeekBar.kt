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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloatAsState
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
import kotlin.math.floor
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
    var pressed by remember { mutableStateOf(false) }
    // 0 = en reposo, 1 = el usuario mantiene el fuego (crece suavemente)
    val heat by animateFloatAsState(if (pressed || dragging) 1f else 0f, tween(280), label = "heat")

    // La llama solo se anima si suena o se arrastra (en pausa no gasta batería)
    val phase: State<Float> = if (playing || dragging || pressed) {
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
            .height(40.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        if (isEnabled) {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        }
                    },
                    onTap = { offset ->
                        if (isEnabled) {
                            start()
                            change(fraction(offset.x, width, SIDE.toPx()))
                            end()
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (isEnabled) {
                            dragging = true
                            start()
                            change(fraction(offset.x, width, SIDE.toPx()))
                        }
                    },
                    onDragEnd = { if (dragging) { dragging = false; end() } },
                    onDragCancel = { if (dragging) { dragging = false; end() } },
                    onHorizontalDrag = { pointer, _ ->
                        if (dragging) {
                            pointer.consume()
                            change(fraction(pointer.position.x, width, SIDE.toPx()))
                        }
                    }
                )
            }
            .drawBehind {
                val p = phase.value * 2f * PI.toFloat()
                val t = (9f + 4f * heat).dp.toPx()
                val bottom = size.height - 4.dp.toPx()
                val top = bottom - t
                val mid = top + t / 2f
                val left = SIDE.toPx()
                val track = (size.width - left * 2f).coerceAtLeast(1f)
                val x = left + track * progress.value.coerceIn(0f, 1f)

                // Ceniza: lo que falta por sonar
                drawRoundRect(ash, Offset(left, mid - 2.dp.toPx()), Size(track, 4.dp.toPx()), CornerRadius(2.dp.toPx()))

                // Resplandor del color elegido alrededor de lo encendido
                if (x > left) {
                    for (i in 3 downTo 1) {
                        val g = (i * (2f + heat)).dp.toPx()
                        drawRoundRect(
                            primary.copy(alpha = 0.07f + 0.03f * heat),
                            Offset(left - g, top - g), Size(x - left + g * 2f, t + g * 2f),
                            CornerRadius(t / 2f + g)
                        )
                    }
                }

                // Carbones: trozos irregulares y oscuros sobre un fondo incandescente que asoma por las grietas
                val piece = 11.dp.toPx()
                val path = Path()
                clipRect(left, top, x, bottom) {
                    drawRect(
                        Brush.horizontalGradient(listOf(primary, hot), startX = left, endX = x.coerceAtLeast(left + 1f)),
                        Offset(left, top), Size(x - left, t)
                    )
                    var i = 0
                    var cx = left
                    while (cx < x) {
                        val w = piece * (0.75f + 0.5f * noise(i))
                        val near = (1f - (x - cx) / 90.dp.toPx()).coerceIn(0f, 1f)
                        val pulse = 0.5f + 0.5f * sin(p + i * 1.7f)
                        val body = lerp(coal, primary, (near * 0.7f + pulse * 0.2f).coerceIn(0f, 1f))
                        val gap = 1.dp.toPx()
                        path.reset()
                        path.moveTo(cx + gap, top + t * 0.30f * noise(i + 11))
                        path.lineTo(cx + w * 0.55f, top + t * 0.18f * noise(i + 23))
                        path.lineTo(cx + w - gap, top + t * 0.35f * noise(i + 37))
                        path.lineTo(cx + w - gap * 2f, bottom - t * 0.25f * noise(i + 41))
                        path.lineTo(cx + w * 0.40f, bottom - t * 0.12f * noise(i + 53))
                        path.lineTo(cx + gap * 1.5f, bottom - t * 0.30f * noise(i + 67))
                        path.close()
                        drawPath(path, body)
                        // Grieta encendida y motas de ceniza: la textura de la brasa
                        drawLine(
                            hot.copy(alpha = 0.35f + 0.55f * pulse),
                            Offset(cx + w * 0.25f, top + t * (0.35f + 0.25f * noise(i + 71))),
                            Offset(cx + w * 0.70f, top + t * (0.45f + 0.30f * noise(i + 83))),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(Color.Black.copy(alpha = 0.35f), 1.dp.toPx(), Offset(cx + w * noise(i + 97), bottom - t * 0.3f))
                        cx += w
                        i++
                    }
                }

                // Llama: tres capas que se mecen a distinto ritmo
                fun flame(half: Float, h: Float, color: Color, seed: Float, k: Int) {
                    val sway = sin(p * k + seed) * half * 0.35f
                    val tall = h * (0.9f + 0.1f * sin(p * (k + 1) + seed))
                    path.reset()
                    path.moveTo(x, bottom)
                    path.cubicTo(x - half * 1.5f, bottom, x - half, mid - tall * 0.45f, x + sway, mid - tall)
                    path.cubicTo(x + half * 0.2f, mid - tall * 0.55f, x + half * 1.5f, bottom - t * 0.8f, x, bottom)
                    path.close()
                    drawPath(path, color)
                }
                val grow = 1f + 0.6f * heat
                val halo = 16.dp.toPx() * grow
                drawCircle(
                    Brush.radialGradient(listOf(primary.copy(alpha = 0.55f), Color.Transparent), Offset(x, mid), halo),
                    halo, Offset(x, mid)
                )
                flame(8.dp.toPx() * grow, 18.dp.toPx() * grow, primary.copy(alpha = 0.85f), 0f, 1)
                flame(5.dp.toPx() * grow, 13.dp.toPx() * grow, hot, 2f, 2)
                flame(2.5.dp.toPx() * grow, 7.dp.toPx() * grow, lerp(hot, Color.White, 0.6f), 4f, 1)

                // Chispas que suben y quedan atrás
                if (playing || dragging || pressed) {
                    val sparks = if (heat > 0.5f) 12 else 6
                    for (i in 0 until sparks) {
                        val life = (phase.value + i / sparks.toFloat()) % 1f
                        drawCircle(
                            hot.copy(alpha = 1f - life),
                            radius = (1.8f - life).dp.toPx(),
                            center = Offset(
                                x - life * (10f + 30f * noise(i + 5)).dp.toPx() + sin(life * 6f + i) * 2.dp.toPx(),
                                top - life * (8f + 14f * noise(i + 9)).dp.toPx() * grow
                            )
                        )
                    }
                }
            }
    )
}

private val SIDE = 12.dp

private fun fraction(x: Float, width: Float, side: Float): Float =
    ((x - side) / (width - side * 2f).coerceAtLeast(1f)).coerceIn(0f, 1f)

/** Valor fijo entre 0 y 1 por índice: la forma de cada carbón no cambia entre fotogramas. */
private fun noise(i: Int): Float {
    val v = sin(i * 12.9898f) * 43758.547f
    return v - floor(v)
}
