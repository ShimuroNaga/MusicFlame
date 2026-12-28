package com.music.musicflame.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Simulación del estilo de ecualizador de pelea, sin dibujar nada. */
class FightSimulationTest {

    private fun run(seed: Int = 7, frames: Int = 1_800): FightSim {
        val sim = FightSim(seed)
        val levels = FloatArray(30)
        repeat(frames) { f ->
            levels.fill(if (f % 30 < 6) 0.9f else 0.3f)
            sim.update(levels, levels.size, 1_000f, 300f, 1f / 60f)
        }
        return sim
    }

    @Test
    fun fightersKeepFightingWithFiniteCoordinates() {
        val sim = run()
        assertTrue(sim.attacksStarted > 0)
        for (f in listOf(sim.a, sim.b)) {
            assertTrue(f.x.isFinite())
            assertTrue(f.skel.all { it.isFinite() })
        }
    }

    @Test
    fun sameSeedGivesSameFight() {
        val a = run()
        val b = run()
        assertEquals(a.a.x, b.a.x, 0f)
        assertEquals(a.hitsLanded, b.hitsLanded)
    }

    @Test
    fun invalidSizeDoesNothing() {
        val sim = FightSim()
        sim.update(FloatArray(3), 3, 0f, 0f, 0.016f)
        assertEquals(0, sim.attacksStarted)
    }
}
