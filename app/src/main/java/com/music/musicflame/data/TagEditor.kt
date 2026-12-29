package com.music.musicflame.data

import android.os.ParcelFileDescriptor
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import java.io.File
import java.io.IOException

/** Lectura y escritura de etiquetas con TagLib (MPL 1.1). TagLib cierra cada descriptor que recibe. */
object TagEditor {

    private fun <T> withFile(file: File, mode: Int, block: (ParcelFileDescriptor) -> T): T =
        ParcelFileDescriptor.open(file, mode).use(block)

    private fun ParcelFileDescriptor.newFd(): Int = dup().detachFd()

    fun readLyrics(file: File): String? = withFile(file, ParcelFileDescriptor.MODE_READ_ONLY) { pfd ->
        TagLib.getMetadataPropertyValues(pfd.newFd(), "LYRICS")?.firstOrNull()
    }

    /**
     * [changes]: clave (TITLE, ARTIST, ALBUM) y valor nuevo; null borra la etiqueta.
     * [cover]: JPEG que reemplaza las carátulas. [removeCover] las borra.
     * Lanza IOException si no se pudo leer o guardar.
     */
    fun write(file: File, changes: Map<String, String?>, cover: ByteArray? = null, removeCover: Boolean = false) {
        withFile(file, ParcelFileDescriptor.MODE_READ_WRITE) { pfd ->
            if (changes.isNotEmpty()) {
                val properties = TagLib.getMetadata(pfd.newFd(), false)?.propertyMap
                    ?: throw IOException("No se pudieron leer las etiquetas")
                changes.forEach { (key, value) ->
                    if (value == null) properties.remove(key) else properties[key] = arrayOf(value)
                }
                if (!TagLib.savePropertyMap(pfd.newFd(), properties)) throw IOException("No se pudieron guardar las etiquetas")
            }
            if (cover != null || removeCover) {
                val pictures = if (cover == null) emptyArray<Picture>()
                else arrayOf(Picture(cover, "Front Cover", "Front Cover", "image/jpeg"))
                if (!TagLib.savePictures(pfd.newFd(), pictures)) throw IOException("No se pudo guardar la carátula")
            }
        }
    }
}
