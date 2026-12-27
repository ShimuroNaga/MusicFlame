package com.music.musicflame.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Anillo con 1 a 3 colores difuminados entre sí; sin colores no hace nada.
 * Va después de size(): dibuja en el borde y mete el contenido hacia dentro.
 */
fun Modifier.profileRing(colors: List<Int>, width: Dp = 3.dp, gap: Dp = 2.dp): Modifier {
    if (colors.isEmpty()) return this
    // Se repite el primero al final para que no se vea un corte donde cierra el círculo.
    val stops = (colors + colors.first()).map { Color(it) }
    return this
        .drawBehind {
            val stroke = width.toPx()
            drawCircle(Brush.sweepGradient(stops), size.minDimension / 2f - stroke / 2f, style = Stroke(stroke))
        }
        .padding(width + gap)
}

/** Burbuja de la nota, con su "colita" apuntando al icono de abajo. */
@Composable
fun NoteBubble(note: String, modifier: Modifier = Modifier, maxWidth: Dp = 200.dp) {
    if (note.isBlank()) return
    val color = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(modifier) {
        Surface(shape = RoundedCornerShape(16.dp), color = color, shadowElevation = 3.dp) {
            Text(
                note,
                modifier = Modifier.widthIn(max = maxWidth).padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Box(Modifier.padding(start = 24.dp).offset(y = (-3).dp).size(9.dp).background(color, CircleShape))
    }
}
