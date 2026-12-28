package com.music.musicflame.ui.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Nombres y textos con los que se guarda la paleta. */
class PaletteNamesTest {

    @Test
    fun savedModeAndSlotNamesAreReadBack() {
        for (m in PaletteMode.values()) assertEquals(m, PaletteMode.fromName(m.name))
        for (s in PaletteSlot.values()) assertEquals(s, PaletteSlot.fromKey(s.key))
        assertEquals(PaletteMode.MATERIAL_YOU, PaletteMode.fromName(null))
        assertNull(PaletteSlot.fromKey("no_existe"))
    }

    @Test
    fun hexShowsAlphaOnlyWhenNeededAndCanBeTypedBack() {
        assertEquals("#FF0000", formatColorHex(0xFFFF0000.toInt()))
        assertEquals("#80FF0000", formatColorHex(0x80FF0000.toInt()))
        for (c in listOf(0xFF000000.toInt(), 0x00FFFFFF, 0x1234ABCD)) {
            assertEquals(c, parseColorOrNull(formatColorHex(c)))
        }
    }

    @Test
    fun onlyAChangedPaletteCountsAsHandMade() {
        assertFalse(PaletteConfig().isHandMade())
        assertTrue(PaletteConfig(seed = 0xFF00FF00.toInt()).isHandMade())
        assertTrue(PaletteConfig(slots = PaletteSlots().with(true, PaletteSlot.PRIMARY, 1)).isHandMade())
        assertFalse(PaletteConfig(presetId = "x", seed = 1).isHandMade())
    }
}
