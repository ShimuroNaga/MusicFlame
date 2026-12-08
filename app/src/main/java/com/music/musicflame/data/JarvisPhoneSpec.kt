package com.music.musicflame.data

/**
 * Parte PURA (sin Android) de las herramientas de teléfono de Jarvis: qué herramientas son, qué parámetros
 * acepta cada una y cómo se limpian. El modelo (o una frase de la lista blanca) solo propone valores; aquí se
 * validan y se descarta lo que no encaje. Nunca se interpreta texto libre como instrucción ejecutable.
 */
object JarvisPhoneSpec {
    val A11Y_TOOLS: Set<JarvisTool> = setOf(
        JarvisTool.BACK, JarvisTool.HOME, JarvisTool.RECENTS, JarvisTool.NOTIFICATIONS,
        JarvisTool.QUICK_SETTINGS, JarvisTool.SCROLL, JarvisTool.TAP, JarvisTool.SCREENSHOT
    )

    val PHONE_TOOLS: Set<JarvisTool> = setOf(
        JarvisTool.OPEN_APP, JarvisTool.FLASHLIGHT, JarvisTool.SET_ALARM, JarvisTool.SET_TIMER,
        JarvisTool.CALL, JarvisTool.SEND_SMS, JarvisTool.OPEN_SETTINGS,
        JarvisTool.BRIGHTNESS, JarvisTool.SCREEN_TIMEOUT, JarvisTool.DND
    ) + A11Y_TOOLS

    val SETTINGS_PAGES: List<String> = listOf("wifi", "bluetooth", "display", "sound", "battery", "apps", "accessibility", "notifications")

    /** Claves extra (además de name / value / direction) que acepta cada herramienta. */
    private val KEYS: Map<JarvisTool, List<String>> = mapOf(
        JarvisTool.FLASHLIGHT to listOf("state"),
        JarvisTool.SET_ALARM to listOf("hour", "minute", "label"),
        JarvisTool.SET_TIMER to listOf("seconds", "label"),
        JarvisTool.CALL to listOf("contact", "number"),
        JarvisTool.SEND_SMS to listOf("contact", "number", "text"),
        JarvisTool.OPEN_SETTINGS to listOf("page"),
        JarvisTool.SCREEN_TIMEOUT to listOf("seconds"),
        JarvisTool.DND to listOf("state"),
        JarvisTool.TAP to listOf("x", "y", "text")
    )

    /** Cualquier carácter de control (incluido el salto de línea) pasa a espacio. Sin regex: la sintaxis de Java no vale en Android (ICU). */
    private fun noControl(raw: String): String = raw.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim()

    /** Lee de [get] solo las claves permitidas para [tool] y las limpia. Lo inválido se omite. */
    fun parseArgs(tool: JarvisTool, get: (String) -> String?): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (key in KEYS[tool].orEmpty()) {
            val raw = get(key)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            clean(tool, key, raw)?.let { out[key] = it }
        }
        return out
    }

    private fun intIn(raw: String, lo: Int, hi: Int, clamp: Boolean): String? {
        val v = raw.toDoubleOrNull()?.toInt() ?: return null
        if (!clamp && v !in lo..hi) return null
        return v.coerceIn(lo, hi).toString()
    }

    private fun clean(tool: JarvisTool, key: String, raw: String): String? = when (key) {
        "state" -> raw.lowercase().takeIf { it == "on" || it == "off" || (it == "toggle" && tool == JarvisTool.FLASHLIGHT) }
        "page" -> raw.lowercase().takeIf { it in SETTINGS_PAGES }
        "hour" -> intIn(raw, 0, 23, clamp = false)
        "minute" -> intIn(raw, 0, 59, clamp = false)
        "seconds" -> if (tool == JarvisTool.SCREEN_TIMEOUT) intIn(raw, 15, 1800, clamp = true) else intIn(raw, 1, 86_400, clamp = true)
        "x", "y" -> intIn(raw, 0, 20_000, clamp = false)
        "label" -> noControl(raw).take(60).ifEmpty { null }
        "contact" -> noControl(raw).take(60).ifEmpty { null }
        "text" -> noControl(raw).take(320).ifEmpty { null }
        "number" -> cleanNumber(raw)
        else -> null
    }

    /**
     * Solo dígitos y un "+" inicial. Se rechaza todo lo que tenga letras, '*' o '#': así una "llamada" nunca puede
     * ser un código USSD (desvío de llamadas, IMEI, etc.).
     */
    fun cleanNumber(raw: String): String? {
        val s = raw.trim()
        if (s.any { it == '*' || it == '#' || it.isLetter() }) return null
        val plus = s.startsWith("+")
        val digits = s.filter { it.isDigit() }
        if (digits.length !in 3..20) return null
        return if (plus) "+$digits" else digits
    }

    /** ¿La llamada trae todo lo necesario para poder ejecutarse? (La UI de frases lo usa para dejar guardar.) */
    fun isComplete(c: JarvisCall): Boolean {
        val a = c.args
        return when (c.tool) {
            JarvisTool.OPEN_APP -> !c.name.isNullOrBlank()
            JarvisTool.FLASHLIGHT, JarvisTool.DND -> a["state"] != null
            JarvisTool.SET_ALARM -> a["hour"] != null
            JarvisTool.SET_TIMER -> a["seconds"] != null
            JarvisTool.CALL -> a["contact"] != null || a["number"] != null
            JarvisTool.SEND_SMS -> (a["contact"] != null || a["number"] != null) && a["text"] != null
            JarvisTool.OPEN_SETTINGS -> a["page"] != null
            JarvisTool.BRIGHTNESS -> c.value != null || c.direction == "up" || c.direction == "down"
            JarvisTool.SCREEN_TIMEOUT -> a["seconds"] != null
            JarvisTool.SCROLL -> c.direction == "up" || c.direction == "down"
            JarvisTool.TAP -> a["text"] != null || (a["x"] != null && a["y"] != null)
            else -> true
        }
    }

    /** Acciones delicadas: SIEMPRE piden confirmación hablada antes de ejecutarse. */
    fun needsConfirmation(c: JarvisCall): Boolean = when (c.tool) {
        JarvisTool.CALL, JarvisTool.SEND_SMS -> true
        JarvisTool.TAP -> c.args["text"] == null && c.args["x"] != null && c.args["y"] != null   // por coordenadas
        else -> false
    }
}