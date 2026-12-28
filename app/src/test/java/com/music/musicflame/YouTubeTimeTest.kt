package com.music.musicflame

import com.music.musicflame.api.isoDurationSeconds
import com.music.musicflame.api.isoToMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Duraciones y fechas tal como las manda la API de YouTube. */
class YouTubeTimeTest {

    @Test
    fun durationsAreConvertedToSeconds() {
        assertEquals(45L, "PT45S".isoDurationSeconds())
        assertEquals(245L, "PT4M5S".isoDurationSeconds())
        assertEquals(3_600L, "PT1H".isoDurationSeconds())
        assertEquals(93_784L, "P1DT2H3M4S".isoDurationSeconds())
    }

    @Test
    fun missingZeroOrBrokenDurationsGiveNothing() {
        for (bad in listOf(null, "", "P0D", "PT0S", "4:05", "PT4X")) {
            assertNull("$bad", bad.isoDurationSeconds())
        }
    }

    @Test
    fun publishDatesBecomeMilliseconds() {
        assertEquals(0L, "1970-01-01T00:00:00Z".isoToMillis())
        assertEquals(86_400_000L, "1970-01-02T00:00:00Z".isoToMillis())
        assertNull(null.isoToMillis())
    }
}
