package com.music.musicflame

import com.music.musicflame.data.AiCommands
import com.music.musicflame.data.Song
import com.music.musicflame.data.SongStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lectura de las respuestas del modelo (playlist y quiz), duelo y wrapped. */
class AiCommandsResponsesTest {

    private val songs = (1L..3L).map { Song(id = it, title = "Tema $it", artist = "Banda", duration = 60_000L, path = "/$it.mp3") }

    @Test
    fun playlistDropsBadAndRepeatedNumbers() {
        val r = AiCommands.parsePlaylist("""ok {"name":"Mix","why":"porque sí","picks":[2,2,9,0,1]} fin""", songs)!!
        assertEquals("Mix", r.name)
        assertEquals(listOf(2L, 1L), r.songs.map { it.id })
    }

    @Test
    fun invalidPlaylistReturnsNull() {
        assertNull(AiCommands.parsePlaylist("sin json", songs))
        assertNull(AiCommands.parsePlaylist("""{"picks":[99]}""", songs))
    }

    @Test
    fun quizKeepsTheCorrectAnswerAfterShuffling() {
        val r = AiCommands.parseQuiz("""{"q":"¿?","options":["a","b","c","d"],"answer":2,"why":"x"}""")!!
        assertEquals("c", r.options[r.correct])
        assertEquals(setOf("a", "b", "c", "d"), r.options.toSet())
    }

    @Test
    fun quizRejectsRepeatedOptionsOrBadAnswer() {
        assertNull(AiCommands.parseQuiz("""{"q":"¿?","options":["a","a","c","d"],"answer":0}"""))
        assertNull(AiCommands.parseQuiz("""{"q":"¿?","options":["a","b","c","d"],"answer":4}"""))
    }

    @Test
    fun duelSplitsOnSeveralSeparators() {
        assertEquals("a" to "b", AiCommands.splitDuel("a vs b"))
        assertEquals("a" to "b", AiCommands.splitDuel("a VERSUS b"))
        assertEquals("a" to "b", AiCommands.splitDuel("a contra b"))
        assertNull(AiCommands.splitDuel("solo uno"))
    }

    @Test
    fun wrappedNeedsPlays() {
        assertFalse(AiCommands.wrappedData(songs, emptyMap(), "es").hasPlays)
        val data = AiCommands.wrappedData(songs, mapOf(2L to SongStat(playCount = 4), 3L to SongStat(playCount = 1)), "es")
        assertEquals(listOf(2L, 3L), data.topSongs.map { it.id })
        assertTrue("Reproducciones totales: 5" in data.text)
    }
}
