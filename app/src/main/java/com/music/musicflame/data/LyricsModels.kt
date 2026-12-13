package com.music.musicflame.data

import java.util.Locale

/** Marca interna: "esta palabra todavía no tiene fin conocido" (se resuelve en [finalizeWordEnds]). */
internal const val END_UNKNOWN = -1L

/**
 * Una palabra (o sílaba) de una línea sincronizada palabra por palabra.
 * [startMs]/[endMs] en milisegundos. [text] conserva el espacio final si lo traía el
 * archivo, así que concatenar los `text` de una línea reproduce su espaciado original.
 */
data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Una línea de letra con su marca de tiempo (en milisegundos) si se conoce.
 * timeMs == null significa que la letra no está sincronizada (texto plano),
 * y por lo tanto se muestra completa, sin resaltado por línea.
 *
 * [words] es null cuando la línea solo está sincronizada a nivel de línea. Si trae
 * palabras (LRC "enhanced", TTML o SYLT), LyricsView resalta palabra por palabra.
 */
data class LyricLine(
    val timeMs: Long?,
    val text: String,
    val words: List<LyricWord>? = null
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean
) {
    companion object {
        val EMPTY = ParsedLyrics(emptyList(), isSynced = false)
    }

    /** true si al menos una línea trae sincronía palabra por palabra. */
    val hasWordSync: Boolean = isSynced && lines.any { !it.words.isNullOrEmpty() }

    /** 0 = vacía, 1 = texto plano, 2 = sincronizada por línea, 3 = sincronizada por palabra. */
    fun quality(): Int = when {
        lines.isEmpty() -> 0
        hasWordSync -> 3
        isSynced -> 2
        else -> 1
    }

    /** Índice de la línea activa para una posición de reproducción dada. */
    fun activeIndex(positionMs: Long): Int {
        if (!isSynced || lines.isEmpty()) return -1
        var result = -1
        for (i in lines.indices) {
            val t = lines[i].timeMs ?: continue
            if (t <= positionMs) result = i else break
        }
        return result
    }

    /**
     * Serializa a texto que [LyricsParser.parse] vuelve a leer igual: LRC con marcas por
     * palabra (`[mm:ss.xxx]<mm:ss.xxx>palabra <mm:ss.xxx>palabra <mm:ss.xxx>`) si hay
     * palabras, LRC normal por línea si no, o texto plano si la letra no está sincronizada.
     * Se usa para guardar en LyricsRepository letras que vienen de formatos binarios (SYLT).
     */
    fun toEnhancedLrc(): String {
        if (!isSynced) return lines.joinToString("\n") { it.text }
        val sb = StringBuilder()
        for (line in lines) {
            val t = line.timeMs ?: continue
            sb.append('[').append(clock(t)).append(']')
            val w = line.words
            if (w.isNullOrEmpty()) {
                sb.append(line.text)
            } else {
                for (word in w) sb.append('<').append(clock(word.startMs)).append('>').append(word.text)
                sb.append('<').append(clock(w.last().endMs)).append('>')
            }
            sb.append('\n')
        }
        return sb.toString().trimEnd()
    }

    private fun clock(ms: Long): String {
        val v = ms.coerceAtLeast(0L)
        return String.format(Locale.ROOT, "%02d:%02d.%03d", v / 60_000, (v / 1000) % 60, v % 1000)
    }
}

/**
 * Resuelve los fines de palabra que quedaron en [END_UNKNOWN]: la última palabra de una
 * línea termina cuando empieza la siguiente línea (con tope de 8 s por si hay un
 * instrumental largo en medio), o 1.5 s después de su inicio si no hay línea siguiente.
 * Recibe las líneas YA ordenadas por tiempo.
 */
internal fun finalizeWordEnds(lines: List<LyricLine>): List<LyricLine> {
    val out = ArrayList<LyricLine>(lines.size)
    var nextLineStart: Long? = null
    for (i in lines.indices.reversed()) {
        val line = lines[i]
        val w = line.words
        if (w == null || w.none { it.endMs == END_UNKNOWN }) {
            out.add(line)
        } else {
            val fixed = ArrayList<LyricWord>(w.size)
            for (j in w.indices) {
                val cur = w[j]
                if (cur.endMs != END_UNKNOWN) {
                    fixed.add(cur)
                    continue
                }
                val end = if (j + 1 < w.size) {
                    w[j + 1].startMs
                } else {
                    nextLineStart?.let { minOf(it, cur.startMs + 8_000L) } ?: (cur.startMs + 1_500L)
                }
                fixed.add(cur.copy(endMs = maxOf(end, cur.startMs)))
            }
            out.add(line.copy(words = fixed))
        }
        nextLineStart = line.timeMs ?: nextLineStart
    }
    out.reverse()
    return out
}

/**
 * Parser de letras. Soporta:
 *  - LRC estándar ("[mm:ss.xx] texto", con múltiples marcas de tiempo por línea).
 *  - LRC "enhanced" con marcas por palabra: "[mm:ss.xx]<mm:ss.xx>Hola <mm:ss.xx>mundo <mm:ss.xx>"
 *    (la marca final, si existe, es el fin de la última palabra; una marca sin texto entre
 *    dos palabras es el fin de la anterior). También acepta líneas con marcas por palabra
 *    pero sin la marca de línea.
 *  - TTML (Apple Music y similares), ver [TtmlLyricsParser].
 * y cae de forma segura a texto plano si no detecta marcas de tiempo válidas.
 */
