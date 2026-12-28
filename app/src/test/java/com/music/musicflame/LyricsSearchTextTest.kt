package com.music.musicflame

import com.music.musicflame.data.LyricsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cómo se prepara el título antes de buscar la letra en internet. */
class LyricsSearchTextTest {

    @Test
    fun placeholdersCountAsUnknownArtist() {
        for (a in listOf("", "  ", "<unknown>", "Unknown Artist", " VARIOS ARTISTAS ")) {
            assertTrue(a, LyricsRepository.isUnknownArtist(a))
        }
        assertFalse(LyricsRepository.isUnknownArtist("Shakira"))
    }

    @Test
    fun artistAndTitleAreSplitAtTheFirstDash() {
        assertEquals("Queen" to "Under Pressure - Live", LyricsRepository.splitArtistFromTitle("Queen - Under Pressure - Live"))
    }

    @Test
    fun titleWithoutBothSidesIsLeftAlone() {
        for (t in listOf("Solo título", "- Intro", "Intro -")) {
            val (artist, title) = LyricsRepository.splitArtistFromTitle(t)
            assertNull(artist)
            assertEquals(t, title)
        }
    }

    @Test
    fun dashesInsideANameDoNotSplitIt() {
        assertEquals("Jay-Z" to "Empire State of Mind", LyricsRepository.splitArtistFromTitle("Jay-Z - Empire State of Mind"))
        assertEquals("a-ha" to "Take On Me", LyricsRepository.splitArtistFromTitle("a-ha - Take On Me"))
        assertNull(LyricsRepository.splitArtistFromTitle("Anti-Hero").first)
    }

    @Test
    fun videoNoiseIsRemoved() {
        assertEquals("Hello", LyricsRepository.cleanNoisyTitle("Hello (Official Music Video) [4K]"))
        assertEquals("Hello", LyricsRepository.cleanNoisyTitle("Hello  lyrics HD"))
        assertEquals("Hello", LyricsRepository.cleanNoisyTitle("Hello Video Oficial"))
    }

    @Test
    fun aTitleThatIsOnlyNoiseIsNotEmptied() {
        assertEquals("(Intro)", LyricsRepository.cleanNoisyTitle(" (Intro) "))
    }
}
