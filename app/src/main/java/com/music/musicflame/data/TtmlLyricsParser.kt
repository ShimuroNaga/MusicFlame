package com.music.musicflame.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToLong

/**
 * Parser de letras en TTML (el formato que usa Apple Music para letras palabra por palabra).
 *
 * Estructura esperada: cada `<p begin=".." end="..">` es una línea; dentro, cada
 * `<span begin=".." end="..">` es una palabra o sílaba, y el espacio ENTRE spans (nodo de
 * texto) es el espacio entre palabras. Si un `<p>` no trae spans con tiempo, queda como línea
 * sincronizada solo por línea. Los tiempos se toman como absolutos (así los escribe Apple).
 */
object TtmlLyricsParser {

    private val ROOT_REGEX = Regex("""<(\w+:)?tt[\s>]""")
    private val SPACES = Regex("""\s+""")
    private val OFFSET_TIME = Regex("""^(\d+(?:\.\d+)?)(ms|h|m|s)$""")

    fun looksLikeTtml(s: String): Boolean {
        if (s.startsWith("<tt") || s.startsWith("<tt:")) return true
        return s.startsWith("<?xml") && ROOT_REGEX.containsMatchIn(s.take(4000))
    }

    private class Tok(val text: String, val begin: Long?, val end: Long?)

    fun parse(xml: String): ParsedLyrics? {
        val doc = try {
            val factory = DocumentBuilderFactory.newInstance()
            // Bloquea entidades externas / DOCTYPE donde el parser lo permita (en Android algunos
            // features no existen y lanzan; no pasa nada, ese parser no resuelve entidades externas).
            try { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
            try { factory.isExpandEntityReferences = false } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
            factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
            return null
        }

        val paragraphs = ArrayList<Element>()
        collectParagraphs(doc.documentElement, paragraphs)
        if (paragraphs.isEmpty()) return null

        val lines = ArrayList<LyricLine>()
        for (p in paragraphs) {
            val pBegin = parseClock(p.getAttribute("begin").ifEmpty { null })
            val pEnd = parseClock(p.getAttribute("end").ifEmpty { null })
                ?: pBegin?.let { b -> parseClock(p.getAttribute("dur").ifEmpty { null })?.let { b + it } }

            val toks = ArrayList<Tok>()
            flatten(p, toks)

            val words = ArrayList<LyricWord>()
            val plain = StringBuilder()
            for (t in toks) {
                if (t.begin != null) {
                    words.add(LyricWord(t.begin, t.end ?: END_UNKNOWN, t.text))
                } else if (t.text.isBlank()) {
                    // Espacio entre spans: pertenece a la palabra anterior.
                    if (words.isNotEmpty()) {
                        val prev = words.last()
                        if (!prev.text.endsWith(" ")) words[words.lastIndex] = prev.copy(text = prev.text + " ")
                    } else if (plain.isNotEmpty()) {
                        plain.append(' ')
                    }
                } else if (words.isEmpty()) {
                    plain.append(t.text)
                }
            }

            if (words.size >= 2) {
                val last = words.last()
                words[words.lastIndex] = last.copy(
                    text = last.text.trimEnd(),
                    endMs = if (last.endMs == END_UNKNOWN && pEnd != null) pEnd else last.endMs
                )
                val text = words.joinToString("") { it.text }.trim()
                if (text.isNotEmpty()) lines.add(LyricLine(pBegin ?: words.first().startMs, text, words))
            } else {
                val text = (if (words.size == 1) words[0].text else plain.toString()).trim()
                val time = pBegin ?: words.firstOrNull()?.startMs
                if (text.isNotEmpty() && time != null) lines.add(LyricLine(time, text))
            }
        }
        if (lines.isEmpty()) return null

        val sorted = lines.sortedBy { it.timeMs }
        return ParsedLyrics(finalizeWordEnds(sorted), isSynced = true)
    }

    private fun localName(n: Node): String = n.nodeName.substringAfter(':')

    private fun collectParagraphs(node: Node, out: MutableList<Element>) {
        var child = node.firstChild
        while (child != null) {
            if (child.nodeType == Node.ELEMENT_NODE) {
                if (localName(child) == "p") out.add(child as Element) else collectParagraphs(child, out)
            }
            child = child.nextSibling
        }
    }

    private fun hasElementChildren(e: Element): Boolean {
        var c = e.firstChild
        while (c != null) {
            if (c.nodeType == Node.ELEMENT_NODE) return true
            c = c.nextSibling
        }
        return false
    }

    private fun flatten(node: Node, out: MutableList<Tok>) {
        var child = node.firstChild
        while (child != null) {
            when (child.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE ->
                    out.add(Tok((child.nodeValue ?: "").replace(SPACES, " "), null, null))
                Node.ELEMENT_NODE -> {
                    val e = child as Element
                    when (localName(e)) {
                        "br" -> out.add(Tok(" ", null, null))
                        "span" -> {
                            val begin = parseClock(e.getAttribute("begin").ifEmpty { null })
                            if (begin != null && !hasElementChildren(e)) {
                                val end = parseClock(e.getAttribute("end").ifEmpty { null })
                                    ?: parseClock(e.getAttribute("dur").ifEmpty { null })?.let { begin + it }
                                out.add(Tok((e.textContent ?: "").replace(SPACES, " "), begin, end))
                            } else {
                                flatten(e, out)
                            }
                        }
                        else -> flatten(e, out)
                    }
                }
            }
            child = child.nextSibling
        }
    }

    /** Acepta "hh:mm:ss.fff", "mm:ss.fff", "ss.fff", "hh:mm:ss:ff" (30 fps) y "12.5s" / "1500ms" / "2m" / "1h". */
    internal fun parseClock(raw: String?): Long? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        OFFSET_TIME.find(s)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return null
            val factor = when (m.groupValues[2]) {
                "h" -> 3_600_000.0
                "m" -> 60_000.0
                "s" -> 1000.0
                else -> 1.0
            }
            return (v * factor).roundToLong()
        }
        val parts = s.split(':')
        val seconds: Double = try {
            when (parts.size) {
                1 -> parts[0].toDouble()
                2 -> parts[0].toDouble() * 60 + parts[1].toDouble()
                3 -> parts[0].toDouble() * 3600 + parts[1].toDouble() * 60 + parts[2].toDouble()
                4 -> parts[0].toDouble() * 3600 + parts[1].toDouble() * 60 + parts[2].toDouble() + parts[3].toDouble() / 30.0
                else -> return null
            }
        } catch (_: NumberFormatException) {
            return null
        }
        return (seconds * 1000.0).roundToLong()
    }
}
