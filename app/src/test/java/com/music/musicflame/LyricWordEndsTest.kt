package com.music.musicflame

import com.music.musicflame.data.END_UNKNOWN
import com.music.musicflame.data.LyricLine
import com.music.musicflame.data.LyricWord
import com.music.musicflame.data.ParsedLyrics
import com.music.musicflame.data.finalizeWordEnds
import org.junit.Assert.assertEquals
import org.junit.Test

/** Cuándo termina de resaltarse cada palabra cuando el archivo no lo dice. */
class LyricWordEndsTest {

    private fun line(start: Long, vararg words: Pair<Long, Long>) =
        LyricLine(start, "x", words.map { LyricWord(it.first, it.second, "x") })

    private fun ends(lines: List<LyricLine>) = finalizeWordEnds(lines).map { l -> l.words?.map { it.endMs } }

    @Test
    fun aWordEndsWhereTheNextOneStarts() {
        val out = ends(listOf(line(0, 0L to END_UNKNOWN, 400L to 900L)))
        assertEquals(listOf(400L, 900L), out[0])
    }

    @Test
    fun theLastWordEndsAtTheNextLine() {
        val out = ends(listOf(line(0, 0L to END_UNKNOWN), line(3_000, 3_000L to 3_500L)))
        assertEquals(listOf(3_000L), out[0])
    }

    @Test
    fun aLongInstrumentalGapIsCappedAtEightSeconds() {
        val out = ends(listOf(line(1_000, 1_000L to END_UNKNOWN), LyricLine(60_000, "coro")))
        assertEquals(listOf(9_000L), out[0])
    }

    @Test
    fun theVeryLastWordLastsOneAndAHalfSeconds() {
        assertEquals(listOf(3_500L), ends(listOf(line(2_000, 2_000L to END_UNKNOWN)))[0])
    }

    @Test
    fun aWordNeverEndsBeforeItStarts() {
        val out = ends(listOf(line(0, 5_000L to END_UNKNOWN), LyricLine(1_000, "y")))
        assertEquals(listOf(5_000L), out[0])
    }

    @Test
    fun qualityGoesFromEmptyToWordSync() {
        assertEquals(0, ParsedLyrics.EMPTY.quality())
        assertEquals(1, ParsedLyrics(listOf(LyricLine(null, "a")), false).quality())
        assertEquals(2, ParsedLyrics(listOf(LyricLine(0, "a")), true).quality())
        assertEquals(3, ParsedLyrics(listOf(line(0, 0L to 10L)), true).quality())
    }
}
