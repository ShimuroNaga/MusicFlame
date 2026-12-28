package com.music.musicflame

import com.music.musicflame.data.LrcLibResult
import com.music.musicflame.data.bestLyricsText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Qué letra se guarda de un resultado de LRCLIB. */
class BestLyricsTextTest {

    private val synced = "[00:01.00]hola"

    @Test
    fun syncedLyricsWinOverPlainOnes() {
        assertEquals(synced, LrcLibResult(syncedLyrics = synced, plainLyrics = "hola").bestLyricsText())
    }

    @Test
    fun blankTextsAreIgnored() {
        assertEquals("hola", LrcLibResult(syncedLyrics = "  ", plainLyrics = "hola").bestLyricsText())
        assertNull(LrcLibResult(syncedLyrics = "", plainLyrics = " ").bestLyricsText())
        assertNull(LrcLibResult().bestLyricsText())
    }

    @Test
    fun unreadableLyricsfileFallsBackToSynced() {
        val result = LrcLibResult(hasWordSync = true, lyricsfile = "esto no es una letra", syncedLyrics = synced)
        assertEquals(synced, result.bestLyricsText())
    }
}
