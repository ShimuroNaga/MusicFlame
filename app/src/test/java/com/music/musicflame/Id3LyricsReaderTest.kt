package com.music.musicflame

import com.music.musicflame.data.Id3LyricsReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Lectura de letras USLT y SYLT en etiquetas ID3v2.3, armadas a mano en memoria. */
class Id3LyricsReaderTest {

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun be32(n: Int) = bytes(n shr 24, n shr 16, n shr 8, n)
    private fun latin(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    private fun frame(id: String, data: ByteArray) = latin(id) + be32(data.size) + bytes(0, 0) + data

    private fun tag(vararg frames: ByteArray): ByteArray {
        val body = ByteArrayOutputStream().apply { frames.forEach { write(it) } }.toByteArray()
        val n = body.size
        val size = bytes((n shr 21) and 0x7F, (n shr 14) and 0x7F, (n shr 7) and 0x7F, n and 0x7F)
        return latin("ID3") + bytes(3, 0, 0) + size + body
    }

    private fun read(data: ByteArray) = Id3LyricsReader.read(data.inputStream())

    @Test
    fun readsUnsyncedText() {
        val uslt = bytes(0) + latin("spa") + bytes(0) + latin("hola mundo")
        val r = read(tag(frame("USLT", uslt)))!!
        assertEquals("hola mundo", r.unsyncedText)
        assertNull(r.synced)
    }

    @Test
    fun readsSyncedLinesAndSkipsOtherFrames() {
        val sylt = bytes(0) + latin("spa") + bytes(2, 1, 0) +
            latin("primera linea") + bytes(0) + be32(1_000) +
            latin("segunda linea") + bytes(0) + be32(4_000)
        val r = read(tag(frame("TIT2", bytes(0) + latin("Titulo")), frame("SYLT", sylt)))!!
        assertEquals(listOf(1_000L, 4_000L), r.synced!!.lines.map { it.timeMs })
        assertEquals("primera linea", r.synced!!.lines[0].text)
    }

    @Test
    fun filesWithoutId3ReturnNull() {
        assertNull(read(latin("no es un mp3 con etiquetas")))
        assertNull(read(ByteArray(0)))
    }

    @Test
    fun truncatedFrameReturnsNull() {
        val full = tag(frame("USLT", bytes(0) + latin("spa") + bytes(0) + latin("texto")))
        assertNull(read(full.copyOf(full.size - 3)))
    }
}
