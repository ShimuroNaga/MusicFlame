package com.music.musicflame

import com.music.musicflame.data.JarvisBrain
import com.music.musicflame.data.JarvisCall
import com.music.musicflame.data.JarvisPhoneSpec
import com.music.musicflame.data.JarvisSelector
import com.music.musicflame.data.JarvisStep
import com.music.musicflame.data.JarvisTool
import com.music.musicflame.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la parte pura de Jarvis (atajos sin IA, detección de acciones y confirmaciones). Corren en JVM. */
class JarvisBrainTest {

    private fun song(id: Long) = Song(id = id, title = "t$id", artist = "a", duration = 1000L, path = "/x/$id.mp3")

    @Test fun quickPlan_ecualizador_extrae_el_preset() {
        fun eq(t: String) = JarvisBrain.quickPlan(t)?.calls?.singleOrNull()
        assertEquals(JarvisTool.EQ_PRESET, eq("ecualizador pop")!!.tool)
        assertEquals("pop", eq("Ecualizador Pop")!!.name)
        assertEquals("rock", eq("oye Jarvis, pon el ecualizador en rock por favor")!!.name)
        assertEquals("jazz", eq("ecualizador estilo jazz")!!.name)
        assertEquals("pop", eq("equalizer to pop")!!.name)
        assertNull(eq("ecualizador"))   // sin preset no hay acción
    }

    @Test fun quickPlan_controles_basicos() {
        assertEquals(JarvisTool.PAUSE, JarvisBrain.quickPlan("Pausa")!!.calls[0].tool)
        assertEquals(JarvisTool.NEXT, JarvisBrain.quickPlan("siguiente")!!.calls[0].tool)
        assertEquals(JarvisTool.PREVIOUS, JarvisBrain.quickPlan("canción anterior")!!.calls[0].tool)
        assertEquals(JarvisTool.RESUME, JarvisBrain.quickPlan("continúa")!!.calls[0].tool)
    }

    @Test fun quickPlan_ignora_wake_word_y_cortesias() {
        assertEquals(JarvisTool.PAUSE, JarvisBrain.quickPlan("Oye Jarvis, pausa")!!.calls[0].tool)
        assertEquals(JarvisTool.PAUSE, JarvisBrain.quickPlan("pausa la música por favor")!!.calls[0].tool)
        assertEquals(JarvisTool.NEXT, JarvisBrain.quickPlan("hey Jarvis next please")!!.calls[0].tool)
        assertEquals(15, JarvisBrain.quickPlan("oye Jarvis apaga la música en 15 minutos por favor")!!.calls[0].value)
        assertEquals(15, JarvisBrain.quickPlan("oye Jarvis apágate en 15 min por favor")!!.calls[0].value)
    }

    @Test fun quickPlan_orden_larga_sigue_sin_atajo() {
        assertEquals(null, JarvisBrain.quickPlan("pon una canción que hable del volumen 3 de la playlist de mi hermano por favor gracias"))
    }

    @Test fun quickPlan_temporizador_y_volumen() {
        val sleep = JarvisBrain.quickPlan("apágate en 30 min")!!.calls[0]
        assertEquals(JarvisTool.SLEEP_TIMER, sleep.tool)
        assertEquals(30, sleep.value)
        val vol = JarvisBrain.quickPlan("volumen al 40")!!.calls[0]
        assertEquals(JarvisTool.VOLUME, vol.tool)
        assertEquals(40, vol.value)
        assertEquals("up", JarvisBrain.quickPlan("sube el volumen")!!.calls[0].direction)
        assertEquals("down", JarvisBrain.quickPlan("baja")!!.calls[0].direction)
        assertEquals(JarvisTool.CANCEL_SLEEP_TIMER, JarvisBrain.quickPlan("cancela el temporizador")!!.calls[0].tool)
    }

    @Test fun quickPlan_no_atrapa_peticiones_largas() {
        assertNull(JarvisBrain.quickPlan("pon algo de Daft Punk para estudiar"))
        assertNull(JarvisBrain.quickPlan("hola, ¿cómo estás?"))
    }

    @Test fun confirmQuestion_solo_pide_confirmar_cambios_masivos() {
        val few = JarvisStep(JarvisCall(JarvisTool.UNFAVORITE, JarvisSelector(source = "favorites")), songs = listOf(song(1), song(2)))
        assertNull(JarvisBrain.confirmQuestion(listOf(few), "es"))
        val many = JarvisStep(JarvisCall(JarvisTool.UNFAVORITE, JarvisSelector(source = "favorites")), songs = (1L..5L).map(::song))
        assertNotNull(JarvisBrain.confirmQuestion(listOf(many), "es"))
        val create = JarvisStep(JarvisCall(JarvisTool.CREATE_PLAYLIST), songs = (1L..30L).map(::song), label = "x")
        assertNull(JarvisBrain.confirmQuestion(listOf(create), "es"))   // crear no es destructivo
    }

    @Test fun themedCreatePlaylist_arma_el_pedido_con_artista_o_tema() {
        val ado = JarvisBrain.themedCreatePlaylist("hazme una playlist de Ado", "es")!!.calls.single()
        assertEquals(JarvisTool.CREATE_PLAYLIST, ado.tool)
        assertEquals("ado", ado.songs?.theme)
        assertEquals(30, ado.songs?.count)

        val rock = JarvisBrain.themedCreatePlaylist("crea una playlist de rock de 20 canciones", "es")!!.calls.single()
        assertEquals("rock", rock.songs?.theme)
        assertEquals(20, rock.songs?.count)

        // En ingles "Ado songs" no debe borrar el artista, y "para elegir" no es parte del tema.
        assertEquals("ado", JarvisBrain.themedCreatePlaylist("make me a playlist of Ado songs", "en")!!.calls.single().songs?.theme)
        assertEquals("rock", JarvisBrain.themedCreatePlaylist("hazme una playlist de rock para elegir", "es")!!.calls.single().songs?.theme)
        assertNull(JarvisBrain.themedCreatePlaylist("pon musica", "es"))
    }

