package com.music.musicflame

import com.music.musicflame.data.JarvisIntl
import com.music.musicflame.data.JarvisTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Órdenes sin IA en chino, hindi y árabe. */
class JarvisIntlTest {

    @Test
    fun shortOrdersNeedTheWholePhrase() {
        assertEquals(JarvisIntl.Control.NEXT, JarvisIntl.control("下一首"))
        assertEquals(JarvisIntl.Control.PAUSE, JarvisIntl.control("请暂停"))
        assertNull(JarvisIntl.control("下一首歌的名字很长"))
    }

    @Test
    fun readsChineseNumbers() {
        assertEquals(10, JarvisIntl.number("十"))
        assertEquals(25, JarvisIntl.number("二十五"))
        assertEquals(100, JarvisIntl.number("一百"))
        assertEquals(7, JarvisIntl.number("7"))
        assertNull(JarvisIntl.number("abc"))
    }

    @Test
    fun quickCallsForVolumeAndTimer() {
        assertEquals("up", JarvisIntl.quickCall("大声一点")!!.direction)
        val timer = JarvisIntl.quickCall("定时30分钟")!!
        assertEquals(JarvisTool.SLEEP_TIMER, timer.tool)
        assertEquals(30, timer.value)
        assertNull(JarvisIntl.quickCall("hola"))
    }

    @Test
    fun extractsWhatToPlay() {
        assertEquals("晴天", JarvisIntl.playQuery("播放晴天。"))
        assertEquals("Kesariya", JarvisIntl.playQuery("Kesariya चलाओ"))
        assertNull(JarvisIntl.playQuery("hola"))
    }

    @Test
    fun presetLabelsFallBackToTheId() {
        assertEquals("Clássica", JarvisIntl.presetLabel("pt", "Classical"))
        assertEquals("Mi preset", JarvisIntl.presetLabel("en", "Mi preset"))
        assertEquals("Rock", JarvisIntl.presetId("摇滚均衡器"))
    }
}
