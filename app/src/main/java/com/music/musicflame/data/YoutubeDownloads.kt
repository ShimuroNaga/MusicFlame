package com.music.musicflame.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Registro de los videos de YouTube ya descargados (videoId -> Uri del MP3 guardado).
 * Sirve para marcar las tarjetas como "Descargada" y reproducir el archivo local desde la tarjeta.
 * Se guarda en SharedPreferences (un JSON chico) y se expone como StateFlow para Compose.
 */
object YoutubeDownloads {
    private const val PREFS = "youtube_downloads"
    private const val KEY = "map"

    private val _map = MutableStateFlow<Map<String, String>>(emptyMap())
    val map: StateFlow<Map<String, String>> = _map.asStateFlow()
    @Volatile private var loaded = false

    fun init(ctx: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            if (raw != null) {
                try {
                    val o = JSONObject(raw)
                    _map.value = o.keys().asSequence().associateWith { o.getString(it) }
                } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); }
            }
            loaded = true
        }
    }

    fun record(ctx: Context, videoId: String, uri: String) {
        init(ctx)
        _map.value = _map.value + (videoId to uri)
        persist(ctx)
    }

    fun forget(ctx: Context, videoId: String) {
        init(ctx)
        _map.value = _map.value - videoId
        persist(ctx)
    }

    /** true si el archivo guardado todavía se puede abrir (el usuario pudo borrarlo o moverlo). */
    fun isAvailable(ctx: Context, uri: String): Boolean = try {
        ctx.contentResolver.openFileDescriptor(android.net.Uri.parse(uri), "r")?.use { true } ?: false
    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); false }

    private fun persist(ctx: Context) {
        val o = JSONObject()
        _map.value.forEach { (k, v) -> o.put(k, v) }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, o.toString()).apply()
    }
}
