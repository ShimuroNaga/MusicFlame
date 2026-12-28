package com.music.musicflame

import com.music.musicflame.voice.wake.WakeSensitivity
import com.music.musicflame.voice.wake.WakeTemplates
import org.junit.Assert.assertEquals
import org.junit.Test

/** Umbral de "oye <nombre>" calculado a partir de las grabaciones. */
class WakeTemplatesTest {

    private fun take(x: Float, y: Float) = arrayOf(floatArrayOf(x, y))

    @Test
    fun namesAreComparedWithoutCaseAccentsOrSigns() {
        assertEquals("oye musica", WakeTemplates.normName("  ¡Oye,   MÚSICA! "))
    }

    @Test
    fun identicalTakesUseTheStrictestThreshold() {
        val d = WakeTemplates.build("Jarvis", listOf(take(1f, 0f), take(1f, 0f)))
        assertEquals(0f, d.spread, 1e-6f)
        assertEquals(0.035f, d.base, 1e-6f)
        assertEquals(2, d.templates.size)
    }

    @Test
    fun unevenTakesNeverPassTheMaximumThreshold() {
        val d = WakeTemplates.build("Jarvis", listOf(take(1f, 0f), take(0.8f, 0.6f)))
        assertEquals(0.2f, d.spread, 1e-6f)
        assertEquals(0.09f, d.base, 1e-6f)
    }

    @Test
    fun aSingleTakeUsesTheDefaultThreshold() {
        assertEquals(0.05f, WakeTemplates.build("Jarvis", listOf(take(1f, 0f))).base, 1e-6f)
    }

    @Test
    fun differentPhrasesAreNotComparedWithEachOther() {
        val d = WakeTemplates.buildGroups("Jarvis", listOf(listOf(take(1f, 0f)), listOf(take(0.8f, 0.6f))))
        assertEquals(0.05f, d.base, 1e-6f)
        assertEquals(2, d.templates.size)
    }

    @Test
    fun unknownSensitivityFallsBackToMedium() {
        assertEquals(WakeSensitivity.HIGH, WakeSensitivity.fromId("high"))
        assertEquals(WakeSensitivity.MEDIUM, WakeSensitivity.fromId(null))
        assertEquals(WakeSensitivity.MEDIUM, WakeSensitivity.fromId("otra"))
    }
}
