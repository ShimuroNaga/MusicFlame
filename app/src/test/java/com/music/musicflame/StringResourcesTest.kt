package com.music.musicflame

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Revisa los textos de todos los idiomas: un hueco mal puesto en una traducción puede cerrar la app. */
class StringResourcesTest {

    private class Text(val value: String, val formatted: Boolean)

    // %s, %d, %02d, %.1f, %1$s ... ("%%" es un signo de porcentaje, no un hueco)
    private val slot = Regex("""%(\d+\$)?[-#+0,(]*\d*(?:\.\d+)?([sdfx])""")

    private fun slotsIn(text: String) = slot.findAll(text.replace("%%", "")).toList()

    /** Lista ordenada de (posición, tipo) que el código tiene que llenar. */
    private fun arguments(text: String): List<String> {
        var next = 0
        return slotsIn(text).map { m ->
            val position = m.groupValues[1].dropLast(1).toIntOrNull() ?: ++next
            "$position:${m.groupValues[2]}"
        }.distinct().sorted()
    }

    private val languages: Map<String, Map<String, Text>> by lazy {
        // Gradle corre las pruebas desde la carpeta app/
        val res = File("src/main/res").takeIf { it.isDirectory } ?: File("app/src/main/res")
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        res.listFiles { f -> f.isDirectory && f.name.startsWith("values") }!!.associate { dir ->
            val texts = HashMap<String, Text>()
            for (file in dir.listFiles { f -> f.extension == "xml" }!!) {
                val nodes = builder.parse(file).getElementsByTagName("string")
                for (i in 0 until nodes.length) {
                    val e = nodes.item(i) as Element
                    texts[e.getAttribute("name")] = Text(e.textContent, e.getAttribute("formatted") != "false")
                }
            }
            dir.name to texts
        }
    }

    private val base get() = languages.getValue("values")

    @Test
    fun severalSlotsInOneTextAreNumbered() {
        val bad = languages.flatMap { (lang, texts) ->
            texts.filterValues { t ->
                val found = slotsIn(t.value)
                t.formatted && found.size > 1 && found.any { it.groupValues[1].isEmpty() }
            }.keys.map { "$lang/$it" }
        }
        assertEquals("Usa %1\$s, %2\$s...", emptyList<String>(), bad.sorted())
    }

    @Test
    fun translationsAskForTheSameArgumentsAsSpanish() {
        val bad = languages.flatMap { (lang, texts) ->
            texts.filter { (key, t) -> base[key]?.let { arguments(it.value) != arguments(t.value) } == true }
                .keys.map { "$lang/$it" }
        }
        assertEquals(emptyList<String>(), bad.sorted())
    }

    @Test
    fun translationsHaveNoKeysMissingFromSpanish() {
        assertTrue("No se encontraron textos", base.isNotEmpty())
        val extra = languages.flatMap { (lang, texts) -> (texts.keys - base.keys).map { "$lang/$it" } }
        assertEquals(emptyList<String>(), extra.sorted())
    }
}
