package com.music.musicflame

import com.music.musicflame.api.ThumbnailUrl
import com.music.musicflame.api.Thumbnails
import com.music.musicflame.api.bestUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Elección de la miniatura de YouTube. */
class ThumbnailsTest {

    private val max = ThumbnailUrl("max")
    private val high = ThumbnailUrl("high")
    private val medium = ThumbnailUrl("medium")

    @Test
    fun prefersTheLargestOne() {
        assertEquals("max", Thumbnails(max, high, medium).bestUrl())
        assertEquals("high", Thumbnails(high = high, medium = medium).bestUrl())
        assertEquals("medium", Thumbnails(medium = medium).bestUrl())
    }

    @Test
    fun skipsEntriesWithoutUrl() {
        assertEquals("high", Thumbnails(ThumbnailUrl(null), high, medium).bestUrl())
        assertNull(Thumbnails().bestUrl())
    }
}
