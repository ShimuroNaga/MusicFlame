package com.music.musicflame.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import com.music.musicflame.ui.palette.PaletteConfig
import com.music.musicflame.ui.palette.PaletteMode
import com.music.musicflame.ui.palette.PaletteResolver
import com.music.musicflame.ui.palette.toColorScheme

/**
 * ÚNICO lugar donde se arma el ColorScheme final de la app. Lo usan MusicFlameTheme y
 * resolveIsDarkBackground, para que nunca vuelvan a divergir.
 *
 *  - Material You: dynamicDark/LightColorScheme tal cual (comportamiento de siempre).
 *  - Personalizado: paleta del resolvedor (color base + ranuras), el mismo que usan los widgets.
 *  - AMOLED (solo tema oscuro): fondo, surface y surfaceContainer a negro puro, en ambos modos.
 *
 * No es @Composable a propósito: así se puede envolver en remember(...) y no se reconstruye en cada
 * recomposición (el Arcoíris recompone el tema ~18 veces por segundo).
 */
fun buildAppColorScheme(
    context: Context,
    config: PaletteConfig,
    isDark: Boolean,
    amoled: Boolean
): ColorScheme {
    if (config.mode == PaletteMode.MATERIAL_YOU) {
        val base = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        return if (isDark && amoled) {
            base.copy(background = Color.Black, surface = Color.Black, surfaceContainer = Color.Black)
        } else {
            base
        }
    }
    // El AMOLED ya lo aplica el resolvedor
    return PaletteResolver.fromSeed(config, isDark, amoled).toColorScheme()
}
