package com.music.musicflame

import com.music.musicflame.voice.wake.WakeDtw
import org.junit.Assert.assertEquals
import org.junit.Test

/** Comparación del audio en vivo contra la plantilla de "oye <nombre>". */
class WakeDtwTest {

    private val a = floatArrayOf(1f, 0f, 0f)
    private val b = floatArrayOf(0f, 1f, 0f)
    private val c = floatArrayOf(0f, 0f, 1f)

    @Test
    fun identicalSequenceScoresZero() {
        assertEquals(0f, WakeDtw.score(arrayOf(a, b), listOf(a, b)), 1e-6f)
    }

    @Test
    fun whatWasSaidBeforeThePhraseDoesNotCount() {
        assertEquals(0f, WakeDtw.score(arrayOf(a, b), listOf(c, a, b)), 1e-6f)
    }

    @Test
    fun noiseAfterThePhraseIsPenalised() {
        assertEquals(0.5f, WakeDtw.score(arrayOf(a, b), listOf(a, b, c)), 1e-6f)
    }

    @Test
    fun sayingItSlowerStillMatches() {
        assertEquals(0f, WakeDtw.score(arrayOf(a, b), listOf(a, a, b)), 1e-6f)
    }

    @Test
    fun completelyDifferentSoundScoresOne() {
        assertEquals(1f, WakeDtw.score(arrayOf(a), listOf(b)), 1e-6f)
    }

    @Test
    fun notEnoughAudioOrNoTemplateNeverMatches() {
        assertEquals(Float.MAX_VALUE, WakeDtw.score(arrayOf(a, b), listOf(a)), 0f)
        assertEquals(Float.MAX_VALUE, WakeDtw.score(emptyArray(), listOf(a)), 0f)
    }
}
