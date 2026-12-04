package com.music.musicflame.data

import android.content.Context
import android.os.Environment
import java.io.File

/**
 * Validación de rutas de archivo que llegan dentro de una Uri o de datos que no controla la app
 * (p. ej. el parámetro "path" de las Uris internas de carátula). Solo se aceptan rutas absolutas que, ya
 * resueltas (sin "..", sin enlaces simbólicos), caigan en almacenamiento compartido o en el caché de la app;
 * así nada puede apuntar a bases de datos, preferencias ni otros archivos privados.
 */
object SafePaths {

    fun isSafeLocalAudioPath(context: Context, path: String?): Boolean {
        if (path.isNullOrEmpty() || path.length > 4096 || path.indexOf('\u0000') >= 0) return false
        if (!path.startsWith("/")) return false // content://, http://, file://... no son rutas locales
        val canonical = canonicalOrNull(File(path)) ?: return false
        return allowedRoots(context).any { canonical == it || canonical.startsWith("$it/") }
    }

    private fun allowedRoots(context: Context): List<String> {
        val roots = ArrayList<String>(4)
        roots.add("/storage") // volúmenes: /storage/emulated/0, tarjetas SD
        canonicalOrNull(Environment.getExternalStorageDirectory())?.let { roots.add(it) }
        canonicalOrNull(context.cacheDir)?.let { roots.add(it) } // descargas de "En compañía"
        return roots
    }

    private fun canonicalOrNull(f: File): String? = try { f.canonicalPath } catch (_: Exception) { null }
}
