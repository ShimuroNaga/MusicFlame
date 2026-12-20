package com.music.musicflame.data

/**
 * Convierte el campo `lyricsfile` (YAML) que lrclib.net devuelve en cada registro al formato
 * que el resto de la app ya sabe leer. Así el dibujo palabra por palabra de LyricsView
 * no cambia: Lyricsfile -> [ParsedLyrics] -> LRC "enhanced" -> [LyricsParser].
 *
 * Estructura que lee (la parte que importa de Lyricsfile 1.0):
 *
 *     lines:
 *       - text: "..."
 *         start_ms: 12000
 *         end_ms: 15000
 *         words:
 *           - text: "palabra "
 *             start_ms: 12000
 *             end_ms: 12400      # opcional
 *
 * Todo lo demás (metadatos, `plain`, campos desconocidos) se ignora. Si el YAML no se puede
 * leer o no trae tiempos, devuelve null y quien llama cae a `syncedLyrics` / `plainLyrics`.
 */
object LyricsfileConverter {

    /** LRC enhanced listo para guardar o para [LyricsParser.parse]; null si no hay tiempos. */
    fun toEnhancedLrc(yaml: String): String? =
        toParsedLyrics(yaml)?.toEnhancedLrc()?.takeIf { it.isNotBlank() }

    fun toParsedLyrics(yaml: String): ParsedLyrics? = try {
        build(yaml)
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        null
    }

    private fun build(yaml: String): ParsedLyrics? {
        val root = MiniYaml.parse(yaml) as? Map<*, *> ?: return null
        val rawLines = root["lines"] as? List<*> ?: return null

        val lines = ArrayList<LyricLine>()
        for (item in rawLines) {
            val m = item as? Map<*, *> ?: continue
            val start = ms(m["start_ms"] ?: m["start"]) ?: continue
            val lineEnd = ms(m["end_ms"] ?: m["end"])
            val text = (m["text"] as? String).orEmpty()

            val words = ArrayList<LyricWord>()
            (m["words"] as? List<*>)?.forEach { w ->
                val wm = w as? Map<*, *> ?: return@forEach
                val wStart = ms(wm["start_ms"] ?: wm["start"]) ?: return@forEach
                val wText = wm["text"] as? String ?: return@forEach
                val wEnd = ms(wm["end_ms"] ?: wm["end"]) ?: END_UNKNOWN
                if (wText.isNotEmpty()) words.add(LyricWord(wStart, wEnd, wText))
            }
            words.sortBy { it.startMs }

            // El fin de la última palabra es el fin de la línea si el archivo lo trae.
            if (lineEnd != null && words.isNotEmpty() && words.last().endMs == END_UNKNOWN) {
                val last = words.last()
                words[words.lastIndex] = last.copy(endMs = maxOf(lineEnd, last.startMs))
            }
            // Igual que LyricsParser: una sola palabra no necesita resaltado por palabra.
            val shown = text.trim().ifEmpty { words.joinToString("") { it.text }.trim() }
            lines.add(LyricLine(start, shown, words.takeIf { it.size >= 2 }))
        }
        if (lines.isEmpty()) return null

        // sortedBy es estable: las líneas con el mismo inicio (voces superpuestas) conservan su orden.
        val sorted = lines.sortedBy { it.timeMs ?: 0L }
        return ParsedLyrics(finalizeWordEnds(sorted), isSynced = true)
    }

    private fun ms(v: Any?): Long? {
        val s = (v as? String)?.trim() ?: return null
        return s.toLongOrNull() ?: s.toDoubleOrNull()?.toLong()
    }
}

/**
 * Lector mínimo de YAML en bloque: mapas, listas (con o sin sangría bajo su clave), textos
 * planos, entre comillas simples o dobles, `[]`, `{}` y bloques `|` / `>`. Alcanza para lo que
 * emite lrclib.net en `lyricsfile`, sin sumar una librería (SnakeYAML usa java.beans, que
 * Android no trae). Los valores escalares se devuelven como String.
 */
internal class MiniYaml private constructor(src: String) {

    private class Ln(val raw: String) {
        val blank = raw.isBlank()
        var indent = raw.length - raw.trimStart(' ').length
        var text = raw.trim()
        val comment = text.startsWith("#") || text == "---" || text == "..."
        val skip get() = blank || comment
    }

    private val lns: List<Ln> = src.replace("\r\n", "\n").replace('\r', '\n')
        .removePrefix("\uFEFF").split('\n').map { Ln(it) }
    private var pos = 0

    companion object {
        private val ENTRY = Regex("""^([A-Za-z0-9_][A-Za-z0-9_ .\-]*?):(?:\s+(.*))?$""")

        fun parse(src: String): Any? = MiniYaml(src).document()
    }

    private fun peek(): Ln? {
        while (pos < lns.size && lns[pos].skip) pos++
        return lns.getOrNull(pos)
    }

    private fun document(): Any? {
        val first = peek() ?: return null
        return block(first.indent)
    }

    private fun isSeqItem(t: String) = t == "-" || t.startsWith("- ")

    private fun block(indent: Int): Any? {
        val l = peek() ?: return null
        return when {
            isSeqItem(l.text) -> seq(l.indent)
            ENTRY.matches(l.text) -> map(l.indent)
            else -> { pos++; scalar(l.text) }
        }
    }

