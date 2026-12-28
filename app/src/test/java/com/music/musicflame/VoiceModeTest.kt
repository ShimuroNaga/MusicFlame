package com.music.musicflame

import com.music.musicflame.voice.VoiceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Modos de actitud del asistente de voz. */
class VoiceModeTest {

    @Test
    fun everyModeIsFoundByItsId() {
        for (mode in VoiceMode.values()) assertEquals(mode, VoiceMode.fromId(mode.id))
    }

    @Test
    fun unknownOrMissingIdFallsBackToButler() {
        assertEquals(VoiceMode.BUTLER, VoiceMode.fromId(null))
        assertEquals(VoiceMode.BUTLER, VoiceMode.fromId("robot"))
    }

    @Test
    fun everyModeHasADifferentStylePerLanguage() {
        for (mode in VoiceMode.values()) {
            assertTrue(mode.style(true).isNotBlank())
            assertNotEquals(mode.style(true), mode.style(false))
        }
    }
}
