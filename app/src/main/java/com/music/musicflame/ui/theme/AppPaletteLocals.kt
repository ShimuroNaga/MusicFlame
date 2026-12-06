package com.music.musicflame.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Datos de la paleta que NO existen en ColorScheme de Material 3 y que MusicFlameTheme reparte por
 * CompositionLocal (barra inferior y cards predeterminadas de Playlists).
 *
 *  - [isCustom]: true cuando el modo de color es "Personalizado". En Material You todo se ve igual que antes.
 *  - [navBar]: color base de la barra inferior (ranura propia o, si no hay, surfaceContainer). Cada estilo de
 *    barra le aplica su propio difuminado/opacidad encima.
 *  - [navContent]: color legible para los íconos inactivos de la barra. Solo se rellena cuando el usuario
 *    puso un color propio a la barra y los íconos normales no se leerían; Unspecified = usar el del tema.
 */
data class AppPaletteExtras(
    val isCustom: Boolean = false,
    val navBar: Color = Color.Unspecified,
    val navContent: Color = Color.Unspecified
)

val LocalAppPalette = staticCompositionLocalOf { AppPaletteExtras() }
