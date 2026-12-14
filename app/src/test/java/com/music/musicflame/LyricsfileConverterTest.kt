package com.music.musicflame

import com.music.musicflame.data.LyricsfileConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Letras inventadas: solo sirven para comprobar el formato Lyricsfile de LRCLIB. */
class LyricsfileConverterTest {

    private val indented = """
        version: "1.0"
        metadata:
          title: Cancion de prueba
        lines:
          - text: "Una manzana roja"
            start_ms: 4000
            end_ms: 7000
            words:
              - text: "Una "
                start_ms: 4000
              - text: "manzana "
                start_ms: 4400
                end_ms: 5200
              - text: "roja"
                start_ms: 5500
          - text: "La luna"
            start_ms: 8000
            words:
              - text: "La "
                start_ms: 8000
              - text: "luna"
                start_ms: 8300
    """.trimIndent()

    // Así lo emiten las librerías YAML tipo serde: listas sin sangría y comillas simples.
    private val indentless = """
        version: '1.0'
        lines:
        - text: Hola mundo
          start_ms: 1000
          words:
          - text: 'Hola '
            start_ms: 1000
          - text: mundo
            start_ms: 1600
        - text: 'Otra: con dos puntos'
          start_ms: 3000
          words: []
        plain: |
          Hola mundo
          Otra: con dos puntos
    """.trimIndent()

    @Test
    fun `lee palabras con su espacio final y sus tiempos`() {
        val parsed = LyricsfileConverter.toParsedLyrics(indented)
        assertNotNull(parsed)
        assertTrue(parsed!!.hasWordSync)
        val words = parsed.lines[0].words!!
        assertEquals(listOf("Una ", "manzana ", "roja"), words.map { it.text })
        assertEquals(4400L, words[0].endMs)   // termina cuando empieza la siguiente
        assertEquals(5200L, words[1].endMs)   // fin explícito del archivo
        assertEquals(7000L, words[2].endMs)   // fin de la línea
    }

    @Test
    fun `acepta listas sin sangria y comillas simples`() {
        val parsed = LyricsfileConverter.toParsedLyrics(indentless)!!
        assertEquals(2, parsed.lines.size)
        assertEquals(2, parsed.lines[0].words?.size)
        assertEquals("Otra: con dos puntos", parsed.lines[1].text)
        assertNull(parsed.lines[1].words)
    }

    @Test
    fun `genera LRC enhanced que conserva los tiempos`() {
        val lrc = LyricsfileConverter.toEnhancedLrc(indented)!!
        assertTrue(lrc.startsWith("[00:04.000]<00:04.000>Una <00:04.400>manzana <00:05.500>roja<00:07.000>"))
    }

    @Test
    fun `solo por linea produce LRC normal`() {
        val yaml = "lines:\n  - text: Uno\n    start_ms: 500\n  - text: Dos\n    start_ms: 2500\n"
        assertEquals("[00:00.500]Uno\n[00:02.500]Dos", LyricsfileConverter.toEnhancedLrc(yaml))
    }

    @Test
    fun `ordena por tiempo y conserva el orden en empates`() {
        val yaml = "lines:\n  - text: C\n    start_ms: 6000\n  - text: A\n    start_ms: 1000\n  - text: B\n    start_ms: 1000\n"
        assertEquals(listOf("A", "B", "C"), LyricsfileConverter.toParsedLyrics(yaml)!!.lines.map { it.text })
    }

    @Test
    fun `sin tiempos o con basura devuelve null para caer a syncedLyrics`() {
        assertNull(LyricsfileConverter.toEnhancedLrc("version: '1.0'\nplain: |\n  hola\n"))
        assertNull(LyricsfileConverter.toEnhancedLrc("esto no es yaml: [[["))
        assertNull(LyricsfileConverter.toEnhancedLrc(""))
    }
}
