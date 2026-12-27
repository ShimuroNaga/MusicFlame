package com.music.musicflame.navigation

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath

// Mismo dibujo que Home y AutoAwesome, pero con nombre propio para que
// el estilo Destello cambie solo las pestañas Canciones e IA.
val NavSongs = materialIcon(name = "NavSongs") {
    materialPath {
        moveTo(10f, 20f); verticalLineToRelative(-6f); horizontalLineToRelative(4f); verticalLineToRelative(6f)
        horizontalLineToRelative(5f); verticalLineToRelative(-8f); horizontalLineToRelative(3f)
        lineTo(12f, 3f); lineTo(2f, 12f); horizontalLineToRelative(3f); verticalLineToRelative(8f); close()
    }
}

val NavAi = materialIcon(name = "NavAi") {
    materialPath {
        moveTo(19f, 9f); lineToRelative(1.25f, -2.75f); lineTo(23f, 5f); lineToRelative(-2.75f, -1.25f)
        lineTo(19f, 1f); lineToRelative(-1.25f, 2.75f); lineTo(15f, 5f); lineToRelative(2.75f, 1.25f); close()
        moveTo(11.5f, 9.5f); lineTo(9f, 4f); lineTo(6.5f, 9.5f); lineTo(1f, 12f); lineToRelative(5.5f, 2.5f)
        lineTo(9f, 20f); lineToRelative(2.5f, -5.5f); lineTo(17f, 12f); close()
        moveTo(19f, 15f); lineToRelative(-1.25f, 2.75f); lineTo(15f, 19f); lineToRelative(2.75f, 1.25f)
        lineTo(19f, 23f); lineToRelative(1.25f, -2.75f); lineTo(23f, 19f); lineToRelative(-2.75f, -1.25f); close()
    }
}
