package com.music.musicflame.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.io.InputStream

/**
 * Busca letra que ya vive en el dispositivo, junto a la canción, para no depender de internet:
 *  1) Archivo hermano con el mismo nombre: `cancion.ttml` o `cancion.lrc` (LRC enhanced / TTML).
 *     Leerlo requiere acceso a archivos fuera de la biblioteca de audio (el permiso
 *     "Administrar todos los archivos" que la app ya pide para guardar etiquetas); si no está
 *     concedido se salta en silencio, y queda el botón "Importar archivo" del diálogo de letra.
 *  2) Etiquetas del propio archivo: SYLT/USLT en mp3 (lectura propia, sin permisos extra porque
 *     se abre por la URI de MediaStore) y el campo LYRICS de flac/ogg/opus/m4a (vía jaudiotagger).
 * Si hay varias, gana la de mayor calidad (palabra por palabra > por línea > texto plano); en
 * empate, el archivo hermano.
 *
 * Es trabajo de disco: llamar desde Dispatchers.IO.
 */
object LocalLyricsSource {

    class Found(val raw: String, val parsed: ParsedLyrics, val origin: String)

    private const val MAX_TEXT_BYTES = 2L * 1024 * 1024
    private val SIDECAR_EXTENSIONS = listOf("ttml", "lrc")

    fun find(context: Context, song: Song): Found? {
        if (song.youtubeVideoId != null) return null
        val candidates = ArrayList<Found>(2)
        try { sidecar(song)?.let { candidates.add(it) } } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        try { embedded(context, song)?.let { candidates.add(it) } } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        return candidates
            .filter { it.parsed.quality() > 0 }
            .maxByOrNull { it.parsed.quality() }
    }

    private fun sidecar(song: Song): Found? {
        val audio = File(song.path)
        val dir = audio.parentFile ?: return null
        val base = audio.nameWithoutExtension
        for (ext in SIDECAR_EXTENSIONS) {
            val f = File(dir, "$base.$ext")
            if (!f.isFile || !f.canRead()) continue
            val len = f.length()
            if (len <= 0 || len > MAX_TEXT_BYTES) continue
            val text = decodeText(f.readBytes())
            val parsed = LyricsParser.parse(text)
            if (parsed.quality() > 0) return Found(text, parsed, "sidecar.$ext")
        }
        return null
    }

    private fun embedded(context: Context, song: Song): Found? {
        val ext = song.path.substringAfterLast('.', "").lowercase()
        return if (ext == "mp3" || ext.isEmpty()) embeddedId3(context, song) else embeddedTag(song)
    }

    private fun embeddedId3(context: Context, song: Song): Found? {
        val stream = openAudio(context, song) ?: return null
        val lyrics = stream.use { Id3LyricsReader.read(it) } ?: return null
        val synced = lyrics.synced
        val textParsed = lyrics.unsyncedText?.let { LyricsParser.parse(it) }
        return when {
            synced != null && (textParsed == null || synced.quality() >= textParsed.quality()) ->
                Found(synced.toEnhancedLrc(), synced, "id3.SYLT")
            textParsed != null && textParsed.quality() > 0 ->
                Found(lyrics.unsyncedText!!, textParsed, "id3.USLT")
            else -> null
        }
    }

    /** flac / ogg / opus / m4a / wav...: campo de letra genérico de jaudiotagger (necesita ruta de archivo legible). */
    private fun embeddedTag(song: Song): Found? {
        val file = File(song.path)
        if (!file.isFile || !file.canRead()) return null
        val text = try {
            org.jaudiotagger.audio.AudioFileIO.read(file).tag?.getFirst(org.jaudiotagger.tag.FieldKey.LYRICS)
        } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);
            null
        }
        if (text.isNullOrBlank()) return null
        val parsed = LyricsParser.parse(text)
        return if (parsed.quality() > 0) Found(text, parsed, "tag.LYRICS") else null
    }

    private fun openAudio(context: Context, song: Song): InputStream? {
        try {
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
            context.contentResolver.openInputStream(uri)?.let { return it.buffered(64 * 1024) }
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        val f = File(song.path)
        return if (f.isFile && f.canRead()) f.inputStream().buffered(64 * 1024) else null
    }

    /** Lee un archivo de letra elegido por el usuario (selector de archivos). null si no se pudo leer. */
    fun readTextFromUri(context: Context, uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                total += n
                if (total > MAX_TEXT_BYTES) return null
                buf.write(chunk, 0, n)
            }
            decodeText(buf.toByteArray()).takeIf { it.isNotBlank() }
        }
    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
        null
    }

    /** UTF-8 (con o sin BOM); si hay caracteres inválidos, cae a Windows-1252, que es lo habitual en .lrc viejos. */
    private fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val utf8 = String(bytes, Charsets.UTF_8).trimStart('\uFEFF')
        return if (utf8.contains('\uFFFD')) String(bytes, charset("windows-1252")) else utf8
    }
}
