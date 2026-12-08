package com.music.musicflame.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisStringsTest {

    private fun slots(t: String) = JarvisStrings.RE_SLOT.findAll(t).map { it.groupValues[1] }.toSortedSet()

    @Test fun cadaIdiomaTieneTodasLasClaves() {
        for ((lang, table) in JarvisStrings.TABLES) {
            val missing = Msg.values().filter { it !in table }
            assertTrue("Faltan en '$lang': $missing", missing.isEmpty())
        }
    }

    @Test fun losHuecosCoincidenConElEspanol() {
        for ((lang, table) in JarvisStrings.TABLES) {
            for (m in Msg.values()) {
                assertEquals("Huecos distintos en '$lang' para $m", slots(JarvisStrings.ES.getValue(m)), slots(table.getValue(m)))
            }
        }
    }

    @Test fun sustituyeHuecosYNoReprocesaArgumentos() {
        val s = JarvisStrings("en")
        assertEquals("Playing «{1}» by Queen", s(Msg.PLAYING_SONG, "{1}", "Queen"))
        assertEquals("Volume at 40%", s(Msg.VOLUME_AT, 40))
    }

    @Test fun idiomaDesconocidoCaeAlEspanol() {
        assertEquals("En pausa", JarvisStrings("fr")(Msg.PAUSED))
        assertEquals("Paused", JarvisStrings("en")(Msg.PAUSED))
        assertEquals("Em pausa", JarvisStrings("pt")(Msg.PAUSED))
    }
}
