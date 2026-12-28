package com.music.musicflame

import androidx.media3.common.Player
import com.music.musicflame.data.PlaybackCycle
import com.music.musicflame.data.PlaybackCycle.NORMAL
import com.music.musicflame.data.PlaybackCycle.REPEAT_ALL
import com.music.musicflame.data.PlaybackCycle.REPEAT_ONE
import com.music.musicflame.data.PlaybackCycle.SHUFFLE
import com.music.musicflame.data.PlaybackCycle.SHUFFLE_REPEAT_ALL
import org.junit.Assert.assertEquals
import org.junit.Test

/** El botón cíclico que comparten mini reproductor, reproductor completo y notificación. */
class PlaybackCycleTest {

    private fun walk(listContext: Boolean, steps: Int): List<Int> =
        generateSequence(NORMAL) { PlaybackCycle.next(it, listContext) }.drop(1).take(steps).toList()

    @Test
    fun insideAListTheCycleVisitsTheFiveModes() {
        assertEquals(listOf(SHUFFLE, REPEAT_ALL, SHUFFLE_REPEAT_ALL, REPEAT_ONE, NORMAL), walk(true, 5))
    }

    @Test
    fun outsideAListTheListModesAreSkipped() {
        assertEquals(listOf(SHUFFLE, REPEAT_ONE, NORMAL), walk(false, 3))
    }

    @Test
    fun aListModeLeftOverOutsideAListContinuesFromItsReplacement() {
        // REPEAT_ALL baja a NORMAL y por eso sigue SHUFFLE
        assertEquals(SHUFFLE, PlaybackCycle.next(REPEAT_ALL, false))
        // SHUFFLE_REPEAT_ALL baja a SHUFFLE y por eso sigue REPEAT_ONE
        assertEquals(REPEAT_ONE, PlaybackCycle.next(SHUFFLE_REPEAT_ALL, false))
    }

    @Test
    fun coerceOnlyChangesListModesOutsideAList() {
        for (state in NORMAL..SHUFFLE_REPEAT_ALL) {
            assertEquals(state, PlaybackCycle.coerceForContext(state, true))
        }
        assertEquals(NORMAL, PlaybackCycle.coerceForContext(REPEAT_ALL, false))
        assertEquals(SHUFFLE, PlaybackCycle.coerceForContext(SHUFFLE_REPEAT_ALL, false))
        assertEquals(REPEAT_ONE, PlaybackCycle.coerceForContext(REPEAT_ONE, false))
    }

    @Test
    fun stateComesFromWhatThePlayerReallyHas() {
        assertEquals(NORMAL, PlaybackCycle.stateOf(false, Player.REPEAT_MODE_OFF))
        assertEquals(SHUFFLE, PlaybackCycle.stateOf(true, Player.REPEAT_MODE_OFF))
        assertEquals(REPEAT_ALL, PlaybackCycle.stateOf(false, Player.REPEAT_MODE_ALL))
        assertEquals(REPEAT_ONE, PlaybackCycle.stateOf(false, Player.REPEAT_MODE_ONE))
        assertEquals(SHUFFLE_REPEAT_ALL, PlaybackCycle.stateOf(true, Player.REPEAT_MODE_ALL))
        // Combinación que el botón no produce: manda el aleatorio
        assertEquals(SHUFFLE, PlaybackCycle.stateOf(true, Player.REPEAT_MODE_ONE))
    }
}
