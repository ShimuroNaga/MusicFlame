package com.music.musicflame.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Ajustes de la pestaña YouTube (Ajustes > YouTube): calidad por defecto, destino, filtros y metadatos.
 * Cada propiedad es un State de Compose con escritura inmediata en SharedPreferences.
 */
class YoutubeSettings private constructor(private val prefs: SharedPreferences) {

    var quality by mutableStateOf(prefs.getInt(K_QUALITY, 192).let { if (it in QUALITIES) it else 192 })
        private set
    var folderName by mutableStateOf(prefs.getString(K_FOLDER, DEFAULT_FOLDER) ?: DEFAULT_FOLDER)
        private set
    var treeUri by mutableStateOf(prefs.getString(K_TREE, null))
        private set
    var excludeWords by mutableStateOf(prefs.getString(K_EXCLUDE, "") ?: "")
        private set
    var maxMinutes by mutableStateOf(prefs.getInt(K_MAX_MIN, 15))
        private set
    var coverHd by mutableStateOf(prefs.getBoolean(K_COVER_HD, true))
        private set
    var coverSquare by mutableStateOf(prefs.getBoolean(K_COVER_SQUARE, true))
        private set
    var tagTitle by mutableStateOf(prefs.getBoolean(K_TAG_TITLE, true))
        private set
    var tagArtist by mutableStateOf(prefs.getBoolean(K_TAG_ARTIST, true))
        private set
    var tagAlbum by mutableStateOf(prefs.getBoolean(K_TAG_ALBUM, true))
        private set
    var defaultAlbum by mutableStateOf(prefs.getString(K_ALBUM, "") ?: "")
        private set
    /** Modo de la pestaña YouTube: [MODE_VIDEO] (YouTube de siempre) o [MODE_MUSIC] (YouTube Music). */
    var mode by mutableStateOf(prefs.getString(K_MODE, MODE_VIDEO).let { if (it == MODE_MUSIC) MODE_MUSIC else MODE_VIDEO })
        private set

    fun updateQuality(v: Int) { quality = v; prefs.edit().putInt(K_QUALITY, v).apply() }
    fun updateFolderName(v: String) {
        folderName = v
        prefs.edit().putString(K_FOLDER, v).apply()
    }
    fun updateTreeUri(v: String?) {
        treeUri = v
        val editor = prefs.edit()
        if (v == null) editor.remove(K_TREE) else editor.putString(K_TREE, v)
        editor.apply()
    }
    fun updateExcludeWords(v: String) { excludeWords = v; prefs.edit().putString(K_EXCLUDE, v).apply() }
    fun updateMaxMinutes(v: Int) { maxMinutes = v.coerceIn(0, 600); prefs.edit().putInt(K_MAX_MIN, maxMinutes).apply() }
    fun updateCoverHd(v: Boolean) { coverHd = v; prefs.edit().putBoolean(K_COVER_HD, v).apply() }
    fun updateCoverSquare(v: Boolean) { coverSquare = v; prefs.edit().putBoolean(K_COVER_SQUARE, v).apply() }
    fun updateTagTitle(v: Boolean) { tagTitle = v; prefs.edit().putBoolean(K_TAG_TITLE, v).apply() }
    fun updateTagArtist(v: Boolean) { tagArtist = v; prefs.edit().putBoolean(K_TAG_ARTIST, v).apply() }
    fun updateTagAlbum(v: Boolean) { tagAlbum = v; prefs.edit().putBoolean(K_TAG_ALBUM, v).apply() }
    fun updateDefaultAlbum(v: String) { defaultAlbum = v; prefs.edit().putString(K_ALBUM, v).apply() }
    fun updateMode(v: String) {
        mode = if (v == MODE_MUSIC) MODE_MUSIC else MODE_VIDEO
        prefs.edit().putString(K_MODE, mode).apply()
    }

    /** Primera palabra excluida que aparece en [title] (sin distinguir mayúsculas), o null si no hay. */
    fun excludedWordIn(title: String): String? {
        val t = title.lowercase()
        return excludeWords.split(',', ';', '\n')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .firstOrNull { t.contains(it) }
    }

    companion object {
        val QUALITIES = listOf(128, 192, 320)
        const val DEFAULT_FOLDER = "MusicFlame"
        private const val K_QUALITY = "quality"
        private const val K_FOLDER = "folder"
        private const val K_TREE = "tree"
        private const val K_EXCLUDE = "exclude"
        private const val K_MAX_MIN = "max_min"
        private const val K_COVER_HD = "cover_hd"
        private const val K_COVER_SQUARE = "cover_square"
        private const val K_TAG_TITLE = "tag_title"
        private const val K_TAG_ARTIST = "tag_artist"
        private const val K_TAG_ALBUM = "tag_album"
        private const val K_ALBUM = "album"
        private const val K_MODE = "mode"
        const val MODE_VIDEO = "video"
        const val MODE_MUSIC = "music"

        @Volatile private var instance: YoutubeSettings? = null

        fun get(context: Context): YoutubeSettings =
            instance ?: synchronized(this) {
                instance ?: YoutubeSettings(
                    context.applicationContext.getSharedPreferences("youtube_settings", Context.MODE_PRIVATE)
                ).also { instance = it }
            }
    }
}
