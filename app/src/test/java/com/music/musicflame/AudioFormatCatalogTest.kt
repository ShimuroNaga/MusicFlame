package com.music.musicflame

import com.music.musicflame.data.AudioFormatCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qué archivos se muestran en la biblioteca. */
class AudioFormatCatalogTest {

    @Test
    fun siblingExtensionsShareOneFormat() {
        assertEquals("ogg", AudioFormatCatalog.canonicalExtension("oga"))
        assertEquals("m4a", AudioFormatCatalog.canonicalExtension("M4B"))
        assertEquals("m3u", AudioFormatCatalog.canonicalExtension("m3u8"))
        assertEquals("aiff", AudioFormatCatalog.infoFor("AIF")?.extension)
    }

    @Test
    fun unknownExtensionsHaveNoInfo() {
        assertNull(AudioFormatCatalog.infoFor("txt"))
        assertNull(AudioFormatCatalog.infoFor(""))
    }

    @Test
    fun extensionsAreUniqueLowercaseAndMatchTheirLabel() {
        val all = AudioFormatCatalog.ALL_FORMATS
        assertEquals(all.size, all.map { it.extension }.toSet().size)
        for (f in all) {
            assertEquals(f.extension.lowercase(), f.extension)
            assertEquals(".${f.extension}", f.displayName)
        }
    }

    @Test
    fun onlyUnplayableFormatsAreHiddenByDefault() {
        assertTrue("aac" in AudioFormatCatalog.DEFAULT_HIDDEN_EXTENSIONS)
        assertTrue("midi" in AudioFormatCatalog.DEFAULT_HIDDEN_EXTENSIONS)
        assertFalse("mp3" in AudioFormatCatalog.DEFAULT_HIDDEN_EXTENSIONS)
        assertFalse("m3u" in AudioFormatCatalog.DEFAULT_HIDDEN_EXTENSIONS)
    }

    @Test
    fun m3uIsTheOnlyPlaylistFormat() {
        assertEquals(listOf("m3u"), AudioFormatCatalog.ALL_FORMATS.filter { it.isPlaylistFormat }.map { it.extension })
    }
}
