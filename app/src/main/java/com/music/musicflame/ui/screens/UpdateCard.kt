package com.music.musicflame.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.musicflame.R
import com.music.musicflame.UpdateStatus
import com.music.musicflame.UpdateStatusHolder
import com.music.musicflame.ui.icons.Icon

/** Tarjeta de Actualizaciones: mientras busca, un arco gira alrededor del icono y una onda recorre la base. */
@Composable
internal fun UpdateCard(style: SettingsStyle, onCheck: () -> Unit) {
    val status = UpdateStatusHolder.status
    val checking = status == UpdateStatus.CHECKING
    // Al salir de la pantalla se olvida el resultado anterior
    DisposableEffect(Unit) {
        onDispose {
            if (UpdateStatusHolder.status != UpdateStatus.CHECKING) UpdateStatusHolder.status = UpdateStatus.IDLE
        }
    }
    val accent = if (status == UpdateStatus.ERROR) MaterialTheme.colorScheme.error else style.trailingColor

    Surface(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        color = style.groupColor,
        onClick = onCheck,
        enabled = !checking
    ) {
        Column {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    if (checking) SearchingRing()
                    else Canvas(Modifier.fillMaxSize()) { drawCircle(accent.copy(alpha = 0.16f)) }
                    Icon(
                        imageVector = when (status) {
                            UpdateStatus.UP_TO_DATE -> Icons.Filled.Check
                            UpdateStatus.ERROR -> Icons.Filled.ErrorOutline
                            else -> Icons.Filled.SystemUpdate
                        },
                        contentDescription = null,
                        tint = accent
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_actualizaciones),
                        fontWeight = FontWeight.Bold,
                        color = style.highEmphasis
                    )
                    Text(
                        stringResource(
                            when (status) {
                                UpdateStatus.IDLE -> R.string.settings_buscar_nueva_version
                                UpdateStatus.CHECKING -> R.string.update_checking
                                UpdateStatus.UP_TO_DATE -> R.string.main_up_to_date
                                UpdateStatus.FOUND -> R.string.main_update_available
                                UpdateStatus.ERROR -> R.string.main_update_network_error
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = style.mediumEmphasis
                    )
                }
            }
            if (checking) SearchingWave()
        }
    }
}

@Composable
private fun SearchingRing() {
    val color = MaterialTheme.colorScheme.primary
    val angle by rememberInfiniteTransition(label = "ring").animateFloat(
        0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "angle"
    )
    Canvas(Modifier.fillMaxSize().padding(2.dp)) {
        val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color.copy(alpha = 0.18f), radius = size.minDimension / 2, style = stroke)
        drawArc(color, angle, 110f, useCenter = false, style = stroke)
    }
}

@Composable
private fun SearchingWave() {
    val color = MaterialTheme.colorScheme.primary
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "phase"
    )
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val count = 40
        val step = size.width / count
        for (i in 0 until count) {
            // Una cresta que viaja de izquierda a derecha
            val distance = kotlin.math.abs(i / count.toFloat() - phase)
            val near = (1f - minOf(distance, 1f - distance) * 6f).coerceIn(0f, 1f)
            val h = size.height * (0.15f + 0.85f * near)
            drawRect(
                color.copy(alpha = 0.25f + 0.75f * near),
                topLeft = Offset(i * step, size.height - h),
                size = Size(step * 0.65f, h)
            )
        }
    }
}
