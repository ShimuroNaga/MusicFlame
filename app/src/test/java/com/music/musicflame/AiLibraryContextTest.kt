package com.music.musicflame

import com.music.musicflame.data.AiLibraryContext
import com.music.musicflame.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Búsqueda en la biblioteca que alimenta a la IA. */
class AiLibraryContextTest {

    private fun song(id: Long, title: String, artist: String, genre: String? = null) =
        Song(id = id, title = title, artist = artist, duration = 200_000L, path = "/$id.mp3", genre = genre)

    private val library = listOf(
        song(1, "Canción del Mar", "Los Faros", "Rock"),
        song(2, "Noche Clara", "Los Faros", "Rock"),
        song(3, "Lluvia", "Ana Sol", "Jazz")
    )

    @Test
    fun findsSongsIgnoringAccentsAndCase() {
        assertEquals(1L, AiLibraryContext.findSong("CANCION DEL MAR", library)!!.id)
        assertNull(AiLibraryContext.findSong("zzzz", library))
        assertNull(AiLibraryContext.findSong("a", library))
    }

    @Test
    fun findsArtistAndTheme() {
        assertEquals("Los Faros", AiLibraryContext.findArtist("los faros", library))
        assertEquals(listOf(3L), AiLibraryContext.matchTheme("jazz", library).map { it.id })
    }

    @Test
    fun mentionedSongSuggestsSimilarOnes() {
        val help = AiLibraryContext.build("algo como Canción del Mar", library, emptyMap(), null)
        assertEquals(2L, help.picks.first().id)
        assertTrue(help.picks.none { it.id == 1L })
    }

    @Test
    fun smallTalkAddsNothing() {
        assertTrue(AiLibraryContext.build("hola", library, emptyMap(), null).picks.isEmpty())
        assertNull(AiLibraryContext.summary(emptyList(), emptyMap(), "es"))
    }
}
