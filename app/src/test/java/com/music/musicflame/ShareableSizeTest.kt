package com.music.musicflame

import com.music.musicflame.data.Song
import com.music.musicflame.together.shareableSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Qué archivos se pueden subir a una sala. */
class ShareableSizeTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun song(path: String) = Song(id = 1L, title = "t", artist = "a", duration = 1L, path = path)

    private fun file(name: String, bytes: Int) =
        folder.newFile(name).apply { writeBytes(ByteArray(bytes)) }.path

    @Test
    fun allowedExtensionGivesTheSizeIgnoringCase() {
        assertEquals(10L, shareableSize(song(file("a.mp3", 10))))
        assertEquals(7L, shareableSize(song(file("b.FLAC", 7))))
    }

    @Test
    fun emptyForbiddenOrMissingFilesAreRejected() {
        assertNull(shareableSize(song(file("vacio.mp3", 0))))
        assertNull(shareableSize(song(file("foto.jpg", 5))))
        assertNull(shareableSize(song(folder.root.path + "/no-existe.mp3")))
        assertNull(shareableSize(song(folder.newFolder("carpeta.mp3").path)))
    }
}
