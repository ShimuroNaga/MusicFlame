package com.music.musicflame.data

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * Mi "apariencia de perfil": nota de la burbuja y hasta 3 colores del anillo.
 * Viaja como un solo texto JSON corto ({"c":[..],"n":".."}) a En compañía y a Amigos.
 */
data class ProfileLook(
    val colors: List<Int> = emptyList(),
    val note: String = ""
) {
    fun encode(): String = JSONObject()
        .put("c", JSONArray(colors.take(MAX_COLORS)))
        .put("n", clip(note.trim(), MAX_NOTE))
        .toString()

    companion object {
        const val MAX_COLORS = 3
        const val MAX_NOTE = 60
        private const val MAX_RAW = 600
        private const val PREFS = "profile_look"
        private const val KEY = "look"

        /** Recorta sin partir un carácter doble por la mitad. */
        fun clip(text: String, max: Int): String {
            if (text.length <= max) return text
            val end = if (Character.isHighSurrogate(text[max - 1])) max - 1 else max
            return text.substring(0, end)
        }

        /** Lee el texto propio o de otra persona; cualquier cosa rara se ignora. */
        fun decode(raw: String?): ProfileLook {
            if (raw.isNullOrBlank() || raw.length > MAX_RAW) return ProfileLook()
            return runLogged {
                val o = JSONObject(raw)
                val c = o.optJSONArray("c") ?: JSONArray()
                ProfileLook(
                    colors = (0 until minOf(c.length(), MAX_COLORS)).map { c.getInt(it) or (0xFF shl 24) },
                    note = clip(o.optString("n"), MAX_NOTE)
                )
            }.getOrDefault(ProfileLook())
        }

        private var holder: MutableState<ProfileLook>? = null

        private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        fun load(c: Context): ProfileLook = decode(prefs(c).getString(KEY, null))

        /** Estado observable: Ajustes se redibuja al guardar. */
        fun observe(c: Context): State<ProfileLook> =
            holder ?: mutableStateOf(load(c)).also { holder = it }

        fun save(c: Context, look: ProfileLook) {
            prefs(c).edit().putString(KEY, look.encode()).apply()
            holder?.value = decode(look.encode())
        }
    }
}
