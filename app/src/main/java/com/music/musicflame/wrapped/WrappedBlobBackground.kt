package com.music.musicflame.wrapped

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Colores del Wrapped: salen del MaterialTheme activo (Claro/Oscuro/AMOLED/Material You). */
internal val wText: Color @Composable get() = MaterialTheme.colorScheme.onBackground
internal val wAccent: Color @Composable get() = MaterialTheme.colorScheme.primary

/** Blobs de cada pantalla: mismos tres colores del tema, en distinto orden para que cada una se vea distinta. */
@Composable
internal fun wrappedPalette(page: Int): List<Color> {
    val c = MaterialTheme.colorScheme
    val base = listOf(c.primary, c.secondary, c.tertiary)
    return base.drop(page % 3) + base.take(page % 3)
}

/**
 * Fondo AMOLED con blobs que se mueven. Son degradados radiales (no blur real: es mucho más barato)
 * mezclados con Screen sobre #0a0a0a. El contenido va encima como hijo.
 */
@Composable
fun WrappedBlobBackground(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    com.music.musicflame.data.TrackAnimation("Fondo de Wrapped: blobs")
    val t by rememberInfiniteTransition(label = "blobs").animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "blobPhase"
    )
    val bg = MaterialTheme.colorScheme.background
    val isDark = bg.luminance() < 0.5f
    Box(modifier.fillMaxSize().background(bg)) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val r = min(size.width, size.height) * 0.62f
            colors.forEachIndexed { i, c ->
                val a: Float = t + i * 2.1f
                val center = Offset(
                    size.width * (0.5f + 0.38f * cos(a * (1f + i * 0.25f)).toFloat()),
                    size.height * (0.5f + 0.34f * sin(a * (0.8f + i * 0.3f) + i.toFloat()).toFloat())
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.copy(alpha = if (isDark) 0.55f else 0.4f), Color.Transparent), center, r),
                    radius = r, center = center, blendMode = if (isDark) BlendMode.Screen else BlendMode.SrcOver
                )
            }
        }
        content()
    }
}
