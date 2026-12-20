package com.music.musicflame.voice

import android.content.Context
import com.music.musicflame.data.SettingsStore
import com.music.musicflame.voice.wake.WakeSensitivity

/** Ajustes del asistente de voz (card "Asistente de voz" en Ajustes > IA). */
class VoiceSettings(context: Context) {
    private val prefs = SettingsStore.get(context.applicationContext)

    /** Apagado por defecto: mientras esté apagado, ni el botón power ni el tile hacen nada. */
    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)
    fun setEnabled(v: Boolean) = prefs.edit().putBoolean(KEY_ENABLED, v).apply()

    /** true = el asistente contesta en voz alta (voz del sistema). */
    fun speaksReplies(): Boolean = prefs.getBoolean(KEY_SPEAK, true)
    fun setSpeaksReplies(v: Boolean) = prefs.edit().putBoolean(KEY_SPEAK, v).apply()

    /** Nombre con el que Jarvis y el chat te llaman. Vacío = tu nombre de MusicFlame (primer uso) o, en la voz, el de tu cuenta de Google. */
    fun getCustomName(): String = prefs.getString(KEY_NAME, "")?.trim().orEmpty()
    fun setCustomName(v: String) = prefs.edit().putString(KEY_NAME, v.trim().take(24)).apply()

    /** Actitud del asistente (cambia el estilo del texto y la voz del sistema). */
    fun getMode(): VoiceMode = VoiceMode.fromId(prefs.getString(KEY_MODE, null))
    fun setMode(m: VoiceMode) = prefs.edit().putString(KEY_MODE, m.id).apply()

    /** Prompt personalizado del usuario (hasta [MAX_PROMPT] caracteres): lo leen Jarvis y el chat; solo afecta a personalidad y estilo. */
    fun getCustomPrompt(): String = prefs.getString(KEY_PROMPT, "")?.trim().orEmpty().take(MAX_PROMPT)
    fun setCustomPrompt(v: String) = prefs.edit().putString(KEY_PROMPT, v.take(MAX_PROMPT)).apply()

    /** Voz del sistema elegida (nombre interno de TextToSpeech.Voice). Vacío = la voz por defecto del sistema. */
    fun getTtsVoice(): String = prefs.getString(KEY_TTS_VOICE, "")?.trim().orEmpty()
    fun setTtsVoice(v: String) = prefs.edit().putString(KEY_TTS_VOICE, v).apply()

    /** Multiplicadores de velocidad y tono que se suman a los de la actitud (1.0 = sin cambio). */
    fun getTtsRate(): Float = prefs.getFloat(KEY_TTS_RATE, 1f).coerceIn(MIN_TTS_MULT, MAX_TTS_MULT)
    fun setTtsRate(v: Float) = prefs.edit().putFloat(KEY_TTS_RATE, v.coerceIn(MIN_TTS_MULT, MAX_TTS_MULT)).apply()
    fun getTtsPitch(): Float = prefs.getFloat(KEY_TTS_PITCH, 1f).coerceIn(MIN_TTS_MULT, MAX_TTS_MULT)
    fun setTtsPitch(v: Float) = prefs.edit().putFloat(KEY_TTS_PITCH, v.coerceIn(MIN_TTS_MULT, MAX_TTS_MULT)).apply()

    /** Escucha siempre ("oye <nombre>"): apagada por defecto. */
    fun isWakeEnabled(): Boolean = prefs.getBoolean(KEY_WAKE_ENABLED, false)
    fun setWakeEnabled(v: Boolean) = prefs.edit().putBoolean(KEY_WAKE_ENABLED, v).apply()

    /** true mientras el servicio de escucha está corriendo (para avisar si el sistema lo detuvo). */
    fun isWakeRunning(): Boolean = prefs.getBoolean(KEY_WAKE_RUNNING, false)
    fun setWakeRunning(v: Boolean) = prefs.edit().putBoolean(KEY_WAKE_RUNNING, v).apply()

    fun getWakeSensitivity(): WakeSensitivity = WakeSensitivity.fromId(prefs.getString(KEY_WAKE_SENS, null))
    fun setWakeSensitivity(v: WakeSensitivity) = prefs.edit().putString(KEY_WAKE_SENS, v.id).apply()

    /** Interruptor propio del control de pantalla de Jarvis (Servicio de Accesibilidad). Apagado por defecto. */
    fun isA11yEnabled(): Boolean = prefs.getBoolean(KEY_A11Y, false)
    fun setA11yEnabled(v: Boolean) = prefs.edit().putBoolean(KEY_A11Y, v).apply()

    /** Panel de frases (Ajustes > IA). Se valida al leer: lo corrupto o fuera de la lista blanca de herramientas se descarta. */
    fun getPhraseRules(): PhraseRules = PhraseRules(
        PhraseMatcher.parseWhitelist(prefs.getString(KEY_PHRASES_WHITE, null)),
        PhraseMatcher.parseBlacklist(prefs.getString(KEY_PHRASES_BLACK, null))
    )
    fun setWhitelist(v: List<PhraseEntry>) = prefs.edit().putString(KEY_PHRASES_WHITE, PhraseMatcher.whitelistToJson(v.take(PhraseMatcher.MAX_WHITE))).apply()
    fun setBlacklist(v: List<String>) = prefs.edit().putString(KEY_PHRASES_BLACK, PhraseMatcher.blacklistToJson(v.take(PhraseMatcher.MAX_BLACK))).apply()

    /** Nombre que el usuario puso en el asistente de primer uso (vacío = ninguno). */
    fun defaultName(): String = prefs.getString("user_display_name", "")?.trim().orEmpty()

    /** Nombre final para saludar (llamar desde un hilo de fondo si puede tocar la cuenta de Google). El chat usa el mismo nombre (sin consultar Google). */
    fun resolveUserName(ctx: Context): String {
        getCustomName().takeIf { it.isNotEmpty() }?.let { return it }
        // Nombre del asistente de primer uso (si lo puso)
        defaultName().takeIf { it.isNotEmpty() }?.let { return it }
        return try {
            com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(ctx)
                ?.displayName?.trim()?.substringBefore(' ').orEmpty()
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); "" }
    }

    companion object {
        const val KEY_A11Y = "voice_a11y_enabled"
        const val KEY_PHRASES_WHITE = "voice_phrases_white"
        const val KEY_PHRASES_BLACK = "voice_phrases_black"
        const val KEY_WAKE_ENABLED = "voice_wake_enabled"
        const val KEY_WAKE_RUNNING = "voice_wake_running"
        const val KEY_WAKE_SENS = "voice_wake_sens"
        const val KEY_NAME = "voice_user_name"
        const val KEY_ENABLED = "voice_assistant_enabled"
        const val KEY_SPEAK = "voice_assistant_speak"
        const val KEY_MODE = "voice_mode"
        const val KEY_PROMPT = "voice_custom_prompt"
        const val MAX_PROMPT = 500
        const val KEY_TTS_VOICE = "voice_tts_voice"
        const val KEY_TTS_RATE = "voice_tts_rate"
        const val KEY_TTS_PITCH = "voice_tts_pitch"
        const val MIN_TTS_MULT = 0.6f
        const val MAX_TTS_MULT = 1.4f
    }
}
