package com.music.musicflame.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.music.musicflame.R
import kotlin.math.abs
import kotlin.math.sin

private const val SPLASH_MS = 1000
private const val FADE_MS = 200f
private const val BAR_COUNT = 32
private const val BACKGROUND_MS = 250f

/** Diámetro del icono en el splash (en unidades de 220 = ancho). */
private const val ICON_SIZE = 140f

private val Overshoot = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.3f)

/** Alturas clave de cada barra (momento 0..1 a escala), igual que en el boceto. */
private val BarKeys = listOf(0f to 0.03f, 0.35f to 1f, 0.6f to 0.55f, 0.8f to 0.9f, 1f to 0.72f)

/**
 * Animación de arranque (1 s): el icono predeterminado, con sus colores originales, y 32 barras de ecualizador
 * en el borde inferior. El fondo y las barras salen del tema de la app, así que siguen lo elegido
 * en Apariencia (Material You o Personalizado). La interfaz carga debajo mientras tanto.
 */
@Composable
fun SplashOverlay(onFinished: () -> Unit) {
    val time = remember { Animatable(0f) }
    val finished by rememberUpdatedState(onFinished)
    val icon = ImageBitmap.imageResource(R.mipmap.ic_launcher_musicflameupgrade_foreground)
    val colors = MaterialTheme.colorScheme
    // Mismo color que el splash del sistema (themes.xml), para pasar sin salto al fondo del tema.
    val systemBackground = colorResource(android.R.color.system_neutral1_900)

    LaunchedEffect(Unit) {
        // Espera a que la primera composición se dibuje para no perder el inicio de la animación.
        repeat(2) { withFrameNanos { } }
        time.animateTo(SPLASH_MS.toFloat(), tween(SPLASH_MS, easing = LinearEasing))
        finished()
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = ((SPLASH_MS - time.value) / FADE_MS).coerceIn(0f, 1f) }
            // Mientras dura, los toques no llegan a la interfaz de abajo.
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }
    ) {
        val now = time.value
        drawRect(lerp(systemBackground, colors.background, (now / BACKGROUND_MS).coerceIn(0f, 1f)))
        val unit = size.minDimension / 220f
        drawBars(now, unit, colors.primaryContainer, colors.inversePrimary, colors.primary)
        drawIcon(icon, now, ICON_SIZE * unit)
    }
}

/** El icono aparece y crece desde su base con un pequeño rebote, como lo hacía la llama. */
private fun DrawScope.drawIcon(icon: ImageBitmap, time: Float, diameter: Float) {
    val progress = (time / 400f).coerceIn(0f, 1f)
    if (progress == 0f) return
    val eased = Overshoot.transform(progress)
    val left = (size.width - diameter) / 2f
    val top = (size.height - diameter) / 2f
    scale(scale = 0.5f + 0.5f * eased, pivot = Offset(size.width / 2f, top + diameter)) {
        // La capa foreground trae margen de icono adaptativo: el círculo son los 2/3 centrales.
        drawImage(
            image = icon,
            srcOffset = IntOffset(icon.width / 6, icon.height / 6),
            srcSize = IntSize(icon.width * 2 / 3, icon.height * 2 / 3),
            dstOffset = IntOffset(left.toInt(), top.toInt()),
            dstSize = IntSize(diameter.toInt(), diameter.toInt()),
            alpha = eased.coerceIn(0f, 1f),
            filterQuality = FilterQuality.High
        )
    }
}

private fun barLevel(progress: Float): Float {
    val next = BarKeys.indexOfFirst { it.first >= progress }.coerceAtLeast(1)
    val (t0, v0) = BarKeys[next - 1]
    val (t1, v1) = BarKeys[next]
    return v0 + (v1 - v0) * ((progress - t0) / (t1 - t0))
}

/** 32 barras de lado a lado, altas en las orillas, que arrancan desde el centro. */
private fun DrawScope.drawBars(time: Float, unit: Float, light: Color, medium: Color, strong: Color) {
    val slot = size.width / BAR_COUNT
    val gap = 0.8f * unit
    val radius = CornerRadius(2.5f * unit)
    for (i in 0 until BAR_COUNT) {
        val distance = abs(i - (BAR_COUNT - 1) / 2f)
        val progress = ((time - distance * 12f) / 700f).coerceIn(0f, 1f)
        val height = (75f + 80f * (distance / 15.5f) + 18f * sin(distance * 1.7f)) * unit * barLevel(progress)
        val color = when {
            distance < 5f -> light
            distance < 11f -> medium
            else -> strong
        }
        drawRoundRect(
            color = color,
            topLeft = Offset(i * slot + gap, size.height - height),
            // Sobresale un poco por abajo para que el redondeado no se vea en el borde.
            size = Size(slot - 2 * gap, height + radius.y),
            cornerRadius = radius
        )
    }
}
