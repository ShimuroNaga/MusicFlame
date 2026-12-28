package com.music.musicflame

import com.music.musicflame.data.JarvisLang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JarvisLangTest {

    @Test
    fun systemCodesAreReducedToTheSupportedOnes() {
        assertEquals("en", JarvisLang.normalize("en-US"))
        assertEquals("pt", JarvisLang.normalize("PT_br"))
        assertEquals("es", JarvisLang.normalize("fr"))
        assertEquals("es", JarvisLang.normalize(null))
    }

    @Test
    fun theScriptOfTheTextGivesTheLanguageAway() {
        assertEquals("zh", JarvisLang.scriptOf("play 音乐"))
        assertEquals("hi", JarvisLang.scriptOf("गाना"))
        assertEquals("ar", JarvisLang.scriptOf("أغنية"))
        assertNull(JarvisLang.scriptOf("canción 123"))
    }

    @Test
    fun everyLanguageHasItsOwnVoiceAndName() {
        val langs = listOf("es", "en", "pt", "zh", "hi", "ar")
        assertEquals(langs.size, langs.map { JarvisLang.speechTag(it) }.toSet().size)
        assertEquals(langs.size, langs.map { JarvisLang.outputLanguageName(it) }.toSet().size)
        assertEquals(langs, langs.map { JarvisLang.pick(it, "es", "en", "pt", "zh", "hi", "ar") })
    }

    @Test
    fun portugueseSpeaksWithTheBrazilianVoice() {
        assertEquals("BR", JarvisLang.ttsLocale("pt").country)
    }
}
