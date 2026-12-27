package com.music.musicflame.ui.icons

import android.content.Context
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.music.musicflame.data.SettingsStore

/** Estilo de iconos elegido en Ajustes > Apariencia. Es estado de Compose: al cambiar se redibuja todo. */
object IconStyle {
    private const val KEY = "icon_style_destello"
    private var loaded = false
    private var destelloState by mutableStateOf(false)
    private val cache = HashMap<String, ImageVector>()

    fun isDestello(context: Context): Boolean {
        if (!loaded) {
            destelloState = SettingsStore.get(context.applicationContext).getBoolean(KEY, false)
            loaded = true
        }
        return destelloState
    }

    fun setDestello(context: Context, value: Boolean) {
        loaded = true
        destelloState = value
        SettingsStore.get(context.applicationContext).edit().putBoolean(KEY, value).apply()
        com.music.musicflame.widget.WidgetRefresh.refreshAll(context.applicationContext)
    }

    fun destello(original: ImageVector): ImageVector {
        val name = original.name.substringAfterLast('.')
        cache[name]?.let { return it }
        val paths = destelloPaths(name) ?: return original
        val builder = ImageVector.Builder(
            name = "Destello.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            // Send apunta recto: no se espeja distinto al original.
            autoMirror = original.autoMirror
        )
        val rotate = name == "Send"
        if (rotate) builder.addGroup(rotate = 45f, pivotX = 12f, pivotY = 12f)
        // Los controles de reproducción se encogen para no verse mucho más grandes que los originales.
        val scale = when (name) {
            "PlayArrow", "Pause" -> 0.78f
            "SkipNext", "SkipPrevious" -> 0.7f
            else -> 1f
        }
        if (scale != 1f) builder.addGroup(scaleX = scale, scaleY = scale, pivotX = 12f, pivotY = 12f)
        for (p in paths) {
            builder.addPath(
                pathData = addPathNodes(p.d),
                pathFillType = if (p.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                fill = if (p.fill) SolidColor(Color.Black) else null,
                fillAlpha = p.alpha,
                stroke = if (p.stroke > 0f) SolidColor(Color.Black) else null,
                strokeAlpha = p.alpha,
                strokeLineWidth = p.stroke,
                strokeLineCap = if (p.round) StrokeCap.Round else StrokeCap.Butt,
                strokeLineJoin = if (p.round) StrokeJoin.Round else StrokeJoin.Miter
            )
        }
        if (scale != 1f) builder.clearGroup()
        if (rotate) builder.clearGroup()
        return builder.build().also { cache[name] = it }
    }
}

/** Sustituye a material3.Icon: con Destello activo cambia el dibujo; si no, es idéntico. */
@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val shown = if (IconStyle.isDestello(LocalContext.current)) IconStyle.destello(imageVector) else imageVector
    androidx.compose.material3.Icon(shown, contentDescription, modifier, tint)
}

@Composable
fun Icon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) = androidx.compose.material3.Icon(painter, contentDescription, modifier, tint)

@Composable
fun Icon(
    bitmap: ImageBitmap,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) = androidx.compose.material3.Icon(bitmap, contentDescription, modifier, tint)
