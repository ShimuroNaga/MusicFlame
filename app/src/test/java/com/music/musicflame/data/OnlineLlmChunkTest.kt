package com.music.musicflame.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Interpretación de los trozos SSE de Groq (formato actual y el anterior con x_groq). */
class OnlineLlmChunkTest {

    @Test fun contenidoNormal() {
        val c = OnlineLlm.parseChunk("""{"choices":[{"delta":{"content":"Hola"}}]}""")!!
        assertEquals("Hola", c.content)
        assertEquals(0, c.totalTokens)
        assertNull(c.error)
    }

    @Test fun ignoraRazonamientoYContentNull() {
        val c = OnlineLlm.parseChunk("""{"choices":[{"delta":{"reasoning":"pienso...","content":null}}]}""")!!
        assertNull(c.content)
    }

    @Test fun usageEnCampoActual() {
        val c = OnlineLlm.parseChunk("""{"choices":[],"usage":{"total_tokens":321}}""")!!
        assertEquals(321, c.totalTokens)
    }

    @Test fun usageEnXGroqFormatoAnterior() {
        val c = OnlineLlm.parseChunk("""{"choices":[{"delta":{}}],"x_groq":{"usage":{"total_tokens":77}}}""")!!
        assertEquals(77, c.totalTokens)
    }

    @Test fun errorDelServidor() {
        val c = OnlineLlm.parseChunk("""{"error":{"message":"cuota agotada"}}""")!!
        assertEquals("cuota agotada", c.error)
    }

    @Test fun payloadQueNoEsJson() {
        assertNull(OnlineLlm.parseChunk("esto no es json"))
    }
}
