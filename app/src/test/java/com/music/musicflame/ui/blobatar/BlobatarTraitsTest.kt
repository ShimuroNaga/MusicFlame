package com.music.musicflame.ui.blobatar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rasgos del avatar: estables, dentro de rango y con valores fijados. */
class BlobatarTraitsTest {

    @Test
    fun sameSeedIgnoringCaseAndSpacesGivesSameTraits() {
        assertEquals(Traits.forSeed("Alain")("color"), Traits.forSeed("  alain ")("color"), 0.0)
    }

    @Test
    fun valuesStayInRange() {
        val t = Traits.forSeed("musicflame")
        repeat(200) {
            assertTrue(t.intIn("n$it", 3, 5) in 3..5)
            assertTrue(t.jitter("j$it", 2.0) in -2.0..2.0)
        }
    }

    @Test
    fun overridesAreClamped() {
        val t = Traits.forSeed("a", overrides = mapOf("alto" to 7, "bajo" to -1, "cero" to 0))
        assertEquals(0.999999, t("alto"), 0.0)
        assertEquals(0.0, t("bajo"), 0.0)
        assertEquals(0.0, t("cero"), 0.0)
    }
}