    private fun seq(indent: Int): List<Any?> {
        val out = ArrayList<Any?>()
        while (true) {
            val l = peek() ?: break
            if (l.indent != indent || !isSeqItem(l.text)) break
            val rest = l.text.substring(1)
            val body = rest.trimStart()
            if (body.isEmpty() || body.startsWith("#")) {
                pos++
                val next = peek()
                out.add(if (next != null && next.indent > indent) block(next.indent) else null)
                continue
            }
            // El contenido tras "- " se trata como una línea con sangría virtual.
            l.indent = indent + 1 + (rest.length - body.length)
            l.text = body
            when {
                isSeqItem(body) -> out.add(seq(l.indent))
                ENTRY.matches(body) -> out.add(map(l.indent))
                else -> { pos++; out.add(scalar(body)) }
            }
        }
        return out
    }

    private fun map(indent: Int): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        while (true) {
            val l = peek() ?: break
            if (l.indent != indent || isSeqItem(l.text)) break
            val m = ENTRY.matchEntire(l.text) ?: break
            val key = m.groupValues[1].trim()
            val value = m.groupValues[2].trim()
            pos++
            out[key] = when {
                value.isEmpty() || value.startsWith("#") -> {
                    val next = peek()
                    when {
                        next == null -> null
                        next.indent > indent -> block(next.indent)
                        // Lista sin sangría bajo su clave ("words:\n- text: ...").
                        next.indent == indent && isSeqItem(next.text) -> seq(indent)
                        else -> null
                    }
                }
                value.startsWith("|") || value.startsWith(">") -> blockScalar(value, indent)
                value.startsWith("\"") || value.startsWith("'") -> quoted(value)
                else -> {
                    // Texto plano que sigue en las líneas siguientes (más sangradas).
                    val sb = StringBuilder(stripComment(value))
                    while (true) {
                        val next = peek() ?: break
                        if (next.indent <= indent) break
                        sb.append(' ').append(stripComment(next.text))
                        pos++
                    }
                    scalar(sb.toString())
                }
            }
        }
        return out
    }

    private fun blockScalar(header: String, parentIndent: Int): String {
        val folded = header.startsWith(">")
        val parts = ArrayList<String>()
        var blockIndent = -1
        while (pos < lns.size) {
            val l = lns[pos]
            if (l.blank) { parts.add(""); pos++; continue }
            if (l.indent <= parentIndent) break
            if (blockIndent < 0) blockIndent = l.indent
            parts.add(l.raw.trimEnd().substring(minOf(blockIndent, l.indent)))
            pos++
        }
        while (parts.isNotEmpty() && parts.last().isEmpty()) parts.removeAt(parts.lastIndex)
        return parts.joinToString(if (folded) " " else "\n")
    }

    private fun stripComment(s: String): String {
        val i = Regex("""\s#""").find(s)?.range?.first ?: return s.trim()
        return s.substring(0, i).trim()
    }

    /** Texto entre comillas; si no cierra en la misma línea, sigue en las siguientes. */
    private fun quoted(first: String): String {
        var s = first
        while (true) {
            val r = unquote(s)
            if (r != null) return r
            if (pos >= lns.size) return s.substring(1)
            s += " " + lns[pos].text
            pos++
        }
    }

    /** null si la cita no está cerrada todavía. */
    private fun unquote(s: String): String? {
        val q = s[0]
        val sb = StringBuilder()
        var i = 1
        while (i < s.length) {
            val c = s[i]
            if (q == '\'') {
                if (c == '\'') {
                    if (i + 1 < s.length && s[i + 1] == '\'') { sb.append('\''); i += 2; continue }
                    return sb.toString()
                }
                sb.append(c); i++
            } else {
                if (c == '"') return sb.toString()
                if (c == '\\' && i + 1 < s.length) {
                    val e = s[i + 1]
                    i += 2
                    when (e) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        '0' -> sb.append('\u0000'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                        'e' -> sb.append('\u001B'); 'a' -> sb.append('\u0007'); 'v' -> sb.append('\u000B')
                        '_' -> sb.append('\u00A0'); 'N' -> sb.append('\u0085')
                        'L' -> sb.append('\u2028'); 'P' -> sb.append('\u2029')
                        ' ' -> sb.append(' '); '/' -> sb.append('/')
                        '"' -> sb.append('"'); '\\' -> sb.append('\\')
                        'x', 'u', 'U' -> {
                            val n = when (e) { 'x' -> 2; 'u' -> 4; else -> 8 }
                            if (i + n > s.length) return null
                            val cp = s.substring(i, i + n).toIntOrNull(16) ?: return null
                            sb.appendCodePoint(cp)
                            i += n
                        }
                        else -> sb.append(e)
                    }
                    continue
                }
                sb.append(c); i++
            }
        }
        return null
    }

    private fun scalar(s0: String): Any? {
        val s = s0.trim()
        return when {
            s.startsWith("\"") || s.startsWith("'") -> unquote(s) ?: s
            s == "[]" -> emptyList<Any?>()
            s == "{}" -> emptyMap<String, Any?>()
            s == "~" || s == "null" -> null
            else -> stripComment(s)
        }
    }
}
