package com.music.musicflame.data

import java.io.ByteArrayInputStream
import java.io.InputStream

/** Letra leída de las etiquetas ID3v2 de un mp3: [synced] viene de SYLT, [unsyncedText] de USLT. */
class Id3Lyrics(val synced: ParsedLyrics?, val unsyncedText: String?)

/**
 * Lector mínimo de ID3v2.2/2.3/2.4 (Kotlin puro, sin librerías) SOLO para los frames de letra:
 * SYLT (letra sincronizada, en milisegundos) y USLT (letra de texto, que a veces trae LRC adentro).
 * Recorre los frames saltándose los demás (carátulas incluidas) sin cargarlos en memoria.
 */
object Id3LyricsReader {

    private const val MAX_FRAME_BYTES = 1_000_000
    private const val MAX_TAG_FOR_UNSYNC = 16L * 1024 * 1024

    fun read(input: InputStream): Id3Lyrics? = try {
        readInternal(input)
    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
        null
    }

    private fun readInternal(input: InputStream): Id3Lyrics? {
        val header = ByteArray(10)
        if (!readFully(input, header, 10)) return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
        val version = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        if (version !in 2..4) return null
        if (version == 2 && (flags and 0x40) != 0) return null // v2.2 con compresión: no soportado
        var remaining = synchsafe(header, 6).toLong()

        var stream: InputStream = input
        if ((flags and 0x80) != 0 && version < 4) {
            // Desincronización global (v2.2/2.3): hay que deshacerla antes de leer tamaños.
            if (remaining > MAX_TAG_FOR_UNSYNC) return null
            val all = ByteArray(remaining.toInt())
            if (!readFully(input, all, all.size)) return null
            val clean = removeUnsync(all)
            stream = ByteArrayInputStream(clean)
            remaining = clean.size.toLong()
        }

        if ((flags and 0x40) != 0 && version >= 3) {
            val eh = ByteArray(4)
            if (!readFully(stream, eh, 4)) return null
            val ehSize = if (version == 4) synchsafe(eh, 0).toLong() - 4 else be32(eh, 0)
            if (ehSize < 0 || !skipFully(stream, ehSize)) return null
            remaining -= 4 + ehSize
        }

        val idLen = if (version == 2) 3 else 4
        val hdrLen = if (version == 2) 6 else 10
        val hdr = ByteArray(hdrLen)
        var sylt: ParsedLyrics? = null
        var uslt: String? = null

        while (remaining >= hdrLen) {
            if (!readFully(stream, hdr, hdrLen)) break
            remaining -= hdrLen
            if (hdr[0].toInt() == 0) break // relleno (padding)
            val id = String(hdr, 0, idLen, Charsets.ISO_8859_1)
            val size: Long = when (version) {
                2 -> ((hdr[3].toLong() and 0xFF) shl 16) or ((hdr[4].toLong() and 0xFF) shl 8) or (hdr[5].toLong() and 0xFF)
                3 -> be32(hdr, 4)
                else -> synchsafe(hdr, 4).toLong()
            }
            if (size < 0 || size > remaining) break

            val wanted = id == "SYLT" || id == "SLT" || id == "USLT" || id == "ULT"
            if (!wanted || size > MAX_FRAME_BYTES) {
                if (!skipFully(stream, size)) break
                remaining -= size
                continue
            }
            val data = ByteArray(size.toInt())
            if (!readFully(stream, data, data.size)) break
            remaining -= size

            val payload = framePayload(version, hdr, data) ?: continue
            if (id == "SYLT" || id == "SLT") {
                if (sylt == null) sylt = decodeSylt(payload)
            } else if (uslt == null) {
                uslt = decodeUslt(payload)
            }
            if (sylt != null && uslt != null) break
        }
        return if (sylt == null && uslt == null) null else Id3Lyrics(sylt, uslt)
    }

