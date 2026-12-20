package com.music.musicflame.data

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Escribe de verdad título, artista, álbum y carátula en los metadatos del
 * archivo de audio en disco (a diferencia de SongCustomizationRepository,
 * que solo guarda la personalización dentro de la app).
 *
 * Se activa/desactiva con el switch "Guardar etiquetas reales en el archivo"
 * de Ajustes > Canciones (ver SettingsRepository.isRealTagWritingEnabled).
 * NO necesita ningún permiso de almacenamiento especial: antes de escribir se pide al usuario
 * acceso de escritura a esos archivos con MediaStore.createWriteRequest (diálogo del sistema, ver
 * [writeRequest]); el archivo se edita en una copia temporal y se vuelve a escribir por su Uri.
 *
 * IMPORTANTE — no corrompe el audio: usamos JAudioTagger (fork de Kaned1as
 * para Android), que solo reescribe el bloque de metadatos propio de cada
 * contenedor y deja los datos de audio intactos, sin re-codificar nada.
 *
 * FORMATOS SOPORTADOS: mp3, flac, ogg, wav, m4a, wma, aiff, dsf y opus (todos
 * los que la librería sabe re-etiquetar). El único formato que la app puede
 * reproducir y que se queda FUERA es .aac "crudo" (elemental, sin contenedor
 * MP4): ese formato no tiene un lugar estándar donde guardar metadatos, así
 * que ningún tagger puede escribirle tags de forma confiable. Para esos
 * archivos la edición sigue funcionando como antes, solo dentro de la app.
 */
object RealTagWriter {

    private val SUPPORTED_EXTENSIONS = setOf(
        "mp3", "flac", "ogg", "oga", "wav", "m4a", "m4b", "wma", "aiff", "aif", "dsf", "opus"
    )

    fun isSupportedFile(path: String): Boolean =
        path.substringAfterLast('.', "").lowercase() in SUPPORTED_EXTENSIONS

    /** Uri de MediaStore de una canción de la biblioteca; null si no es de MediaStore (p. ej. abierta desde otra app). */
    fun mediaUriFor(songId: Long): Uri? =
        if (songId > 0) ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId) else null

    /**
     * Diálogo del sistema "¿Permitir que MusicFlame modifique estos N archivos de audio?". Hay que lanzarlo
     * con StartIntentSenderForResult; solo si el resultado es RESULT_OK se puede llamar a [applyTags].
     */
    fun writeRequest(context: Context, uris: List<Uri>): IntentSender =
        MediaStore.createWriteRequest(context.contentResolver, uris).intentSender

    /**
     * Aplica título/artista/álbum/carátula al archivo de audio de [uri] (ya con acceso de escritura concedido).
     * [path] solo se usa para el formato (extensión), el nombre del respaldo y el escaneo.
     * Cualquier parámetro en null se deja tal cual estaba en el archivo.
     * Devuelve true si se escribió con éxito; false si no se hizo nada (formato no soportado, sin acceso o error).
     * Si falla a mitad de la escritura final, se restaura el contenido original del archivo.
     * Llamar desde un hilo de fondo (copia el archivo completo).
     */
    fun applyTags(
        context: Context,
        uri: Uri,
        path: String,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        coverUri: Uri? = null
    ): Boolean {
        if (!isSupportedFile(path)) return false
        if (title == null && artist == null && album == null && coverUri == null) return false

        val ext = path.substringAfterLast('.', "").lowercase()
        val workDir = File(context.cacheDir, "tagwork").apply { mkdirs() }
        val stamp = System.nanoTime()
        val original = File(workDir, "orig_$stamp.$ext") // copia intacta (respaldo inmediato por si falla)
        val edited = File(workDir, "edit_$stamp.$ext")   // la que se etiqueta (JAudioTagger necesita la extensión)
        var startedWriting = false
        return try {
            val resolver = context.contentResolver
            resolver.openInputStream(uri)?.use { input -> original.outputStream().use { input.copyTo(it) } }
                ?: return false
            if (original.length() == 0L) return false
            backupOriginalIfNeeded(context, original, path.substringAfterLast('/'))
            original.copyTo(edited, overwrite = true)

            val audioFile = AudioFileIO.read(edited)
            val tag = audioFile.tagOrCreateAndSetDefault

            title?.let { tag.setField(FieldKey.TITLE, it) }
            artist?.let { tag.setField(FieldKey.ARTIST, it) }
            album?.let { tag.setField(FieldKey.ALBUM, it) }

            coverUri?.let { cover ->
                val jpegBytes = uriToJpegBytes(context, cover)
                if (jpegBytes != null) {
                    val artwork = ArtworkFactory.getNew()
                    artwork.binaryData = jpegBytes
                    artwork.mimeType = "image/jpeg"
                    try { tag.deleteArtworkField() } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); /* puede no haber ninguna */ }
                    tag.setField(artwork)
                }
            }

            audioFile.commit()
            if (edited.length() == 0L) return false

            startedWriting = true
            // "rwt": abre para escribir truncando; el acceso lo dio createWriteRequest.
            resolver.openOutputStream(uri, "rwt")?.use { out -> edited.inputStream().use { it.copyTo(out) } }
                ?: throw java.io.IOException("No se pudo abrir el archivo para escribir")

            MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
            true
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (startedWriting) restoreOriginal(context, uri, original)
            false
        } finally {
            original.delete()
            edited.delete()
        }
    }

    /** Devuelve al archivo su contenido de antes de editar si la escritura final se cortó a medias. */
    private fun restoreOriginal(context: Context, uri: Uri, original: File) {
        try {
            if (original.exists() && original.length() > 0L) {
                context.contentResolver.openOutputStream(uri, "rwt")?.use { out ->
                    original.inputStream().use { it.copyTo(out) }
                }
            }
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            // Último recurso: queda el respaldo de tag_backups (primera versión original de ese archivo).
        }
    }

    /**
     * Antes de tocar un archivo por primera vez, guarda una copia de respaldo
     * en almacenamiento privado de la app (Android/data/.../files/tag_backups),
     * por si algo sale mal. Nunca sobreescribe un respaldo ya existente.
     */
    private fun backupOriginalIfNeeded(context: Context, source: File, name: String) {
        try {
            val backupDir = File(context.getExternalFilesDir(null), "tag_backups")
            if (!backupDir.exists()) backupDir.mkdirs()
            val backupFile = File(backupDir, name)
            if (!backupFile.exists()) {
                source.copyTo(backupFile, overwrite = false)
            }
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            // El respaldo es un extra de seguridad; si falla no debe bloquear el guardado real.
        }
    }

    /** Decodifica una content:// Uri de imagen (o GIF, tomando su primer cuadro) a JPEG. */
    private fun uriToJpegBytes(context: Context, uri: Uri, maxDimension: Int = 1000, quality: Int = 90): ByteArray? {
        return try {
            val original = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return null
            val bitmap = scaleDown(original, maxDimension)
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.toByteArray()
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            null
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largestSide = maxOf(bitmap.width, bitmap.height)
        if (largestSide <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / largestSide
        val newWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val newHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
}
