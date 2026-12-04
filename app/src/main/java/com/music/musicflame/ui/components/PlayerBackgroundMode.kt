package com.music.musicflame.ui.components

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.music.musicflame.data.SettingsRepository

/**
 * Modo de fondo del reproductor extendido (Ajustes > Apariencia).
 *  - CLASSIC: el fondo de siempre (opaco, o semitransparente si hay imagen de fondo).
 *  - BLUR: fondo difuminado (imagen de fondo del reproductor > carátula > neutro). Ver PlayerBlurBackground.kt.
 */
enum class PlayerBackgroundMode {
    CLASSIC, BLUR;

    companion object {
        fun fromName(name: String?): PlayerBackgroundMode = values().firstOrNull { it.name == name } ?: CLASSIC
    }
}

/** Estado compartido (Ajustes lo escribe, FullScreenPlayer lo lee) para que el cambio se vea al instante. */
object PlayerBackgroundModeHolder {
    private var holder: MutableState<PlayerBackgroundMode>? = null

    fun state(repo: SettingsRepository): MutableState<PlayerBackgroundMode> {
        val current = holder
        if (current != null) return current
        return mutableStateOf(repo.getPlayerBackgroundMode()).also { holder = it }
    }
}
