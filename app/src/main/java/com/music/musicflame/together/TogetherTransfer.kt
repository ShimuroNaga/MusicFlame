package com.music.musicflame.together

import android.util.Log
import com.music.musicflame.data.Song
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import com.music.musicflame.R
import com.music.musicflame.together.TogetherManager.Companion.DOWNLOAD_DIR
import com.music.musicflame.together.TogetherManager.Companion.KEY_UPLOADED
import com.music.musicflame.together.TogetherManager.Companion.TAG
import com.music.musicflame.together.TogetherManager.Companion.songKey
import com.music.musicflame.together.TogetherManager.UploadPrompt
import com.music.musicflame.together.TogetherManager.HostState

/** Mantiene la notificación del sistema (con Permitir / Negar) igual que el diálogo de la app. */
internal fun TogetherManager.syncUploadNotification(p: UploadPrompt?) {
    if (p == notifiedPrompt) return
    notifiedPrompt = p
    try {
        if (p == null) TogetherNotifications.cancelUploadPrompt(appContext)
        else TogetherNotifications.showUploadPrompt(appContext, p)
    } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
        Log.w(TAG, "No se pudo mostrar la notificación de subida", t)
    }
}

/** El anfitrión pulsó "Subir". */
internal fun TogetherManager.confirmUploadImpl() {
    val p = uploadPrompt ?: return
    uploadPrompt = null
    if (p.tooBig) { declinedKeys += p.key; return }
    startUpload(p.key)
}

/** El anfitrión pulsó "Ahora no" (no se vuelve a preguntar por esa canción). */
internal fun TogetherManager.dismissUploadPromptImpl() {
    uploadPrompt?.let { declinedKeys += it.key }
    uploadPrompt = null
}

internal fun TogetherManager.startUpload(key: String) {
    val code = roomCode ?: return
    val song = playerManager.currentSong.value ?: return
    if (songKey(song.title, song.artist) != key || uploading) return
    val file = File(song.path)
    if (!file.isFile || file.length() > SupabaseSalas.MAX_BYTES) {
        toast(appContext.getString(R.string.tgm_cannot_share))
        return
    }
    val ext = file.extension.lowercase().filter { it.isLetterOrDigit() }.take(5).ifBlank { "mp3" }
    if (ext !in SupabaseSalas.EXTENSIONS) { // lista blanca: la misma que valida el servidor
        toast(appContext.getString(R.string.tgm_cannot_share))
        return
    }
    uploading = true
    transferText = "Subiendo «${song.title}»…"
    transferProgress = 0f
    notifyUploadProgress(song.title, 0f)
    scope.launch {
        try {
            var lastPct = -1
            var lastNotifAt = 0L
            // La ruta del objeto la elige el servidor (salas-upload-url) y se devuelve al terminar.
            val objectPath = SupabaseSalas.upload(appContext, code, file, ext) { sent, total ->
                val pct = if (total > 0) (sent * 100 / total).toInt() else -1
                if (pct != lastPct) { // solo cuando cambia el porcentaje, para no recomponer de más
                    lastPct = pct
                    val fraction = if (pct >= 0) pct / 100f else null
                    transferProgress = fraction
                    // La notificación se refresca como máximo cada medio segundo (Android descarta las muy seguidas).
                    val now = System.currentTimeMillis()
                    if (pct >= 100 || now - lastNotifAt >= 500L) {
                        lastNotifAt = now
                        notifyUploadProgress(song.title, fraction)
                    }
                }
            }
            uploadedPaths[key] = objectPath
            persistUploadedPaths()
            publishNow() // ahora el estado incluye filePath y los invitados la descargan
            toast(appContext.getString(R.string.tgm_song_shared, song.title))
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            com.music.musicflame.data.AppLog.e(TAG, com.music.musicflame.data.LogText.of("e_upload"), t)
            declinedKeys += key
            toast(appContext.getString(R.string.tgm_upload_failed, t.message ?: appContext.getString(R.string.tgm_unknown_error)))
        } finally {
            uploading = false
            transferText = null
            transferProgress = null
            try { TogetherNotifications.cancelUploadProgress(appContext) } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
        }
    }
}

internal fun TogetherManager.notifyUploadProgress(title: String, fraction: Float?) {
    try {
        TogetherNotifications.showUploadProgress(appContext, title, fraction)
    } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
        Log.w(TAG, "No se pudo mostrar la notificación de progreso", t)
    }
}

/** Invitado: descarga la canción que el anfitrión subió y la reproduce sincronizada. */
internal fun TogetherManager.startDownload(st: HostState) {
    val path = st.filePath ?: return
    if (downloadingKey == st.key) return
    downloadingKey = st.key
    transferText = "Descargando «${st.title}»…"
    transferProgress = null
    scope.launch {
        try {
            val dir = File(appContext.cacheDir, DOWNLOAD_DIR).apply { mkdirs() }
            val dest = File(dir, path.substringAfterLast('/'))
            if (!dest.isFile) {
                var lastPct = -2
                SupabaseSalas.download(appContext, path, dest) { received, total ->
                    val pct = if (total > 0) (received * 100 / total).toInt() else -1
                    if (pct != lastPct) {
                        lastPct = pct
                        transferProgress = if (pct >= 0) pct / 100f else null
                    }
                }
            }
            downloaded[st.key] = Song(
                id = -(abs(st.key.hashCode().toLong()) + 1000L), // id sintético negativo: no choca con la biblioteca
                title = st.title,
                artist = st.artist,
                album = appContext.getString(com.music.musicflame.R.string.tg_title),
                duration = st.duration,
                path = dest.absolutePath
            )
            lastRequestedKey = null
            // Se aplica el ESTADO MÁS RECIENTE (la posición ya avanzó mientras se descargaba).
            latestHostState?.takeIf { it.key == st.key }?.let { applyHostState(it) }
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            com.music.musicflame.data.AppLog.e(TAG, com.music.musicflame.data.LogText.of("e_download"), t)
            toast(appContext.getString(R.string.tgm_download_failed))
        } finally {
            downloadingKey = null
            transferText = null
            transferProgress = null
        }
    }
}

internal fun TogetherManager.downloadedSongFor(st: HostState): Song? {
    val song = downloaded[st.key] ?: return null
    return if (File(song.path).isFile) song else { downloaded.remove(st.key); null }
}

internal fun TogetherManager.clearDownloads() {
    // Si lo que suena es una canción descargada, se pausa antes de borrar el archivo.
    val current = playerManager.currentSong.value
    if (current != null && current.path.contains("/$DOWNLOAD_DIR/")) playerManager.pause()
    downloaded.clear()
    try { File(appContext.cacheDir, DOWNLOAD_DIR).deleteRecursively() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
}

internal suspend fun TogetherManager.deleteUploadedFiles() {
    val paths = uploadedPaths.values.toList()
    uploadedPaths.clear()
    persistUploadedPaths()
    if (paths.isNotEmpty()) {
        try { SupabaseSalas.delete(paths) } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t); Log.w(TAG, "No se pudieron borrar archivos", t) }
    }
}

internal fun TogetherManager.persistUploadedPaths() {
    prefs.edit().putStringSet(KEY_UPLOADED, uploadedPaths.values.toSet()).apply()
}

internal fun TogetherManager.cleanupOrphanUploads() {
    val orphans = prefs.getStringSet(KEY_UPLOADED, null)?.toList().orEmpty()
    if (orphans.isEmpty()) return
    prefs.edit().remove(KEY_UPLOADED).apply()
    scope.launch {
        try { SupabaseSalas.delete(orphans) } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
    }
}

// ================= Utilidades =================
