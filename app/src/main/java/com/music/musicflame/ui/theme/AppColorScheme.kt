package com.music.musicflame.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import com.music.musicflame.ui.palette.ColorMath
import com.music.musicflame.ui.palette.PaletteConfig
import com.music.musicflame.ui.palette.PaletteMode
import com.music.musicflame.ui.palette.PaletteResolver
import com.music.musicflame.ui.palette.PaletteSlot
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

/**
 * Extras de la paleta para la barra inferior y las cards de Playlists (ver [AppPaletteExtras]).
 * No es @Composable: se envuelve en remember(...) en MusicFlameTheme igual que el ColorScheme.
 */
fun buildAppPaletteExtras(
    context: Context,
    config: PaletteConfig,
    isDark: Boolean,
    amoled: Boolean,
    scheme: ColorScheme
): AppPaletteExtras {
    // Material You: la barra usa surfaceContainer, como siempre, y no hay nada que corregir
    if (config.mode == PaletteMode.MATERIAL_YOU) {
        return AppPaletteExtras(isCustom = false, navBar = scheme.surfaceContainer)
    }
    val p = PaletteResolver.fromSeed(config, isDark, amoled)
    val hasOwnNavBar = config.slots.forMode(isDark).containsKey(PaletteSlot.NAV_BAR)
    var content = Color.Unspecified
    if (hasOwnNavBar) {
        // Color real de la barra: el tinte (78% de opacidad) sobre el fondo de la app
        val bar = ColorMath.opaque(p.navBar)
        val alpha = ColorMath.alpha(p.navBar) / 255f * 0.78f
        val seen = ColorMath.mix(ColorMath.opaque(p.background), bar, alpha)
        if (ColorMath.contrast(ColorMath.opaque(p.onSurfaceVariant), seen) < 3.0) {
            val white = 0xFFFFFFFF.toInt()
            val dark = 0xFF1B1B1F.toInt()
            content = Color(if (ColorMath.contrast(seen, white) >= ColorMath.contrast(seen, dark)) white else dark)
        }
    }
    return AppPaletteExtras(isCustom = true, navBar = Color(p.navBar), navContent = content)
}
