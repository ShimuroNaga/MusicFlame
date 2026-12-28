package com.music.musicflame

import com.music.musicflame.data.LyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lectura de letras LRC (por línea y por palabra) y texto plano. */
class LyricsParserTest {

    @Test
    fun blankInputIsEmpty() {
        assertEquals(0, LyricsParser.parse("  \n ").quality())
    }

    @Test
    fun plainTextIsNotSynced() {
        val r = LyricsParser.parse("uno\n\ndos")
        assertFalse(r.isSynced)
        assertEquals(listOf("uno", "dos"), r.lines.map { it.text })
        assertNull(r.lines[0].timeMs)
    }

    @Test
    fun lrcLinesAreSortedAndRepeatedTagsDuplicated() {
        val r = LyricsParser.parse("[00:20.00]b\n[00:05.5][00:30.250]a")
        assertEquals(listOf(5_500L, 20_000L, 30_250L), r.lines.map { it.timeMs })
        assertEquals(listOf("a", "b", "a"), r.lines.map { it.text })
    }

    @Test
    fun enhancedLrcKeepsWordTimes() {
        val r = LyricsParser.parse("[00:01.00]<00:01.00>Hola <00:01.50>mundo<00:02.00>")
        val words = r.lines.single().words!!
        assertEquals("Hola mundo", r.lines.single().text)
        assertEquals(listOf(1_000L, 1_500L), words.map { it.startMs })
        assertEquals(listOf(1_500L, 2_000L), words.map { it.endMs })
        assertEquals(3, r.quality())
    }

    @Test
    fun enhancedLrcSurvivesARoundTrip() {
        val first = LyricsParser.parse("[00:01.00]<00:01.00>Hola <00:01.50>mundo<00:02.00>")
        assertEquals(first.lines, LyricsParser.parse(first.toEnhancedLrc()).lines)
    }

    @Test
    fun activeIndexFollowsThePosition() {
        val r = LyricsParser.parse("[00:01.00]a\n[00:02.00]b")
        assertEquals(-1, r.activeIndex(0))
        assertEquals(0, r.activeIndex(1_999))
        assertEquals(1, r.activeIndex(2_000))
        assertTrue(r.isSynced)
    }
}
