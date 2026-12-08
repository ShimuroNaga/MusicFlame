package com.music.musicflame.data

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList

/**
 * Estado observable del reproductor (lo que la UI Compose lee), separado de la lógica de
 * reproducción de [MusicPlayerManager].
 *
 * - Sin dependencias de Android (Context, MediaController...): se puede instanciar y probar en un
 *   test JVM normal.
 * - Hacia afuera expone solo `State<T>` de lectura; los campos `*Mutable` son `internal` y solo los
 *   escribe el manager.
 * - Es el paso previo a moverlo a un ViewModel: cuando se quiera, basta con que el ViewModel sea
 *   dueño de esta clase y se la pase al manager en el constructor.
 */
class PlayerUiState {

    /** true mientras suena el modo Highlights (posiciones relativas al fragmento). */
    internal val highlightsActiveMutable: MutableState<Boolean> = mutableStateOf(false)
    val highlightsActive: State<Boolean> get() = highlightsActiveMutable

    internal val currentSongMutable: MutableState<Song?> = mutableStateOf(null)
    val currentSong: State<Song?> get() = currentSongMutable

    internal val isPlayingMutable: MutableState<Boolean> = mutableStateOf(false)
    val isPlaying: State<Boolean> get() = isPlayingMutable

    internal val cycleModeMutable = mutableIntStateOf(0)
    val cycleMode: State<Int> get() = cycleModeMutable

    /** audioSessionId real de ExoPlayer (para enganchar el Visualizer en la UI). */
    internal val audioSessionIdMutable = mutableIntStateOf(0)
    val audioSessionId: State<Int> get() = audioSessionIdMutable

    /** Orden REAL de reproducción (respeta el shuffle de ExoPlayer). */
    internal val queueMutable: SnapshotStateList<Song> = mutableStateListOf()
    val queue: List<Song> get() = queueMutable

    internal val shuffleEnabledMutable: MutableState<Boolean> = mutableStateOf(false)
    val shuffleEnabled: State<Boolean> get() = shuffleEnabledMutable

    internal val sleepTimerActiveMutable: MutableState<Boolean> = mutableStateOf(false)
    val sleepTimerActive: State<Boolean> get() = sleepTimerActiveMutable

    internal val sleepTimerRemainingMsMutable = mutableLongStateOf(0L)
    val sleepTimerRemainingMs: State<Long> get() = sleepTimerRemainingMsMutable

    internal val sleepTimerEndOfSongMutable: MutableState<Boolean> = mutableStateOf(false)
    val sleepTimerEndOfSongActive: State<Boolean> get() = sleepTimerEndOfSongMutable
}
