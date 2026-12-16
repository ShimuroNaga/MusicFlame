package com.music.musicflame.api

data class YouTubeResponse(val items: List<VideoItem>)
data class VideoItem(val id: VideoId, val snippet: VideoSnippet)
data class VideoId(val videoId: String)
data class VideoSnippet(val title: String, val channelTitle: String, val thumbnails: Thumbnails, val channelId: String? = null)
data class Thumbnails(
    val maxres: ThumbnailUrl? = null,  // 1280x720 (solo lo devuelven algunos endpoints, p. ej. videos.list)
    val high: ThumbnailUrl? = null,    // 480x360 (fallback)
    val medium: ThumbnailUrl? = null   // 320x180 (segundo fallback)
)
data class ThumbnailUrl(val url: String?)

/** La mejor miniatura disponible: maxres > high > medium. */
fun Thumbnails.bestUrl(): String? = maxres?.url ?: high?.url ?: medium?.url
