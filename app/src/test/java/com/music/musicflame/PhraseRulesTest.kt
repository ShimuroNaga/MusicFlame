package com.music.musicflame

import com.music.musicflame.data.JarvisBrain
import com.music.musicflame.data.JarvisTool
import com.music.musicflame.voice.PhraseCatalog
import com.music.musicflame.voice.PhraseEntry
import com.music.musicflame.voice.PhraseMatch
import com.music.musicflame.voice.PhraseMatcher
import com.music.musicflame.voice.PhraseRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lista blanca / negra de frases de Jarvis: coincidencia con fold(), prioridad y persistencia con validación. Corre en JVM. */
class PhraseRulesTest {

    private fun cine(): PhraseEntry = PhraseEntry("1", "Modo cine", listOf(
        PhraseCatalog.buildCall(JarvisTool.BRIGHTNESS, mapOf("value" to "20"))!!,
        PhraseCatalog.buildCall(JarvisTool.DND, mapOf("state" to "on"))!!
    ))

    private fun rules(white: List<PhraseEntry> = listOf(cine()), black: List<String> = emptyList()) = PhraseRules(white, black)

    @Test fun blanca_ignora_mayusculas_y_acentos() {
        for (said in listOf("modo cine", "MODO CINE", "Módo Ciné", "modo   cine!"))
            assertTrue(said, PhraseMatcher.evaluate(said, rules()) is PhraseMatch.Run)
    }

    @Test fun blanca_tolera_un_error_pequeno_pero_no_frases_distintas() {
        assertTrue(PhraseMatcher.evaluate("modo cines", rules()) is PhraseMatch.Run)       // 1 letra de más
        assertTrue(PhraseMatcher.evaluate("modo sine", rules()) is PhraseMatch.Run)        // 1 letra distinta
        assertTrue(PhraseMatcher.evaluate("modo cine por favor", rules()) is PhraseMatch.Run)
        assertTrue(PhraseMatcher.evaluate("modo deporte", rules()) is PhraseMatch.None)
        assertTrue(PhraseMatcher.evaluate("pon el modo cine de la sala y luego algo mas", rules()) is PhraseMatch.None)   // la frase debe ser (casi) toda la oración
    }

    @Test fun frases_cortas_no_toleran_errores() {
        val r = rules(listOf(PhraseEntry("2", "luz", listOf(PhraseCatalog.buildCall(JarvisTool.FLASHLIGHT, mapOf("state" to "on"))!!))))
        assertTrue(PhraseMatcher.evaluate("luz", r) is PhraseMatch.Run)
        assertTrue(PhraseMatcher.evaluate("lus", r) is PhraseMatch.None)
    }

    @Test fun negra_descarta_si_aparece_en_cualquier_parte() {
        val r = rules(black = listOf("ok google"))
        assertTrue(PhraseMatcher.evaluate("oye pon musica ok google", r) is PhraseMatch.Ignore)
        assertTrue(PhraseMatcher.evaluate("OK, Gooogle", r) is PhraseMatch.Ignore)   // tolerancia en frases largas
        assertTrue(PhraseMatcher.evaluate("pon musica", r) is PhraseMatch.None)
    }

    @Test fun negra_va_por_palabras_completas() {
        val r = rules(black = listOf("ruido"))
        assertTrue(PhraseMatcher.evaluate("hay mucho ruido aqui", r) is PhraseMatch.Ignore)
        assertTrue(PhraseMatcher.evaluate("ruidoso", r) is PhraseMatch.None)
    }

    @Test fun la_negra_tiene_prioridad_sobre_la_blanca() {
        val r = rules(black = listOf("cine"))
        assertTrue(PhraseMatcher.evaluate("modo cine", r) is PhraseMatch.Ignore)
    }

    @Test fun sin_reglas_o_sin_texto_no_hace_nada() {
        assertTrue(PhraseMatcher.evaluate("hola", PhraseRules.EMPTY) is PhraseMatch.None)
        assertTrue(PhraseMatcher.evaluate("   ", rules()) is PhraseMatch.None)
    }

    @Test fun json_de_la_blanca_ida_y_vuelta() {
        val back = PhraseMatcher.parseWhitelist(PhraseMatcher.whitelistToJson(listOf(cine())))
        assertEquals(1, back.size)
        assertEquals("Modo cine", back[0].phrase)
        assertEquals(listOf(JarvisTool.BRIGHTNESS, JarvisTool.DND), back[0].calls.map { it.tool })
        assertEquals(20, back[0].calls[0].value)
        assertEquals("on", back[0].calls[1].args["state"])
    }