    @Test fun quickCreatePlaylists_deja_los_temas_al_modelo() {
        assertNotNull(JarvisBrain.quickCreatePlaylists("dame una playlist aleatoria de 100 canciones", "es"))
        assertNull(JarvisBrain.quickCreatePlaylists("hazme una playlist de rock para elegir", "es"))
    }

    // ---------- Herramientas de teléfono ----------

    @Test fun parsePlan_herramientas_de_telefono() {
        val plan = JarvisBrain.parsePlan("""{"say":"ok","actions":[
            {"tool":"dnd","state":"ON"},
            {"tool":"brightness","value":20},
            {"tool":"set_alarm","hour":7,"minute":30,"label":"gym"},
            {"tool":"open_settings","page":"wifi"},
            {"tool":"scroll","direction":"DOWN"},
            {"tool":"tap","x":100,"y":200},
            {"tool":"set_wifi","state":"on"}
        ]}""")!!
        assertEquals(6, plan.calls.size)   // set_wifi no está en la lista blanca → se ignora (y el plan admite hasta 6 acciones)
        assertEquals("on", plan.calls[0].args["state"])
        assertEquals(20, plan.calls[1].value)
        assertEquals("7", plan.calls[2].args["hour"]); assertEquals("30", plan.calls[2].args["minute"]); assertEquals("gym", plan.calls[2].args["label"])
        assertEquals("wifi", plan.calls[3].args["page"])
        assertEquals("down", plan.calls[4].direction)
        assertEquals("100", plan.calls[5].args["x"])
    }

    @Test fun open_app_lleva_el_nombre_tal_cual() {
        val c = JarvisBrain.parsePlan("""{"actions":[{"tool":"open_app","name":"WhatsApp"}]}""")!!.calls[0]
        assertEquals("WhatsApp", c.name); assertTrue(JarvisPhoneSpec.isComplete(c))
        assertFalse(JarvisPhoneSpec.isComplete(JarvisBrain.parsePlan("""{"actions":[{"tool":"open_app"}]}""")!!.calls[0]))
    }

    @Test fun parsePlan_descarta_parametros_invalidos() {
        val c = JarvisBrain.parsePlan("""{"actions":[
            {"tool":"dnd","state":"maybe"},
            {"tool":"open_settings","page":"developer_options"},
            {"tool":"set_alarm","hour":99,"minute":0},
            {"tool":"set_timer","seconds":999999999}
        ]}""")!!.calls
        assertNull(c[0].args["state"])
        assertNull(c[1].args["page"])
        assertNull(c[2].args["hour"])
        assertEquals("86400", c[3].args["seconds"])   // se acota
        assertTrue(c.none { JarvisPhoneSpec.isComplete(it) && it.tool != JarvisTool.SET_TIMER })
    }

    @Test fun numero_nunca_puede_ser_un_codigo_ussd() {
        assertNull(JarvisPhoneSpec.cleanNumber("*21*5551234#"))
        assertNull(JarvisPhoneSpec.cleanNumber("#06#"))
        assertNull(JarvisPhoneSpec.cleanNumber("llama ya"))
        assertNull(JarvisPhoneSpec.cleanNumber("12"))
        assertEquals("+526641234567", JarvisPhoneSpec.cleanNumber("+52 (664) 123-4567"))
        val c = JarvisBrain.parsePlan("""{"actions":[{"tool":"call","number":"*#06#"}]}""")!!.calls[0]
        assertFalse(JarvisPhoneSpec.isComplete(c))
    }

    @Test fun llamar_sms_y_tap_por_coordenadas_piden_confirmacion() {
        val call = JarvisBrain.parsePlan("""{"actions":[{"tool":"call","contact":"Mamá"}]}""")!!.calls[0]
        val sms = JarvisBrain.parsePlan("""{"actions":[{"tool":"send_sms","contact":"Mamá","text":"voy tarde"}]}""")!!.calls[0]
        val tapXy = JarvisBrain.parsePlan("""{"actions":[{"tool":"tap","x":10,"y":20}]}""")!!.calls[0]
        val tapText = JarvisBrain.parsePlan("""{"actions":[{"tool":"tap","text":"Aceptar"}]}""")!!.calls[0]
        assertTrue(JarvisPhoneSpec.needsConfirmation(call)); assertTrue(JarvisPhoneSpec.needsConfirmation(sms)); assertTrue(JarvisPhoneSpec.needsConfirmation(tapXy))
        assertFalse(JarvisPhoneSpec.needsConfirmation(tapText))
        val q = JarvisBrain.confirmQuestion(listOf(JarvisStep(call, label = "Mamá", target = "5551234")), "es")
        assertNotNull(q); assertTrue(q!!.contains("Mamá"))
        assertNull(JarvisBrain.confirmQuestion(listOf(JarvisStep(tapText)), "es"))
    }

    @Test fun callToJson_y_parseCall_son_inversos() {
        val c = JarvisBrain.parsePlan("""{"actions":[{"tool":"send_sms","number":"5551234","text":"hola"}]}""")!!.calls[0]
        val back = JarvisBrain.parseCall(JarvisBrain.callToJson(c))!!
        assertEquals(JarvisTool.SEND_SMS, back.tool); assertEquals(c.args, back.args)
    }
}
