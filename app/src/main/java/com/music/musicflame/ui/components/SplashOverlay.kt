package com.music.musicflame.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import kotlin.math.abs
import kotlin.math.sin

private const val SPLASH_MS = 1000
private const val FADE_MS = 200f
private const val BAR_COUNT = 32

private val Overshoot = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.3f)

/** Alturas clave de cada barra (momento 0..1 a escala), igual que en el boceto. */
private val BarKeys = listOf(0f to 0.03f, 0.35f to 1f, 0.6f to 0.55f, 0.8f to 0.9f, 1f to 0.72f)

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

private class FlameShapes {
    val outer = path("M62 6C68 36 108 52 108 91C108 118 87 136 60 136C33 136 12 118 12 91C12 68 27 55 37 40C40 55 46 61 52 63C49 41 53 22 62 6Z")
    val inner = path("M62 42C68 66 92 75 92 100C92 119 78 130 60 130C42 130 28 119 28 100C28 79 52 68 62 42Z")
    val note = path(
        "M40 112a12 9 0 1 0 24 0a12 9 0 1 0 -24 0Z" +
            "M58 112V76C68 80 79 84 78 98C74 91 69 90 64 89V112Z"
    )
}

/**
 * Animación de arranque (1 s): llama con nota y 32 barras de ecualizador en el borde inferior,
 * con los colores Material You del fondo de pantalla. La interfaz carga debajo mientras tanto.
 */
@Composable
fun SplashOverlay(onFinished: () -> Unit) {
    val time = remember { Animatable(0f) }
    val finished by rememberUpdatedState(onFinished)
    val shapes = remember { FlameShapes() }
    val background = colorResource(android.R.color.system_neutral1_900)
    val light = colorResource(android.R.color.system_accent1_100)
    val medium = colorResource(android.R.color.system_accent1_300)
    val strong = colorResource(android.R.color.system_accent1_500)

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
            .background(background)
            // Mientras dura, los toques no llegan a la interfaz de abajo.
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }
    ) {
        val unit = size.width / 220f
        drawBars(time.value, unit, light, medium, strong)
        withTransform({
            translate(size.width / 2f - 60f * unit, size.height / 2f - 71f * unit)
            scale(unit, unit, Offset.Zero)
        }) {
            drawLayer(shapes.outer, strong, time.value, delay = 0f, duration = 300f)
            drawLayer(shapes.inner, medium, time.value, delay = 80f, duration = 300f)
            drawLayer(shapes.note, light, time.value, delay = 220f, duration = 250f)
        }
    }
}

/** Una capa de la llama: aparece y crece desde su base con un pequeño rebote. */
private fun DrawScope.drawLayer(shape: Path, color: Color, time: Float, delay: Float, duration: Float) {
    val progress = ((time - delay) / duration).coerceIn(0f, 1f)
    if (progress == 0f) return
    val eased = Overshoot.transform(progress)
    scale(scale = 0.5f + 0.5f * eased, pivot = Offset(60f, 122f)) {
        drawPath(shape, color, alpha = eased.coerceIn(0f, 1f))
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
