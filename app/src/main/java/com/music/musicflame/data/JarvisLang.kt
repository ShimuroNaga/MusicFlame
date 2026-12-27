package com.music.musicflame.data

import android.content.Context
import java.util.Locale

/**
 * Idioma de Jarvis y del asistente de voz. Códigos internos: "es" (idioma base), "en" y "pt"
 * (portugués de Brasil). Cualquier otro idioma del sistema cae a "es", igual que antes.
 *
 * Convención en el código de la IA: los TEXTOS QUE VE O ESCUCHA el usuario tienen tres versiones
 * (es / en / pt). Los PROMPTS para el modelo solo existen en español e inglés: en portugués se usa el
 * prompt en inglés y se le pide al modelo responder en portugués de Brasil ([outputLanguageName]).
 */
object JarvisLang {
    fun normalize(code: String?): String = when (code?.lowercase()?.substringBefore('-')?.substringBefore('_')) {
        "en" -> "en"
        "pt" -> "pt"
        else -> "es"
    }

    fun fromContext(context: Context): String = normalize(context.resources.configuration.locales[0].language)

    /**
     * Idioma del chat de IA (mensajes y comandos "/"): además de es/en/pt admite zh, hi y ar. El resto de Jarvis
     * (voz, órdenes sin IA) sigue usando [fromContext].
     */
    fun chatLang(context: Context): String =
        when (val code = context.resources.configuration.locales[0].language) {
            "zh", "hi", "ar" -> code
            else -> normalize(code)
        }

    /** Idioma para el reconocimiento de voz de Android (RecognizerIntent.EXTRA_LANGUAGE). */
    fun speechTag(lang: String): String = when (lang) {
        "en" -> "en-US"
        "pt" -> "pt-BR"
        "zh" -> "zh-CN"
        "hi" -> "hi-IN"
        "ar" -> "ar-SA"
        else -> "es-MX"
    }

    /** Idioma de un texto por su escritura (chino, hindi o árabe); null si no es ninguno de esos. */
    fun scriptOf(text: String): String? = text.firstNotNullOfOrNull { c ->
        when (c) {
            in '\u4E00'..'\u9FFF' -> "zh"
            in '\u0900'..'\u097F' -> "hi"
            in '\u0600'..'\u06FF' -> "ar"
            else -> null
        }
    }

    /** Elige el texto fijo de Jarvis según el idioma (español si no es ninguno de los otros). */
    fun pick(lang: String, es: String, en: String, pt: String, zh: String, hi: String, ar: String): String =
        when (lang) { "en" -> en; "pt" -> pt; "zh" -> zh; "hi" -> hi; "ar" -> ar; else -> es }

    /** Locale del TextToSpeech. */
    fun ttsLocale(lang: String): Locale = if (lang == "pt") Locale("pt", "BR") else Locale(lang)

    /** Nombre del idioma de respuesta, para decírselo al modelo ("Reply in ..."). */
    fun outputLanguageName(lang: String): String = when (lang) {
        "en" -> "English"
        "pt" -> "Brazilian Portuguese"
        "zh" -> "Simplified Chinese"
        "hi" -> "Hindi"
        "ar" -> "Arabic"
        else -> "Spanish"
    }
}
