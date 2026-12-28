package com.music.musicflame

import com.music.musicflame.data.AiCommand
import com.music.musicflame.data.AiCommands
import com.music.musicflame.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comandos "/" del chat de IA. */
class AiCommandsTest {

    private fun song(id: Long, title: String) = Song(id = id, title = title, artist = "Banda", duration = 1L, path = "/$id.mp3")

    @Test
    fun parsesNamesAliasesAndAccents() {
        assertEquals(AiCommand.ANALYZE, AiCommands.parse("/analiza tema")!!.cmd)
        assertEquals(AiCommand.ANALYZE, AiCommands.parse("/Analizar")!!.cmd)
        assertEquals(AiCommand.OPINION, AiCommands.parse("/opinión algo")!!.cmd)
        assertEquals("a; b", AiCommands.parse("  /duelo   a; b ")!!.args)
    }

    @Test
    fun parsesChineseWithoutSpacesAndFullWidthSlash() {
        val p = AiCommands.parse("／分析晴天")!!
        assertEquals(AiCommand.ANALYZE, p.cmd)
        assertEquals("晴天", p.args)
    }

    @Test
    fun ignoresNormalTextAndUnknownCommands() {
        assertNull(AiCommands.parse("hola"))
        assertNull(AiCommands.parse("/"))
        assertNull(AiCommands.parse("/noexiste"))
    }

    @Test
    fun resolvesSongsWithoutDuplicatesAndReportsMissing() {
        val library = listOf(song(1, "Amanecer"), song(2, "Tormenta"))
        val r = AiCommands.resolveSongs("amanecer; Tormenta, amanecer; qwerty", library)
        assertEquals(listOf(1L, 2L), r.songs.map { it.id })
        assertTrue("qwerty" in r.notFound)
    }
}
