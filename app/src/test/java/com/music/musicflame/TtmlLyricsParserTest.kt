package com.music.musicflame

import com.music.musicflame.data.TtmlLyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Letras TTML (palabra por palabra). */
class TtmlLyricsParserTest {

    private fun tt(body: String) = "<tt><body><div>$body</div></body></tt>"

    @Test
    fun detectsTtmlOnly() {
        assertTrue(TtmlLyricsParser.looksLikeTtml("<tt><body/></tt>"))
        assertTrue(TtmlLyricsParser.looksLikeTtml("<?xml version=\"1.0\"?><tt></tt>"))
        assertFalse(TtmlLyricsParser.looksLikeTtml("[00:01.00]hola"))
    }

    @Test
    fun parsesClockFormats() {
        assertEquals(1_500L, TtmlLyricsParser.parseClock("1500ms"))
        assertEquals(12_500L, TtmlLyricsParser.parseClock("12.5s"))
        assertEquals(62_250L, TtmlLyricsParser.parseClock("01:02.250"))
        assertEquals(3_661_000L, TtmlLyricsParser.parseClock("1:01:01"))
        assertNull(TtmlLyricsParser.parseClock("abc"))
        assertNull(TtmlLyricsParser.parseClock(""))
    }

    @Test
    fun spansBecomeTimedWords() {
        val r = TtmlLyricsParser.parse(
            tt("<p begin=\"1s\" end=\"3s\"><span begin=\"1s\" end=\"2s\">Hola</span> <span begin=\"2s\" end=\"3s\">mundo</span></p>")
        )!!
        val line = r.lines.single()
        assertEquals("Hola mundo", line.text)
        assertEquals(listOf(1_000L, 2_000L), line.words!!.map { it.startMs })
    }

    @Test
    fun paragraphWithoutSpansIsLineSyncedAndSorted() {
        val r = TtmlLyricsParser.parse(tt("<p begin=\"5s\">dos</p><p begin=\"1s\">uno</p>"))!!
        assertEquals(listOf("uno", "dos"), r.lines.map { it.text })
        assertNull(r.lines[0].words)
    }

    @Test
    fun brokenOrEmptyXmlReturnsNull() {
        assertNull(TtmlLyricsParser.parse("<tt><p>"))
        assertNull(TtmlLyricsParser.parse(tt("")))
    }
}
