package com.music.musicflame.ui.palette

import org.json.JSONObject

/** Modo del sistema de colores de la app (Ajustes > Apariencia > Colores de la app). */
enum class PaletteMode {
    /** Colores dinámicos del fondo de pantalla (Android 12+). Es el comportamiento histórico de la app. */
    MATERIAL_YOU,

    /** Paleta propia: color base + ranuras (slots) opcionales que sobrescriben partes concretas. */
    CUSTOM;

    companion object {
        fun fromName(name: String?): PaletteMode = values().firstOrNull { it.name == name } ?: MATERIAL_YOU
    }
}

/**
 * Partes de la app a las que se les puede poner un color propio. Una ranura sin valor ("null")
 * significa "automático": se calcula a partir del color base.
 *
 * Las ranuras NAV_BAR y WIDGET_* ya forman parte del modelo y del resolvedor, pero se conectan a la
 * barra inferior y a los widgets en los parches siguientes.
 */
enum class PaletteSlot(val key: String) {
    PRIMARY("primary"),
    SECONDARY("secondary"),
    TERTIARY("tertiary"),
    BACKGROUND("background"),
    SURFACE("surface"),
    NAV_BAR("nav_bar"),
    WIDGET_BG("widget_bg"),
    WIDGET_TEXT("widget_text"),
    WIDGET_BUTTON("widget_button"),
    LYRICS_TEXT("lyrics_text");

    companion object {
        fun fromKey(key: String): PaletteSlot? = values().firstOrNull { it.key == key }
    }
}

/**
 * Colores ARGB elegidos por el usuario, por separado para tema claro y tema oscuro (un fondo blanco
 * en el tema oscuro rompería el cambio automático claro/oscuro del sistema).
 */
data class PaletteSlots(
    val light: Map<PaletteSlot, Int> = emptyMap(),
    val dark: Map<PaletteSlot, Int> = emptyMap()
) {
    fun forMode(isDark: Boolean): Map<PaletteSlot, Int> = if (isDark) dark else light

    /** Devuelve una copia con la ranura cambiada ([color] = null la deja en automático). */
    fun with(isDark: Boolean, slot: PaletteSlot, color: Int?): PaletteSlots {
        fun upd(m: Map<PaletteSlot, Int>): Map<PaletteSlot, Int> =
            if (color == null) m - slot else m + (slot to color)
        return if (isDark) copy(dark = upd(dark)) else copy(light = upd(light))
    }

    fun isEmpty(): Boolean = light.isEmpty() && dark.isEmpty()

    /** JSON compacto: {"light":{"primary":"FFD71921"},"dark":{...}} (colores en hex AARRGGBB). */
    fun toJson(): String {
        fun enc(m: Map<PaletteSlot, Int>) = JSONObject().also { o ->
            m.forEach { (slot, c) -> o.put(slot.key, String.format("%08X", c)) }
        }
        return JSONObject().put("light", enc(light)).put("dark", enc(dark)).toString()
    }

    companion object {
        fun fromJson(json: String?): PaletteSlots {
            if (json.isNullOrBlank()) return PaletteSlots()
            return try {
                val root = JSONObject(json)
                fun dec(o: JSONObject?): Map<PaletteSlot, Int> {
                    if (o == null) return emptyMap()
                    val out = LinkedHashMap<PaletteSlot, Int>()
                    o.keys().forEach { k ->
                        val slot = PaletteSlot.fromKey(k) ?: return@forEach
                        val v = o.optString(k).toLongOrNull(16) ?: return@forEach
                        out[slot] = v.toInt()
                    }
                    return out
                }
                PaletteSlots(dec(root.optJSONObject("light")), dec(root.optJSONObject("dark")))
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                PaletteSlots()
            }
        }
    }
}

/** Configuración completa guardada en ajustes. Es inmutable e igualable para poder usarla como clave de remember. */
data class PaletteConfig(
    val mode: PaletteMode = PaletteMode.MATERIAL_YOU,
    /** Id del preset aplicado (solo informativo, para marcarlo en la UI); "" = ninguno / editado a mano. */
    val presetId: String = "",
    /** Color base (ARGB opaco) del que se generan los tonos automáticos. */
    val seed: Int = DEFAULT_SEED,
    val slots: PaletteSlots = PaletteSlots()
) {
    /** Editada a mano y distinta del punto de partida: es la que se guarda como estilo "Custom". */
    fun isHandMade(): Boolean = presetId == "" && (seed != DEFAULT_SEED || !slots.isEmpty())

    companion object {
        /** Morado base de Material 3. */
        const val DEFAULT_SEED: Int = 0xFF6750A4.toInt()
    }
}

/**
 * Lectura estricta de colores escritos a mano: "#RRGGBB", "#AARRGGBB", "RRGGBB" o "r,g,b" / "r,g,b,a".
 * Devuelve null si no es válido (a diferencia de parseCustomTextColor, que cae a negro).
 */
fun parseColorOrNull(input: String): Int? {
    val t = input.trim()
    if (t.isEmpty()) return null
    return try {
        if (t.contains(",")) {
            val p = t.split(",").map { it.trim().toInt() }
            if (p.any { it !in 0..255 }) return null
            when (p.size) {
                3 -> ColorMath.argb(255, p[0], p[1], p[2])
                4 -> ColorMath.argb(p[3], p[0], p[1], p[2])
                else -> null
            }
        } else {
            val h = t.removePrefix("#")
            when (h.length) {
                6 -> (0xFF000000L or h.toLong(16)).toInt()
                8 -> h.toLong(16).toInt()
                else -> null
            }
        }
    } catch (e: NumberFormatException) {
        null
    }
}

/** "#RRGGBB" si es opaco, "#AARRGGBB" si no. */
fun formatColorHex(argb: Int): String =
    if (ColorMath.alpha(argb) == 255) String.format("#%06X", argb and 0xFFFFFF) else String.format("#%08X", argb)
