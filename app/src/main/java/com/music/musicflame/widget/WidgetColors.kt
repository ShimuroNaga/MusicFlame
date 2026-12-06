package com.music.musicflame.widget

import android.content.Context
import android.content.res.ColorStateList
import android.widget.RemoteViews
import com.music.musicflame.R
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.ui.palette.PaletteResolver

/**
 * Colores de los widgets de inicio, ya resueltos desde la MISMA paleta que usa la app (ui/palette).
 * Todos opacos: la opacidad del fondo la sigue mandando Ajustes > Apariencia > Opacidad del fondo del widget.
 *
 * Los widgets son RemoteViews y no pueden leer el tema de Compose; por eso se resuelve aquí con
 * [PaletteResolver] (que no depende de Compose y, en Material You, lee los colores del sistema
 * desde recursos android.R.color.system_*).
 */
internal data class WidgetColors(
    val background: Int,
    val text: Int,
    val button: Int,
    val onButton: Int
) {
    /** Texto secundario (artista, estado vacío): el mismo color con 90% de opacidad, como el #E6FFFFFF de antes. */
    val textSoft: Int get() = withAlpha(text, 0xE6)

    /** Fondo con la opacidad elegida por el usuario (0..255). */
    fun backgroundWithAlpha(alpha: Int): Int = withAlpha(background, alpha)

    companion object {
        fun resolve(context: Context, settingsRepo: SettingsRepository = SettingsRepository(context)): WidgetColors {
            val p = PaletteResolver.resolveCurrent(context, settingsRepo)
            return WidgetColors(
                background = opaque(p.widgetBackground),
                text = opaque(p.widgetText),
                button = opaque(p.widgetButton),
                onButton = opaque(p.widgetOnButton)
            )
        }

        private fun opaque(argb: Int): Int = argb or (0xFF shl 24)
        private fun withAlpha(argb: Int, a: Int): Int = (argb and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
    }
}

/**
 * Pinta los botones (anterior / play-pausa / siguiente): fondo redondeado del color de botón y ícono del
 * color "on" correspondiente. setBackgroundResource, setBackgroundTintList y setColorFilter son métodos
 * remotables, así que funcionan en RemoteViews sin cambiar los layouts.
 */
internal fun RemoteViews.applyButtonColors(colors: WidgetColors, buttonIds: List<Int>) {
    buttonIds.forEach { id ->
        setInt(id, "setBackgroundResource", R.drawable.widget_button_filled)
        setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(colors.button))
        setInt(id, "setColorFilter", colors.onButton)
    }
}

/** Fondo del widget: color de la paleta con la opacidad elegida (el drawable ya trae su propio redondeo). */
internal fun RemoteViews.applyWidgetBackground(rootId: Int, colors: WidgetColors, alpha: Int) {
    setColorStateList(rootId, "setBackgroundTintList", ColorStateList.valueOf(colors.backgroundWithAlpha(alpha)))
}

/** Texto principal del widget (título de la canción). */
internal fun RemoteViews.applyTitleColor(titleId: Int, colors: WidgetColors) {
    setTextColor(titleId, colors.text)
}