    /** Quita relleno de la cabecera del frame (agrupación, longitud de datos) y descomprime la desincronización. */
    private fun framePayload(version: Int, hdr: ByteArray, data: ByteArray): ByteArray? {
        if (version == 2) return data
        val f2 = hdr[9].toInt() and 0xFF
        var off = 0
        var out = data
        if (version == 3) {
            if ((f2 and 0xC0) != 0) return null // comprimido o cifrado
            if ((f2 and 0x20) != 0) off += 1
        } else {
            if ((f2 and 0x0C) != 0) return null // comprimido o cifrado
            if ((f2 and 0x40) != 0) off += 1
            if ((f2 and 0x01) != 0) off += 4
        }
        if (off > data.size) return null
        if (off > 0) out = data.copyOfRange(off, data.size)
        if (version == 4 && (f2 and 0x02) != 0) out = removeUnsync(out)
        return out
    }

    private fun decodeSylt(d: ByteArray): ParsedLyrics? {
        if (d.size < 7) return null
        val enc = d[0].toInt() and 0xFF
        val format = d[4].toInt() and 0xFF
        val contentType = d[5].toInt() and 0xFF
        if (format != 2) return null // solo milisegundos; "frames MPEG" no se puede convertir sin más datos
        if (contentType != 0 && contentType != 1) return null
        val bom = BomState()
        var pos = 6
        val desc = readTerminated(d, pos, enc, bom) ?: return null
        pos = desc.second
        val segs = ArrayList<Pair<Long, String>>()
        while (pos < d.size) {
            val seg = readTerminated(d, pos, enc, bom) ?: break
            if (seg.second + 4 > d.size) break
            segs.add(be32(d, seg.second) to seg.first)
            pos = seg.second + 4
        }
        return segmentsToLyrics(segs)
    }

    private fun decodeUslt(d: ByteArray): String? {
        if (d.size < 5) return null
        val enc = d[0].toInt() and 0xFF
        val bom = BomState()
        val desc = readTerminated(d, 4, enc, bom) ?: return null
        val textStart = desc.second
        if (textStart >= d.size) return null
        val text = decode(d, textStart, d.size, enc, bom).trimEnd('\u0000')
        return text.takeIf { it.isNotBlank() }
    }

    // ---- SYLT -> líneas/palabras ---------------------------------------------------------

    /**
     * SYLT no distingue si cada entrada es una línea, una palabra o una sílaba, así que se
     * deduce: si el texto trae saltos de línea, se agrupan por ellos; si no, y la mayoría de las
     * entradas tienen varias palabras, cada entrada es una línea; si son palabras sueltas, se
     * agrupan por pausas largas (>= 1.8 s). Una línea con 2+ entradas queda con palabras.
     */
    internal fun segmentsToLyrics(segs: List<Pair<Long, String>>): ParsedLyrics? {
        val items = segs
            .map { it.first to it.second.replace("\r\n", "\n").replace('\r', '\n') }
            .filter { it.second.isNotEmpty() }
        if (items.none { it.second.isNotBlank() }) return null

        val hasNewline = items.any { it.second.contains('\n') }
        val nonBlank = items.count { it.second.isNotBlank() }
        val multiWord = items.count { it.second.trim().contains(' ') }
        val lineLevel = multiWord * 2 > nonBlank

        val groups = ArrayList<MutableList<Pair<Long, String>>>()
        if (hasNewline) {
            var cur = ArrayList<Pair<Long, String>>()
            for ((t, text) in items) {
                text.split('\n').forEachIndexed { idx, part ->
                    if (idx > 0) {
                        if (cur.isNotEmpty()) groups.add(cur)
                        cur = ArrayList()
                    }
                    if (part.isNotEmpty()) cur.add(t to part)
                }
            }
            if (cur.isNotEmpty()) groups.add(cur)
        } else if (lineLevel) {
            items.filter { it.second.isNotBlank() }.forEach { groups.add(mutableListOf(it)) }
        } else {
            var cur = ArrayList<Pair<Long, String>>()
            var lastT = 0L
            for (item in items) {
                if (cur.isNotEmpty() && item.first - lastT >= 1800L) {
                    groups.add(cur)
                    cur = ArrayList()
                }
                cur.add(item)
                lastT = item.first
            }
            if (cur.isNotEmpty()) groups.add(cur)
        }

        val lines = ArrayList<LyricLine>()
        for (g in groups) {
            val words = ArrayList<LyricWord>()
            for ((t, text) in g) {
                if (text.isBlank()) {
                    if (words.isNotEmpty()) {
                        val prev = words.last()
                        words[words.lastIndex] = prev.copy(text = prev.text + text)
                    }
                    continue
                }
                if (words.isNotEmpty() && words.last().endMs == END_UNKNOWN) {
                    val prev = words.last()
                    words[words.lastIndex] = prev.copy(endMs = maxOf(t, prev.startMs))
                }
                words.add(LyricWord(t, END_UNKNOWN, text))
            }
            if (words.isEmpty()) continue
            if (words.size == 1) {
                lines.add(LyricLine(words[0].startMs, words[0].text.trim()))
            } else {
                // Si ninguna palabra trae espacio pegado, asumimos que eran palabras sueltas.
                val spaced = words.any { it.text.first().isWhitespace() || it.text.last().isWhitespace() }
                val fixed = words.mapIndexed { i, w ->
                    if (!spaced && i < words.lastIndex) w.copy(text = w.text + " ") else w
                }.toMutableList()
                fixed[fixed.lastIndex] = fixed.last().copy(text = fixed.last().text.trimEnd())
                val text = fixed.joinToString("") { it.text }.trim()
                lines.add(LyricLine(fixed.first().startMs, text, fixed))
            }
        }
        if (lines.isEmpty()) return null
        return ParsedLyrics(finalizeWordEnds(lines.sortedBy { it.timeMs }), isSynced = true)
    }

