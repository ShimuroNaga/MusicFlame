package com.music.musicflame.api

/**
 * Respuesta de videos.list con part=snippet,contentDetails,statistics. A diferencia de search.list, aquí
 * `id` es un String plano (no un objeto), por eso no se reutiliza [VideoItem].
 */
data class VideoDetailsResponse(val items: List<VideoDetailsItem> = emptyList())

data class VideoDetailsItem(
    val id: String? = null,
    val snippet: DetailsSnippet? = null,
    val contentDetails: ContentDetails? = null,
    val statistics: VideoStatistics? = null
)

data class DetailsSnippet(
    val title: String? = null,
    val channelTitle: String? = null,
    val channelId: String? = null,
    val publishedAt: String? = null,
    val thumbnails: Thumbnails? = null
)

/** Duracón en ISO 8601 (p. ej. "PT3M45S"). En directos viene "P0D". */
data class ContentDetails(val duration: String? = null)

/** La API devuelve los contadores como String; falta si el creador ocultó las vistas. */
data class VideoStatistics(val viewCount: String? = null)

/** Duración ISO 8601 -> segundos, o null si no hay duración útil (directos, estrenos). */
fun String?.isoDurationSeconds(): Long? {
    val m = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?").matchEntire(this ?: return null) ?: return null
    fun g(i: Int) = m.groupValues[i].toLongOrNull() ?: 0L
    val total = g(1) * 86_400 + g(2) * 3_600 + g(3) * 60 + g(4)
    return total.takeIf { it > 0 }
}

/** publishedAt (RFC 3339) -> milisegundos epoch, o null si no se puede leer. */
fun String?.isoToMillis(): Long? {
    val s = this ?: return null
    return try { java.time.Instant.parse(s).toEpochMilli() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); null }
}
