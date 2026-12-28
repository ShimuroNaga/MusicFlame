package com.music.musicflame.ui.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val red = 0xFFFF0000.toInt()

    @Test
    fun argbClampsEveryChannel() {
        assertEquals(0xFF00FF10.toInt(), ColorMath.argb(999, -5, 300, 16))
    }

    @Test
    fun withAlphaKeepsTheColor() {
        assertEquals(0x80FF0000.toInt(), ColorMath.withAlpha(red, 128))
        assertEquals(red, ColorMath.opaque(0x10FF0000))
    }

    @Test
    fun contrastFollowsWcagLimits() {
        assertEquals(21.0, ColorMath.contrast(black, white), 0.01)
        assertEquals(21.0, ColorMath.contrast(white, black), 0.01)
        assertEquals(1.0, ColorMath.contrast(red, red), 1e-9)
    }

    @Test
    fun mixStaysInRangeAndKeepsTheFirstAlpha() {
        assertEquals(black, ColorMath.mix(black, white, -1f))
        assertEquals(white, ColorMath.mix(black, white, 2f))
        assertEquals(0xFF808080.toInt(), ColorMath.mix(black, white, 0.5f))
        assertEquals(0x40FFFFFF, ColorMath.mix(0x40000000, white, 1f))
    }

    @Test
    fun greysHaveNoHueButRedDoes() {
        assertTrue(ColorMath.isAchromatic(black))
        assertTrue(ColorMath.isAchromatic(white))
        assertTrue(ColorMath.isAchromatic(0xFF777777.toInt()))
        assertFalse(ColorMath.isAchromatic(red))
    }

    @Test
    fun extremeTonesAreBlackAndWhite() {
        assertEquals(black, ColorMath.fromTone(120.0, 80.0, -10.0))
        assertEquals(white, ColorMath.fromTone(120.0, 80.0, 150.0))
    }
}
