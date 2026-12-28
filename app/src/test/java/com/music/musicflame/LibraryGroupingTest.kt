package com.music.musicflame

import com.music.musicflame.data.SIN_GENERO
import com.music.musicflame.data.Song
import com.music.musicflame.data.groupSongsIntoAlbums
import com.music.musicflame.data.groupSongsIntoArtists
import com.music.musicflame.data.groupSongsIntoGenres
import org.junit.Assert.assertEquals
import org.junit.Test

/** Agrupado de la biblioteca en álbumes, artistas y géneros. */
class LibraryGroupingTest {

    private fun song(
        title: String, artist: String = "A", album: String = "X",
        art: String? = null, genre: String? = null, duration: Long = 1_000L
    ) = Song(
        id = title.hashCode().toLong(), title = title, artist = artist, album = album,
        duration = duration, path = "/m/$title.mp3", albumArtUri = art, genre = genre
    )

    @Test
    fun sameAlbumNameByDifferentArtistsStaysSeparate() {
        val albums = groupSongsIntoAlbums(listOf(song("1", artist = "A"), song("2", artist = "B")))
        assertEquals(2, albums.size)
    }

    @Test
    fun albumCoverComesFromFirstSongByTitleThatHasOne() {
        val album = groupSongsIntoAlbums(
            listOf(song("c", art = "uri-c"), song("a"), song("b", art = "uri-b"))
        ).single()
        assertEquals("uri-b", album.albumArtUri)
        assertEquals("/m/b.mp3", album.albumArtSourcePath)
        assertEquals(3_000L, album.totalDurationMs)
    }

    @Test
    fun artistsCountDistinctAlbumsAndSortByName() {
        val artists = groupSongsIntoArtists(
            listOf(song("1", artist = "zeta"), song("2", artist = "Beta", album = "X"), song("3", artist = "Beta", album = "Y"))
        )
        assertEquals(listOf("Beta", "zeta"), artists.map { it.name })
        assertEquals(2, artists[0].albumCount)
    }

    @Test
    fun blankGenresShareOneBucket() {
        val genres = groupSongsIntoGenres(listOf(song("1"), song("2", genre = "  "), song("3", genre = " Rock ")))
        assertEquals(2, genres.single { it.name == SIN_GENERO }.songCount)
        assertEquals(1, genres.single { it.name == "Rock" }.songCount)
    }
}