object LyricsParser {

    private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG_REGEX = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")

    fun parse(raw: String): ParsedLyrics {
        if (raw.isBlank()) return ParsedLyrics.EMPTY

        val head = raw.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (TtmlLyricsParser.looksLikeTtml(head)) {
            TtmlLyricsParser.parse(head)?.let { return it }
        }
        return parseLrc(raw)
    }

    private fun tagMs(m: MatchResult): Long {
        val min = m.groupValues[1].toLongOrNull() ?: 0L
        val sec = m.groupValues[2].toLongOrNull() ?: 0L
        val fracRaw = m.groupValues[3]
        val fracMs = when (fracRaw.length) {
            0 -> 0L
            1 -> fracRaw.toLong() * 100L
            2 -> fracRaw.toLong() * 10L
            else -> fracRaw.take(3).toLong()
        }
        return (min * 60_000L) + (sec * 1000L) + fracMs
    }

    /**
     * Convierte el cuerpo de una línea con marcas `<mm:ss.xx>` en palabras. El texto previo a
     * la primera marca (si no es solo espacio) arranca en [lineStartMs]. Un segmento sin texto
     * cierra la palabra anterior (y le aporta su espacio). La última palabra puede quedar con
     * [END_UNKNOWN].
     */
    private fun parseWords(body: String, tags: List<MatchResult>, lineStartMs: Long): List<LyricWord> {
        val starts = ArrayList<Long>()
        val texts = ArrayList<String>()
        val lead = body.substring(0, tags.first().range.first)
        if (lead.isNotBlank()) {
            starts.add(lineStartMs)
            texts.add(lead)
        }
        tags.forEachIndexed { i, m ->
            val segEnd = if (i + 1 < tags.size) tags[i + 1].range.first else body.length
            starts.add(tagMs(m))
            texts.add(body.substring(m.range.last + 1, segEnd))
        }

        val words = ArrayList<LyricWord>()
        for (i in starts.indices) {
            val start = starts[i]
            val text = texts[i]
            if (text.isBlank()) {
                if (words.isNotEmpty()) {
                    val prev = words.last()
                    val end = if (prev.endMs == END_UNKNOWN) maxOf(start, prev.startMs) else prev.endMs
                    words[words.lastIndex] = prev.copy(endMs = end, text = prev.text + text)
                }
                continue
            }
            if (words.isNotEmpty() && words.last().endMs == END_UNKNOWN) {
                val prev = words.last()
                words[words.lastIndex] = prev.copy(endMs = maxOf(start, prev.startMs))
            }
            words.add(LyricWord(start, END_UNKNOWN, text))
        }
        if (words.isNotEmpty()) {
            val last = words.last()
            words[words.lastIndex] = last.copy(text = last.text.trimEnd())
        }
        return words
    }

    private fun parseLrc(raw: String): ParsedLyrics {
        val rawLines = raw.lines()
        val timed = mutableListOf<LyricLine>()
        var foundAnyTimestamp = false

        for (rawLine in rawLines) {
            val matches = LRC_TAG_REGEX.findAll(rawLine).toList()
            val bodyStart = if (matches.isEmpty()) 0 else matches.last().range.last + 1
            val body = rawLine.substring(bodyStart)
            val wordTags = WORD_TAG_REGEX.findAll(body).toList()

            if (matches.isEmpty()) {
                if (wordTags.isNotEmpty()) {
                    // Marcas por palabra sin marca de línea: la línea arranca con su primera palabra.
                    val words = parseWords(body, wordTags, tagMs(wordTags.first()))
                    if (words.isNotEmpty()) {
                        foundAnyTimestamp = true
                        val text = words.joinToString("") { it.text }.trim()
                        timed.add(LyricLine(words.first().startMs, text, words.takeIf { it.size >= 2 }))
                        continue
                    }
                }
                val text = rawLine.trim()
                if (text.isNotEmpty() && !text.startsWith("[")) {
                    // Línea sin marca de tiempo dentro de un LRC: se conserva sin tiempo.
                    timed.add(LyricLine(timeMs = null, text = text))
                }
                continue
            }

            foundAnyTimestamp = true
            val lineTimes = matches.map { tagMs(it) }

            if (wordTags.isNotEmpty()) {
                val words = parseWords(body, wordTags, lineTimes.first())
                if (words.isNotEmpty()) {
                    val text = words.joinToString("") { it.text }.trim()
                    timed.add(LyricLine(lineTimes.first(), text, words.takeIf { it.size >= 2 }))
                    // Repeticiones ([t1][t2]texto): las palabras solo valen para la primera marca.
                    lineTimes.drop(1).forEach { timed.add(LyricLine(it, text)) }
                    continue
                }
            }

            val text = body.replace(WORD_TAG_REGEX, "").trim()
            if (text.isNotEmpty()) {
                lineTimes.forEach { timed.add(LyricLine(timeMs = it, text = text)) }
            }
        }

        if (!foundAnyTimestamp) {
            // Texto plano: cada línea no vacía es una línea de letra sin tiempo.
            val plain = rawLines.map { it.trim() }.filter { it.isNotEmpty() }
                .map { LyricLine(timeMs = null, text = it) }
            return ParsedLyrics(lines = plain, isSynced = false)
        }

        val sorted = timed.filter { it.timeMs != null }.sortedBy { it.timeMs }
        return ParsedLyrics(lines = finalizeWordEnds(sorted), isSynced = true)
    }
}
