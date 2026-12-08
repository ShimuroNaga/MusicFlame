package com.music.musicflame

import com.music.musicflame.data.JarvisBrain
import com.music.musicflame.data.JarvisCall
import com.music.musicflame.data.JarvisSelector
import com.music.musicflame.data.JarvisStep
import com.music.musicflame.data.JarvisTool
import com.music.musicflame.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la parte pura de Jarvis (atajos sin IA, detección de acciones y confirmaciones). Corren en JVM. */
class JarvisBrainTest {

    private fun song(id: Long) = Song(id = id, title = "t$id", artist = "a", duration = 1000L, path = "/x/$id.mp3")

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
}
