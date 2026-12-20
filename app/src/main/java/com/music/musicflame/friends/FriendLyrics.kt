package com.music.musicflame.friends

import android.content.Context
import com.music.musicflame.data.LyricsParser
import com.music.musicflame.data.LyricsRepository
import com.music.musicflame.data.bestLyricsText
import java.io.File
import java.security.MessageDigest

/**
 * Letra de lo que escucha tu amigo, para el widget.
 *
 * La letra se busca online con el mismo buscador de la app (lrclib y respaldo) a partir del título y artista que
 * mandó tu amigo, y se guarda en la caché (cacheDir/friend_lyrics). Si la letra está sincronizada, el widget
 * muestra la línea que va sonando según la posición que mandó tu amigo; si no, las primeras líneas.
 *
 * Ojo: el widget solo se redibuja cuando llega un aviso, al tocar ↻ o en su actualización periódica, así que la
 * línea es una estimación del momento en que se dibujó, no un karaoke en vivo.
 */
object FriendLyrics {
    private const val MAX_RAW_CHARS = 20_000
    private const val MAX_FILES = 40
    private const val RETRY_MISSING_MS = 24 * 3_600_000L
    /** Pasado este tiempo desde el último aviso ya no se puede estimar por dónde va la canción. */
    private const val MAX_ESTIMATE_MS = 10 * 60_000L

    private fun dir(c: Context) = File(c.applicationContext.cacheDir, "friend_lyrics").apply { mkdirs() }

    private fun fileFor(c: Context, title: String, artist: String): File {
        val key = "${title.trim().lowercase()}|${artist.trim().lowercase()}"
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir(c), "$hash.txt")
    }

    /** Posición estimada de la canción de [f] en este momento. */
    private fun estimatedPositionMs(f: Friend): Long {
        val elapsed = System.currentTimeMillis() - f.ts
        val moved = if (f.playing && elapsed in 0..MAX_ESTIMATE_MS) elapsed else 0L
        return (f.posMs + moved).coerceAtLeast(0L)
    }

    /** Hasta [max] líneas de la letra a partir de la que va sonando. Solo lee caché: se puede llamar desde el widget. */
    fun lines(c: Context, f: Friend, max: Int): List<String> {
        if (max <= 0 || f.title.isBlank()) return emptyList()
        val file = fileFor(c, f.title, f.artist)
        val raw = if (file.exists()) com.music.musicflame.data.runLogged { file.readText() }.getOrDefault("") else ""
        if (raw.isBlank()) return emptyList()
        val parsed = LyricsParser.parse(raw)
        if (parsed.lines.isEmpty()) return emptyList()
        val start = if (parsed.isSynced) parsed.activeIndex(estimatedPositionMs(f)).coerceAtLeast(0) else 0
        return parsed.lines.drop(start)
            .map { it.text.trim() }
            .filter { it.isNotBlank() }
            .take(max)
    }

    /**
     * Busca y guarda la letra si todavía no está. Usa red: llamar solo en segundo plano.
     * Si no hay letra se deja una marca vacía para no volver a buscar durante un día. true si guardó letra nueva.
     */
    suspend fun fetch(c: Context, title: String, artist: String): Boolean {
        if (title.isBlank()) return false
        val file = fileFor(c, title, artist)
        if (file.exists()) {
            val missing = file.length() == 0L
            if (!missing || System.currentTimeMillis() - file.lastModified() < RETRY_MISSING_MS) return false
        }
        val text = com.music.musicflame.data.runLogged { LyricsRepository(c.applicationContext).searchOnline(title, artist, null) }
            .getOrNull()?.bestLyricsText().orEmpty()
        val cut = if (text.length > MAX_RAW_CHARS) text.take(MAX_RAW_CHARS).substringBeforeLast('\n') else text
        com.music.musicflame.data.runLogged { file.writeText(cut) }
        prune(c)
        return cut.isNotBlank()
    }

    private fun prune(c: Context) {
        val files = dir(c).listFiles() ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
    }

    fun clearAll(c: Context) {
        dir(c).listFiles()?.forEach { it.delete() }
    }
}
