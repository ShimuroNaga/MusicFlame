package com.music.musicflame.api

import android.os.SystemClock

/**
 * Búsqueda de YouTube con caché en memoria: LRU de 40 consultas, TTL de 20 min, con la consulta normalizada
 * (sin mayúsculas ni espacios de más) para que "Bad  Bunny" y "bad bunny" cuenten como una sola. Cada
 * search.list gasta 100 unidades de la cuota diaria (10.000), así que repetir una búsqueda no debe costar nada.
 *
 * Si la corrutina se cancela (el usuario siguió escribiendo), Retrofit cancela la petición en vuelo.
 */
object YouTubeRepository {
    private const val MAX_ENTRIES = 40
    private const val TTL_MS = 20 * 60_000L

    private class Entry(val at: Long, val response: YouTubeResponse)

    private val cache = object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean = size > MAX_ENTRIES
    }

    fun normalize(query: String): String = query.trim().lowercase().replace(Regex("\\s+"), " ")

    suspend fun search(query: String): YouTubeResponse {
        val key = normalize(query)
        val now = SystemClock.elapsedRealtime()
        synchronized(cache) {
            cache[key]?.takeIf { now - it.at < TTL_MS }?.let { return it.response }
        }
        val response = RetrofitClient.instance.searchVideos(
            query = key,
            type = "video",
            // Sin filtros: "medium" (4–20 min) ocultaba casi todas las canciones cortas.
            videoCategoryId = null,
            videoDuration = null,
            relevanceLanguage = null,
            maxResults = 40
        )
        synchronized(cache) { cache[key] = Entry(now, response) }
        return response
    }

    // ---------- Detalles (duración, vistas, fecha de publicación) ----------

    private const val DETAILS_MAX = 300
    private const val DETAILS_TTL_MS = 6 * 60 * 60_000L

    private class DetailsEntry(val at: Long, val item: VideoDetailsItem)

    private val detailsCache = object : LinkedHashMap<String, DetailsEntry>(DETAILS_MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DetailsEntry>?): Boolean = size > DETAILS_MAX
    }

    /**
     * Detalles de los videos [ids] en UNA sola llamada a videos.list (1 unidad de cuota), con caché de 6 h.
     * search.list no trae duración ni vistas, así que las tarjetas de búsqueda los piden aquí. Si falla,
     * devuelve lo que haya en caché: las tarjetas se muestran igual, solo sin esos datos.
     */
    suspend fun details(ids: List<String>): Map<String, VideoDetailsItem> {
        val wanted = ids.filter { it.isNotBlank() }.distinct()
        if (wanted.isEmpty()) return emptyMap()
        val now = SystemClock.elapsedRealtime()
        val out = HashMap<String, VideoDetailsItem>()
        val missing = ArrayList<String>()
        synchronized(detailsCache) {
            for (id in wanted) {
                val hit = detailsCache[id]?.takeIf { now - it.at < DETAILS_TTL_MS }
                if (hit != null) out[id] = hit.item else missing.add(id)
            }
        }
        for (chunk in missing.chunked(50)) {
            try {
                val resp = RetrofitClient.instance.getVideosDetails(ids = chunk.joinToString(","))
                synchronized(detailsCache) {
                    resp.items.forEach { item ->
                        val id = item.id ?: return@forEach
                        detailsCache[id] = DetailsEntry(now, item)
                        out[id] = item
                    }
                }
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                if (e is kotlinx.coroutines.CancellationException) throw e
                android.util.Log.w("YOUTUBE_API", "No se pudieron cargar los detalles", e)
            }
        }
        return out
    }
}
