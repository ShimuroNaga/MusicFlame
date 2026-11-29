package com.music.musicflame

import androidx.compose.runtime.*
import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*

val LocalUseRoundCorners = compositionLocalOf { true }

// --- FORMA DE LA CARÁTULA (configurable desde Ajustes > Apariencia) ---
enum class AlbumArtShapeType {
    SQUARE, CIRCLE, HEXAGON, VINYL, SQUIRCLE,
    // Diseño propio del usuario (editor en Ajustes > Apariencia > Forma de la carátula).
    // El diseño concreto en uso viaja en LocalCustomCoverDesign.
    CUSTOM
}
val LocalAlbumArtShape = compositionLocalOf { AlbumArtShapeType.SQUARE }
// Diseño activo cuando LocalAlbumArtShape == CUSTOM. null = no hay (AlbumArt cae a cuadrado).
val LocalCustomCoverDesign = compositionLocalOf<com.music.musicflame.data.CoverDesign?> { null }

// --- CANTIDAD DE CARÁTULAS POR RENGLÓN EN ÁLBUMES (configurable desde Ajustes > Apariencia) ---
val LocalAlbumGridColumns = compositionLocalOf { 2 }

enum class SearchMode {
    LOCAL,
    YOUTUBE
}
