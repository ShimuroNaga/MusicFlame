package com.music.musicflame

import com.music.musicflame.data.Song
import com.music.musicflame.data.matchM3uPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cruce de rutas .m3u con la biblioteca. */
class M3uMatcherTest {

    private fun song(id: Long, path: String) = Song(id = id, title = "t$id", artist = "a", duration = 1L, path = path)

    private val library = listOf(song(1, "/sd/Music/a.mp3"), song(2, "/sd/Music/rock/b.mp3"), song(3, "/sd/Other/a.mp3"))

    @Test
    fun matchesExactAndRelativePaths() {
        val r = matchM3uPaths(library, listOf("/sd/Music/a.mp3", "rock/b.mp3"))
        assertEquals(listOf(1L, 2L), r.map { it.id })
    }

    @Test
    fun aBareFileNameMatchesEveryCopy() {
        assertEquals(listOf(1L, 3L), matchM3uPaths(library, listOf("a.mp3")).map { it.id })
    }

    @Test
    fun emptyOrUnknownGivesNothing() {
        assertTrue(matchM3uPaths(library, emptyList()).isEmpty())
        assertTrue(matchM3uPaths(emptyList(), listOf("a.mp3")).isEmpty())
        assertTrue(matchM3uPaths(library, listOf("zzz.mp3")).isEmpty())
    }
}