    // ---- utilidades de bytes ---------------------------------------------------------------

    private class BomState { var utf16LittleEndian: Boolean? = null }

    /** Lee un string terminado en nulo (1 byte, o 2 en UTF-16). Devuelve (texto, posición siguiente). */
    private fun readTerminated(d: ByteArray, pos: Int, enc: Int, bom: BomState): Pair<String, Int>? {
        if (pos > d.size) return null
        val utf16 = enc == 1 || enc == 2
        var end = pos
        val next: Int
        if (utf16) {
            while (end + 1 < d.size && !(d[end].toInt() == 0 && d[end + 1].toInt() == 0)) end += 2
            if (end + 1 >= d.size) { end = d.size; next = d.size } else next = end + 2
        } else {
            while (end < d.size && d[end].toInt() != 0) end++
            next = minOf(end + 1, d.size)
        }
        return decode(d, pos, end, enc, bom) to next
    }

    private fun decode(d: ByteArray, from: Int, to: Int, enc: Int, bom: BomState): String {
        if (to <= from) return ""
        return when (enc) {
            0 -> String(d, from, to - from, Charsets.ISO_8859_1)
            1 -> {
                var start = from
                var le = bom.utf16LittleEndian ?: true
                if (to - from >= 2) {
                    val b0 = d[from].toInt() and 0xFF
                    val b1 = d[from + 1].toInt() and 0xFF
                    if (b0 == 0xFF && b1 == 0xFE) { le = true; start += 2; bom.utf16LittleEndian = true }
                    else if (b0 == 0xFE && b1 == 0xFF) { le = false; start += 2; bom.utf16LittleEndian = false }
                }
                String(d, start, to - start, if (le) Charsets.UTF_16LE else Charsets.UTF_16BE)
            }
            2 -> String(d, from, to - from, Charsets.UTF_16BE)
            else -> String(d, from, to - from, Charsets.UTF_8)
        }.trimStart('\uFEFF')
    }

    private fun synchsafe(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0x7F) shl 21) or ((b[o + 1].toInt() and 0x7F) shl 14) or
            ((b[o + 2].toInt() and 0x7F) shl 7) or (b[o + 3].toInt() and 0x7F)

    private fun be32(b: ByteArray, o: Int): Long =
        ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or
            ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)

    /** Deshace la desincronización: 0xFF 0x00 -> 0xFF. */
    private fun removeUnsync(src: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(src.size)
        var i = 0
        while (i < src.size) {
            val b = src[i]
            out.write(b.toInt())
            if (b == 0xFF.toByte() && i + 1 < src.size && src[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    private fun readFully(input: InputStream, buf: ByteArray, len: Int): Boolean {
        var read = 0
        while (read < len) {
            val n = input.read(buf, read, len - read)
            if (n < 0) return false
            read += n
        }
        return true
    }

    private fun skipFully(input: InputStream, count: Long): Boolean {
        var left = count
        while (left > 0) {
            val n = input.skip(left)
            if (n > 0) {
                left -= n
            } else {
                if (input.read() < 0) return false
                left -= 1
            }
        }
        return true
    }
}
