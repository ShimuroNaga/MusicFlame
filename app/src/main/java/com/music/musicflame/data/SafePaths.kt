package com.music.musicflame.data

import android.content.Context
import android.os.Environment
import android.util.LruCache
import java.io.File

/**
 * Validación de rutas de archivo que llegan dentro de una Uri o de datos que no controla la app
 * (p. ej. el parámetro "path" de las Uris internas de carátula). Solo se aceptan rutas absolutas que, ya
 * resueltas (sin "..", sin enlaces simbólicos), caigan en almacenamiento compartido o en el caché de la app;
 * así nada puede apuntar a bases de datos, preferencias ni otros archivos privados.
 */
object SafePaths {

    // RENDIMIENTO: File.canonicalPath es I/O de disco síncrono (resuelve cada tramo de la ruta).
    // Esta validación se llama desde EmbeddedAlbumArtFetcher.Factory.create(), que Coil ejecuta en el
    // hilo principal por cada carátula que no está en su caché de memoria (al hacer scroll o abrir el
    // reproductor), y antes hacía 3 canonicalPath por llamada. Ahora:
    //  1) las raíces permitidas se resuelven UNA sola vez por proceso (no cambian mientras corre la app);
    //  2) el veredicto de cada ruta se guarda en un LRU acotado (android.util.LruCache es thread-safe).
    private const val MAX_CACHED_VERDICTS = 4096
    private val verdicts = LruCache<String, Boolean>(MAX_CACHED_VERDICTS)

    @Volatile private var cachedRoots: List<String>? = null

    fun isSafeLocalAudioPath(context: Context, path: String?): Boolean {
        if (path.isNullOrEmpty() || path.length > 4096 || path.indexOf('\u0000') >= 0) return false
        if (!path.startsWith("/")) return false // content://, http://, file://... no son rutas locales
        verdicts.get(path)?.let { return it }
        val canonical = canonicalOrNull(File(path))
        val safe = canonical != null &&
            allowedRoots(context).any { canonical == it || canonical.startsWith("$it/") }
        verdicts.put(path, safe)
        return safe
    }

    private fun allowedRoots(context: Context): List<String> {
        cachedRoots?.let { return it }
        return synchronized(this) {
            cachedRoots ?: buildRoots(context).also { cachedRoots = it }
        }
    }

    private fun buildRoots(context: Context): List<String> {
        val roots = ArrayList<String>(4)
        roots.add("/storage") // volúmenes: /storage/emulated/0, tarjetas SD
        canonicalOrNull(Environment.getExternalStorageDirectory())?.let { roots.add(it) }
        canonicalOrNull(context.cacheDir)?.let { roots.add(it) } // descargas de "En compañía"
        return roots
    }

    private fun canonicalOrNull(f: File): String? = try { f.canonicalPath } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); null }
}
