package com.music.musicflame.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.musicflame.R

/**
 * Recibo de "Restaurar compras": una impresora de tickets que saca un recibo con lo que se desbloqueó.
 * Adaptación a Compose del componente web ReceiptPrinter (mismas etapas de impresión por pasos y borde dentado).
 *
 * Solo se abre cuando la restauración YA fue confirmada (RestoreResult.Success), por eso no hay etapa de
 * "procesando": empieza imprimiendo y termina en "completo". Los colores salen de MaterialTheme.colorScheme
 * (paleta de la app, claro/oscuro, AMOLED) y la tipografía de MaterialTheme.typography (fuente global de la app).
 * Si el usuario desactivó las animaciones del sistema, el recibo aparece ya impreso.
 */
data class RestoreReceiptData(
    val items: List<String>,
    val account: String,
    val date: String
)

private enum class ReceiptStage { Printing, Complete }

// Avance del papel "por renglón": cada tramo se mueve y luego se detiene (mismos valores que la versión web).
private val FEED_OFFSETS = floatArrayOf(
    -1f, -0.91f, -0.91f, -0.81f, -0.81f, -0.70f, -0.70f, -0.58f, -0.58f, -0.45f,
    -0.45f, -0.32f, -0.32f, -0.20f, -0.20f, -0.10f, -0.10f, -0.03f, -0.03f, 0f
)
private val FEED_TIMES = floatArrayOf(
    0f, 0.075f, 0.105f, 0.18f, 0.21f, 0.285f, 0.315f, 0.39f, 0.42f, 0.495f,
    0.525f, 0.6f, 0.63f, 0.705f, 0.735f, 0.81f, 0.84f, 0.915f, 0.945f, 1f
)
private const val FEED_MS = 1750

/** Borde inferior dentado del papel. */
private class ReceiptEdgeShape(private val teeth: Int, private val depthPx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - depthPx)
            val step = size.width / (teeth * 2)
            for (i in 0 until teeth * 2) {
                val x = size.width - (i + 1) * step
                val y = if (i % 2 == 0) size.height else size.height - depthPx
                lineTo(x, y)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun RestoreReceiptDialog(
    data: RestoreReceiptData,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    val animationsOn = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    var stage by remember { mutableStateOf(if (animationsOn) ReceiptStage.Printing else ReceiptStage.Complete) }
    val feed = remember { Animatable(if (animationsOn) -1f else 0f) }
    LaunchedEffect(Unit) {
        if (animationsOn) {
            feed.animateTo(0f, keyframes {
                durationMillis = FEED_MS
                for (i in FEED_OFFSETS.indices) {
                    FEED_OFFSETS[i] at (FEED_TIMES[i] * FEED_MS).toInt() using LinearEasing
                }
            })
            stage = ReceiptStage.Complete
        }
    }

    // Colores: la máquina y la pantalla siguen la paleta; el papel se mantiene claro en tema oscuro (como la versión web).
    val dark = cs.background.luminance() < 0.5f
    val machineColor = cs.surfaceContainerHighest
    val screenColor = if (dark) cs.surfaceContainerLowest else cs.inverseSurface
    val screenText = if (dark) cs.onSurface else cs.inverseOnSurface
    val slotColor = if (dark) cs.surfaceContainerLowest else cs.inverseSurface
    val paperColor = if (dark) cs.inverseSurface else cs.surfaceContainerLowest
    val paperInk = if (dark) cs.inverseOnSurface else cs.onSurface

    val density = androidx.compose.ui.platform.LocalDensity.current
    val paperShape = remember(density) { ReceiptEdgeShape(teeth = 24, depthPx = with(density) { 4.dp.toPx() }) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // --- Máquina ---
            val machineShape = RoundedCornerShape(24.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(machineShape)
                    .background(machineColor)
                    .border(1.dp, cs.outlineVariant, machineShape)
                    .padding(12.dp)
            ) {
                // Estado: ícono (cargando -> palomita) + texto
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = stage,
                            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) },
                            label = "receipt_status_icon"
                        ) { s ->
                            if (s == ReceiptStage.Complete) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.size(8.dp))
                    AnimatedContent(
                        targetState = stage,
                        transitionSpec = {
                            (slideInVertically(tween(180)) { it / 3 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically(tween(180)) { -it / 3 } + fadeOut(tween(180)))
                        },
                        label = "receipt_status_text"
                    ) { s ->
                        Text(
                            text = stringResource(
                                if (s == ReceiptStage.Complete) R.string.receipt_status_complete else R.string.receipt_status_printing
                            ),
                            style = type.labelMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Pantalla
                RestoreReceiptDialogSeccion2(data)
                // Ranura por donde sale el papel
                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(slotColor)
                )
                Spacer(Modifier.height(4.dp))
            }

            // --- Papel: sale desde la ranura y se desliza hacia abajo ---
            RestoreReceiptDialogSeccion1(feed, data)
            FilledTonalButton(
                onClick = onDismiss,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            ) {
                Text(stringResource(R.string.receipt_close))
            }
        }
    }
}

@Composable
private fun RestoreReceiptDialogSeccion2(
    data: RestoreReceiptData,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val screenColor = if (dark) cs.surfaceContainerLowest else cs.inverseSurface
    val type = MaterialTheme.typography
    val screenText = if (dark) cs.onSurface else cs.inverseOnSurface
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(screenColor)
            .padding(16.dp)
    ) {
        Text(
            stringResource(R.string.app_name),
            style = type.titleMedium,
            fontWeight = FontWeight.Bold,
            color = screenText
        )
        Text(
            context.resources.getQuantityString(R.plurals.receipt_count, data.items.size, data.items.size),
            style = type.bodySmall,
            color = screenText.copy(alpha = 0.7f)
        )
    }

}

@Composable
private fun RestoreReceiptDialogSeccion1(
    feed: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    data: RestoreReceiptData,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val paperShape = remember(density) { ReceiptEdgeShape(teeth = 24, depthPx = with(density) { 4.dp.toPx() }) }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val paperColor = if (dark) cs.inverseSurface else cs.surfaceContainerLowest
    val type = MaterialTheme.typography
    val paperInk = if (dark) cs.inverseOnSurface else cs.onSurface
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .offset(y = (-16).dp)
            .fillMaxWidth(0.82f)
            .clipToBounds()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationY = feed.value * size.height }
                .clip(paperShape)
                .background(paperColor)
                .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.app_name),
                style = type.titleMedium,
                fontWeight = FontWeight.Bold,
                color = paperInk,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(R.string.receipt_title),
                style = type.labelMedium,
                color = paperInk.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
            DashedDivider(paperInk.copy(alpha = 0.45f))
            data.items.forEach { item ->
                Text(
                    item,
                    style = type.bodyMedium,
                    color = paperInk,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                )
            }
            DashedDivider(paperInk.copy(alpha = 0.45f))
            if (data.account.isNotBlank()) {
                ReceiptRow(stringResource(R.string.receipt_account), data.account, paperInk)
            }
            ReceiptRow(stringResource(R.string.receipt_date), data.date, paperInk)
            DashedDivider(paperInk.copy(alpha = 0.45f))
            Text(
                context.resources.getQuantityString(R.plurals.receipt_enabled, data.items.size),
                style = type.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = paperInk,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.receipt_thanks),
                style = type.labelSmall,
                color = paperInk.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }
    }

}

@Composable
private fun ReceiptRow(label: String, value: String, ink: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.7f))
        Spacer(Modifier.size(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun DashedDivider(color: androidx.compose.ui.graphics.Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(1.dp)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        )
    }
}
