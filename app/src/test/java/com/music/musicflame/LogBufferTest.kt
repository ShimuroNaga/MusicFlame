package com.music.musicflame

import com.music.musicflame.data.LogBuffer
import com.music.musicflame.data.LogEntry
import com.music.musicflame.data.LogKind
import com.music.musicflame.data.LogRedactor
import com.music.musicflame.data.LogReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ajustes > Logs: agrupación de errores repetidos, orden, tope, redacción de claves y tamaño del reporte. */
class LogBufferTest {

    @Test
    fun repeatedKeyIsOneLineWithCounter() {
        val b = LogBuffer(50)
        b.add("k1", LogKind.CAUGHT, "A.f:1", "IOException: timeout", "stack", 1_000L)
        b.add("k1", LogKind.CAUGHT, "A.f:1", "IOException: timeout", "", 2_000L)
        assertTrue(b.bump("k1", 3_000L))
        val list = b.snapshot()
        assertEquals(1, list.size)
        assertEquals(3, list[0].count)
        assertEquals(1_000L, list[0].firstTs)
        assertEquals(3_000L, list[0].lastTs)
        assertEquals("stack", list[0].stack)
    }

    @Test
    fun bumpOfUnknownKeyReturnsFalse() {
        assertFalse(LogBuffer(5).bump("nada", 1L))
    }

    @Test
    fun newestFirstEvenWhenAnOlderEventArrivesLate() {
        val b = LogBuffer(50)
        b.add("a", LogKind.ERROR, "t", "m", "", 5_000L)
        b.add("b", LogKind.SYSTEM, "t", "m", "", 1_000L)
        assertEquals(listOf("a", "b"), b.snapshot().map { it.key })
    }

    @Test
    fun keepsOnlyTheNewestMaxEntries() {
        val b = LogBuffer(3)
        for (i in 1..5) b.add("k$i", LogKind.CAUGHT, "t", "m$i", "", i * 1000L)
        assertEquals(listOf("k5", "k4", "k3"), b.snapshot().map { it.key })
    }

    @Test
    fun mergeOlderDoesNotDuplicateKeys() {
        val b = LogBuffer(10)
        b.add("x", LogKind.ERROR, "t", "nuevo", "", 9_000L)
        b.mergeOlder(
            listOf(
                LogEntry("x", LogKind.ERROR, "t", "viejo", "", 1L, 1L, 4),
                LogEntry("y", LogKind.CRASH, "t", "otro", "", 2_000L, 2_000L, 1)
            )
        )
        val list = b.snapshot()
        assertEquals(listOf("x", "y"), list.map { it.key })
        assertEquals("nuevo", list[0].message)
    }

    @Test
    fun redactorHidesKeysTokensAndEmails() {
        val raw = "GET https://x.test/v3/search?part=snippet&key=AIzaSyA1234567890abcdefghijklmnopqrstu&q=hola " +
            "Authorization: Bearer abc.def-123 user a.b@gmail.com token=xyz123"
        val out = LogRedactor.redact(raw)
        assertFalse(out.contains("AIzaSyA1234567890"))
        assertFalse(out.contains("abc.def-123"))
        assertFalse(out.contains("a.b@gmail.com"))
        assertFalse(out.contains("xyz123"))
        assertTrue(out.contains("q=hola"))
    }

    @Test
    fun reportRespectsMaxCharsAndNotesOmittedEntries() {
        val entries = (1..30).map {
            LogEntry("k$it", LogKind.CAUGHT, "t$it", "mensaje $it", "x".repeat(500), it * 1000L, it * 1000L, 1)
        }
        val text = LogReport.format("CABECERA", entries, 3_000)
        assertTrue(text.startsWith("CABECERA"))
        assertTrue(text.contains("registros más antiguos omitidos"))
        assertTrue(text.length < 4_500)
    }

    @Test
    fun reportAlwaysIncludesTheFirstEntryEvenIfItIsLong() {
        val e = LogEntry("k", LogKind.CRASH, "t", "boom", "y".repeat(10_000), 1L, 1L, 2)
        val text = LogReport.format("H", listOf(e), 100)
        assertTrue(text.contains("CRASH x2"))
        assertTrue(text.contains("boom"))
    }
}
