package com.music.musicflame

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import com.music.musicflame.R
import com.music.musicflame.MainActivity.Companion.EXTERNAL_SONG_ID_BASE

// Enlaces de invitación: musicflame://sala/ABC123
internal fun MainActivity.handleTogetherIntent(intent: Intent?) {
    // Notificación del chat de la sala: abrir "En compañía" directo en el chat.
    if (intent?.getBooleanExtra(com.music.musicflame.together.TogetherNotifications.EXTRA_OPEN_CHAT, false) == true) {
        intent?.removeExtra(com.music.musicflame.together.TogetherNotifications.EXTRA_OPEN_CHAT)
        togetherManager.openChatRequested = true
    }
    val uri = intent?.data ?: return
    if (intent.action == Intent.ACTION_VIEW && uri.scheme == "musicflame" && uri.host == "sala") {
        // Solo códigos con formato válido; cualquier otra cosa se ignora sin error visible.
        // La confirmación ("¿Unirte a la sala XXXXXX?") la muestra TogetherScreen; aquí NO se une.
        com.music.musicflame.together.TogetherManager.parseDeepLinkCode(uri.lastPathSegment)?.let {
            togetherManager.pendingDeepLinkCode = it
        }
        // Se consume el enlace: si la Activity se recrea (rotar, etc.) o se reentrega el mismo intent,
        // no se vuelve a pedir la sala.
        intent.data = null
    }
}

// Atajos de app: Retomar / Mezclar todo / Favoritas (ver shortcut/AppShortcutHandler.kt
// y res/xml/shortcuts.xml).
internal fun MainActivity.handleShortcutIntent(intent: Intent?) {
    val action = intent?.action
    if (!com.music.musicflame.shortcut.AppShortcutActions.isShortcutAction(action)) return
    lifecycleScope.launch {
        com.music.musicflame.shortcut.AppShortcutHandler.handle(
            this@handleShortcutIntent, requireNotNull(action) { "action es null" }, playerManager
        )
    }
}

// Punto único que procesan tanto onCreate como onNewIntent: si el intent es
// un ACTION_VIEW sobre un archivo de audio (abierto desde un gestor de
// archivos u otra app), lo manda directo a sonar SIN pasar por la biblioteca
// completa: se arma una "playlist" de una sola canción.
internal fun MainActivity.handleIncomingMusicIntent(intent: Intent?) {
    if (intent == null || intent.action != Intent.ACTION_VIEW) return
    val uri = intent.data ?: return
    if (uri.scheme == "musicflame") return // enlace de sala, no un archivo de audio

    // Archivo .orbita (Órbita exportada por otro usuario): no es audio; se deja en el buzón y
    // MixScreen/OrbitaPage muestra el preview. La navegación a Mix la hace el LaunchedEffect de abajo.
    //
    // CORRECCIÓN: cuando otra app comparte el archivo via email, mensajería o un gestor de
    // archivos que usa URIs opacas (content://downloads/document/42), el intent.type puede
    // llegar como null, "application/octet-stream" o incluso "*/*". En esos casos el
    // lastPathSegment no termina en ".orbita" y looksLikeOrbita() devolvía false, por lo que
    // el archivo terminaba siendo tratado como audio y buildSongFromExternalUri fallaba sin
    // mostrar ningún error útil al usuario.
    // Solución: consultar también el MIME real del ContentResolver antes de decidir.
    // Si CUALQUIERA de los métodos (intent.type, MIME del ContentResolver, extensión del
    // path) indica .orbita, se trata como tal.
    val resolvedMime = if (uri.scheme == "content") {
        try { contentResolver.getType(uri) } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err); null }
    } else null
    if (com.music.musicflame.data.OrbitaInbox.looksLikeOrbita(uri, intent.type)
        || com.music.musicflame.data.OrbitaInbox.looksLikeOrbita(uri, resolvedMime)) {
        com.music.musicflame.data.OrbitaInbox.pendingUri = uri
        return
    }

    // Muchos gestores de archivos solo otorgan permiso de lectura para esta
    // sesión (vía FLAG_GRANT_READ_URI_PERMISSION); si además lo dejan
    // persistir, lo tomamos, pero no es un error si no se puede.
    try {
        contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    } catch (e: SecurityException) { com.music.musicflame.data.AppLog.caught(e);
        // Permiso de solo esta sesión; no hay nada más que hacer.
    }

    lifecycleScope.launch {
        val song = withContext(Dispatchers.IO) { buildSongFromExternalUri(uri) }
        if (song != null) {
            // whenReady evita la carrera con la conexión async al MediaController
            // (MusicPlayerManager recién se acaba de instanciar en onCreate).
            playerManager.whenReady {
                playerManager.playSong(song, listOf(song))
            }
        } else {
            Toast.makeText(
                this@handleIncomingMusicIntent,
                this@handleIncomingMusicIntent.getString(R.string.main_cannot_open_audio),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

// Arma un Song "ligero" leyendo los metadatos directo del archivo con
// MediaMetadataRetriever, sin depender de que esté indexado en MediaStore
// (puede ser un archivo fuera de las carpetas de música, o el gestor de
// archivos puede haberlo abierto desde un content:// propio). Usa un id
// sintético negativo para no chocar nunca con ids reales de la biblioteca.
internal fun MainActivity.buildSongFromExternalUri(uri: Uri): Song? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(this, uri)

        val fileName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')

        val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: fileName
            ?: this@buildSongFromExternalUri.getString(R.string.main_external_track)
        val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: "Desconocido"
        val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            ?.takeIf { it.isNotBlank() } ?: "Desconocido"
        val durationMs = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L

        val albumArtUri = retriever.embeddedPicture?.let { saveEmbeddedArtToCache(it) }

        Song(
            id = EXTERNAL_SONG_ID_BASE - kotlin.math.abs(uri.toString().hashCode().toLong()),
            title = title,
            artist = artist,
            album = album,
            duration = durationMs,
            path = uri.toString(),
            albumArtUri = albumArtUri
        )
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        // MediaMetadataRetriever no pudo abrirlo: pese al intent-filter, el
        // archivo puede no ser un audio válido (o estar corrupto/protegido).
        null
    } finally {
        try { retriever.release() } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);}
    }
}

// Cachea la carátula embebida del archivo (si tiene) como JPG temporal, para
// que el mini-reproductor y el reproductor a pantalla completa la muestren
// igual que con canciones de la biblioteca.
internal fun MainActivity.saveEmbeddedArtToCache(bytes: ByteArray): String? {
    return try {
        val file = java.io.File(cacheDir, "external_art_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { it.write(bytes) }
        Uri.fromFile(file).toString()
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        null
    }
}
