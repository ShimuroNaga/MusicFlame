package com.music.musicflame

import com.music.musicflame.data.JarvisCall
import com.music.musicflame.data.JarvisPhoneSpec as Spec
import com.music.musicflame.data.JarvisTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Validación de lo que Jarvis puede hacer en el teléfono. */
class JarvisPhoneSpecTest {

    @Test
    fun ussdCodesAndLettersAreRejected() {
        assertNull(Spec.cleanNumber("*#06#"))
        assertNull(Spec.cleanNumber("**21*555#"))
        assertNull(Spec.cleanNumber("555-ABC"))
        assertNull(Spec.cleanNumber("12"))
        assertEquals("+525512345678", Spec.cleanNumber("+52 55 1234-5678"))
    }

    @Test
    fun argumentsOutOfRangeAreDroppedOrClamped() {
        val alarm = Spec.parseArgs(JarvisTool.SET_ALARM, mapOf("hour" to "25", "minute" to "30", "otra" to "x")::get)
        assertEquals(mapOf("minute" to "30"), alarm)
        val screen = Spec.parseArgs(JarvisTool.SCREEN_TIMEOUT, mapOf("seconds" to "5")::get)
        assertEquals("15", screen["seconds"])
    }

    @Test
    fun controlCharactersBecomeSpaces() {
        val sms = Spec.parseArgs(JarvisTool.SEND_SMS, mapOf("text" to "hola\nmundo")::get)
        assertEquals("hola mundo", sms["text"])
    }

    @Test
    fun callsAndMessagesAlwaysNeedConfirmation() {
        assertTrue(Spec.needsConfirmation(JarvisCall(JarvisTool.CALL)))
        assertTrue(Spec.needsConfirmation(JarvisCall(JarvisTool.SEND_SMS)))
        assertFalse(Spec.needsConfirmation(JarvisCall(JarvisTool.FLASHLIGHT)))
        assertFalse(Spec.isComplete(JarvisCall(JarvisTool.CALL)))
    }
}
