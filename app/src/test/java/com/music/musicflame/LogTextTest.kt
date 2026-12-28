package com.music.musicflame

import com.music.musicflame.data.LogText
import org.junit.Assert.assertEquals
import org.junit.Test

/** Textos de los logs guardados como código + datos. */
class LogTextTest {

    private val templates = mapOf("at" to "en %1\$s", "pct" to "%1\$s%%")

    @Test
    fun rendersTemplatesAndNestedCodes() {
        val text = LogText.of("at", LogText.of("pct", 50))
        assertEquals("en 50%", LogText.render(text, templates::get))
    }

    @Test
    fun unknownIdShowsIdAndData() {
        assertEquals("x a 2", LogText.render(LogText.of("x", "a", 2), templates::get))
    }

    @Test
    fun plainAndTruncatedTextStillShow() {
        assertEquals("hola", LogText.render("hola", templates::get))
        assertEquals("en ab", LogText.render(LogText.of("at", "abc").dropLast(2), templates::get))
    }
}
