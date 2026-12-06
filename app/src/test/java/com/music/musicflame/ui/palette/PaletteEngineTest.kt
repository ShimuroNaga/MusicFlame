package com.music.musicflame.ui.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Pruebas JVM del motor de paletas (sin Android: solo usa fromSeed, que es puro). */
class PaletteEngineTest {

    private fun custom(seed: Int = PaletteConfig.DEFAULT_SEED, slots: PaletteSlots = PaletteSlots()) =
        PaletteConfig(PaletteMode.CUSTOM, "", seed, slots)

    @Test
    fun seedPorDefectoDaElPrimarioBaseDeMaterial3() {
        // #6750A4 es el primario claro de Material 3: confirma que el tono L* de fromTone es el de HCT
        val p = PaletteResolver.fromSeed(custom(), isDark = false, amoled = false)
        assertEquals(0xFF6750A4.toInt(), p.primary)
        assertEquals(0xFFFFFFFF.toInt(), p.onPrimary)
    }

    @Test
    fun fromToneRespetaElTono() {
        for (tone in listOf(10.0, 40.0, 80.0, 90.0)) {
            val l = ColorMath.toLch(ColorMath.fromTone(25.0, 40.0, tone))[0]
            assertTrue("tono $tone -> $l", abs(l - tone) < 0.6)
        }
    }

    @Test
    fun seedGrisNoAgregaTinte() {
        val p = PaletteResolver.fromSeed(custom(seed = 0xFF808080.toInt()), isDark = true, amoled = false)
        for (c in listOf(p.primary, p.background, p.surfaceContainer, p.secondary, p.onPrimary)) {
            val r = ColorMath.red(c); val g = ColorMath.green(c); val b = ColorMath.blue(c)
            assertTrue("no es gris: ${formatColorHex(c)}", abs(r - g) <= 1 && abs(g - b) <= 1)
        }
    }

    @Test
    fun ranuraSobrescribeSoloSuTema() {
        val slots = PaletteSlots().with(isDark = true, slot = PaletteSlot.BACKGROUND, color = 0xFF101010.toInt())
        val dark = PaletteResolver.fromSeed(custom(slots = slots), isDark = true, amoled = false)
        val light = PaletteResolver.fromSeed(custom(slots = slots), isDark = false, amoled = false)
        assertEquals(0xFF101010.toInt(), dark.background)
        assertTrue(light.background != 0xFF101010.toInt())
    }

    @Test
    fun amoledFuerzaNegroSoloEnOscuro() {
        val dark = PaletteResolver.fromSeed(custom(), isDark = true, amoled = true)
        assertEquals(0xFF000000.toInt(), dark.background)
        assertEquals(0xFF000000.toInt(), dark.surface)
        assertEquals(0xFF000000.toInt(), dark.surfaceContainer)
        val light = PaletteResolver.fromSeed(custom(), isDark = false, amoled = true)
        assertTrue(light.background != 0xFF000000.toInt())
    }

    @Test
    fun textoDelFondoSeEligePorContraste() {
        // Fondo blanco aunque el tema sea oscuro: el texto tiene que ser oscuro
        val slots = PaletteSlots().with(true, PaletteSlot.BACKGROUND, 0xFFFFFFFF.toInt())
        val p = PaletteResolver.fromSeed(custom(slots = slots), isDark = true, amoled = false)
        assertTrue(ColorMath.contrast(p.onBackground, p.background) > 7.0)
    }

    @Test
    fun jsonDeRanurasIdaYVuelta() {
        val s = PaletteSlots()
            .with(true, PaletteSlot.BACKGROUND, 0xFF000000.toInt())
            .with(false, PaletteSlot.SURFACE, 0x80FFFFFF.toInt())
        assertEquals(s, PaletteSlots.fromJson(s.toJson()))
        assertEquals(PaletteSlots(), PaletteSlots.fromJson("basura {{"))
        assertEquals(PaletteSlots(), PaletteSlots.fromJson(null))
    }

    @Test
    fun ranuraEnNullVuelveAAutomatico() {
        val s = PaletteSlots().with(false, PaletteSlot.PRIMARY, 0xFFFF0000.toInt()).with(false, PaletteSlot.PRIMARY, null)
        assertTrue(s.isEmpty())
    }

    @Test
    fun parseColorEsEstricto() {
        assertEquals(0xFFFF0000.toInt(), parseColorOrNull("#FF0000"))
        assertEquals(0xFFFF0000.toInt(), parseColorOrNull("ff0000"))
        assertEquals(0x80FF0000.toInt(), parseColorOrNull("#80FF0000"))
        assertEquals(0xFF0A141E.toInt(), parseColorOrNull("10,20,30"))
        assertEquals(0x280A141E, parseColorOrNull("10,20,30,40"))
        assertNull(parseColorOrNull("zzz"))
        assertNull(parseColorOrNull("300,0,0"))
        assertNull(parseColorOrNull("#12"))
        assertNull(parseColorOrNull(""))
    }

    @Test
    fun todosLosPresetsResuelvenEnClaroYOscuro() {
        // Los presets no se pueden listar aquí (usan R.string), se prueba una muestra de semillas
        for (seed in listOf(0xFFD71921, 0xFF808080, 0xFF1E88E5, 0xFF2E7D32, 0xFFF4511E, 0xFF7E57C2, 0xFFEC407A, 0xFF8D6E63)) {
            for (dark in listOf(false, true)) {
                val p = PaletteResolver.fromSeed(custom(seed = seed.toInt()), dark, false)
                assertTrue(ColorMath.contrast(p.onPrimary, p.primary) >= 4.5)
                assertTrue(ColorMath.contrast(p.onBackground, p.background) >= 7.0)
            }
        }
    }
}