    @Test fun al_leer_se_valida_y_se_descarta_lo_malo() {
        assertTrue(PhraseMatcher.parseWhitelist("esto no es json").isEmpty())
        assertTrue(PhraseMatcher.parseWhitelist(null).isEmpty())
        val raw = """[
          {"id":"a","phrase":"ok","actions":[{"tool":"dnd","state":"on"}]},
          {"id":"b","phrase":"","actions":[{"tool":"dnd","state":"on"}]},
          {"id":"c","phrase":"sin acciones","actions":[]},
          {"id":"d","phrase":"herramienta rara","actions":[{"tool":"set_wifi","state":"on"}]},
          {"id":"e","phrase":"incompleta","actions":[{"tool":"call"}]},
          {"id":"f","phrase":"repetida","actions":[{"tool":"pause"}]},
          {"id":"g","phrase":"REPETIDA","actions":[{"tool":"next"}]},
          {"id":"h","phrase":"crear playlist","actions":[{"tool":"create_playlist","name":"x"}]}
        ]"""
        val out = PhraseMatcher.parseWhitelist(raw)
        assertEquals(listOf("ok", "repetida"), out.map { it.phrase })
    }

    @Test fun al_leer_se_respetan_los_limites() {
        val many = (1..80).joinToString(",", "[", "]") { """{"id":"$it","phrase":"frase numero $it","actions":[{"tool":"pause"}]}""" }
        assertEquals(PhraseMatcher.MAX_WHITE, PhraseMatcher.parseWhitelist(many).size)
        val long = "a".repeat(PhraseMatcher.MAX_PHRASE + 1)
        assertTrue(PhraseMatcher.parseWhitelist("""[{"id":"x","phrase":"$long","actions":[{"tool":"pause"}]}]""").isEmpty())
        val black = (1..90).joinToString(",", "[", "]") { "\"palabra $it\"" }
        assertEquals(PhraseMatcher.MAX_BLACK, PhraseMatcher.parseBlacklist(black).size)
        assertEquals(listOf("ruido", "tele"), PhraseMatcher.parseBlacklist("""["ruido","RUIDO","","!!","tele"]"""))
    }

    @Test fun validacion_de_frase() {
        assertTrue(PhraseMatcher.isValidPhrase("modo cine"))
        assertFalse(PhraseMatcher.isValidPhrase("a"))
        assertFalse(PhraseMatcher.isValidPhrase("¡¡¡"))
        assertFalse(PhraseMatcher.isValidPhrase("x".repeat(PhraseMatcher.MAX_PHRASE + 1)))
    }

    @Test fun catalogo_construye_con_la_misma_limpieza_que_el_modelo() {
        assertNull(PhraseCatalog.buildCall(JarvisTool.CREATE_PLAYLIST, emptyMap()))   // fuera del catálogo
        val c = PhraseCatalog.buildCall(JarvisTool.CALL, mapOf("number" to "*#06#"))!!
        assertFalse(PhraseCatalog.isComplete(c))
        assertFalse(PhraseCatalog.isComplete(PhraseCatalog.buildCall(JarvisTool.SEND_SMS, mapOf("contact" to "Mamá"))!!))   // falta el texto
        assertTrue(PhraseCatalog.isComplete(PhraseCatalog.buildCall(JarvisTool.SEND_SMS, mapOf("contact" to "Mamá", "text" to "hola"))!!))
        assertNull(PhraseCatalog.find(JarvisTool.TAP))   // "tocar la pantalla" ya no se ofrece en las frases personalizadas
    }

    @Test fun frases_guardadas_con_tap_no_crashean_y_se_ignoran() {
        val json = """[
            {"id":"a","phrase":"solo toco","actions":[{"tool":"tap","x":10,"y":20}]},
            {"id":"b","phrase":"toco y pausa","actions":[{"tool":"tap","text":"Aceptar"},{"tool":"pause"}]}
        ]"""
        val out = PhraseMatcher.parseWhitelist(json)
        assertEquals(1, out.size)                       // la que solo tenía tap se descarta
        assertEquals("toco y pausa", out[0].phrase)
        assertEquals(listOf(JarvisTool.PAUSE), out[0].calls.map { it.tool })   // del resto se quita solo el tap
    }

    @Test fun ecualizador_en_frases_no_tiene_campos_y_es_valido_sin_preset() {
        assertTrue(PhraseCatalog.find(JarvisTool.EQ_PRESET)!!.fields.isEmpty())
        val c = PhraseCatalog.buildCall(JarvisTool.EQ_PRESET, emptyMap())!!
        assertTrue(PhraseCatalog.isComplete(c))
        val json = """[{"id":"e","phrase":"ecualizador","actions":[{"tool":"eq_preset"}]}]"""
        assertEquals(1, PhraseMatcher.parseWhitelist(json).size)
    }

    @Test fun reproducir_cualquier_cancion_es_el_ultimo_comando_y_no_tiene_campos() {
        assertEquals(JarvisTool.PLAY_ANY, PhraseCatalog.tools.last().tool)
        assertTrue(PhraseCatalog.find(JarvisTool.PLAY_ANY)!!.fields.isEmpty())
        val c = PhraseCatalog.buildCall(JarvisTool.PLAY_ANY, emptyMap())!!
        assertTrue(PhraseCatalog.isComplete(c))
        val json = """[{"id":"a","phrase":"ponme algo","actions":[{"tool":"play_any"}]}]"""
        assertEquals(1, PhraseMatcher.parseWhitelist(json).size)
    }

    @Test fun fold_es_el_de_JarvisBrain() {
        assertEquals(JarvisBrain.fold("Módo Ciné!"), PhraseMatcher.fold("Módo Ciné!"))
    }
}
