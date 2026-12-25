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

/** Página de playlists o de elementos de playlist. En playlists el id es el de la lista. */
data class ChannelPageResponse(val items: List<ChannelPageItem> = emptyList(), val nextPageToken: String? = null)
data class ChannelPageItem(val id: String, val snippet: ChannelPageSnippet? = null)
data class ChannelPageSnippet(val title: String? = null, val thumbnails: Thumbnails? = null, val resourceId: ResourceVideo? = null)
data class ResourceVideo(val videoId: String? = null)

data class ChannelSearchResponse(val items: List<ChannelSearchItem> = emptyList())
data class ChannelSearchItem(val id: ChannelSearchId? = null, val snippet: ChannelPageSnippet? = null)
data class ChannelSearchId(val channelId: String? = null)

data class ChannelInfoResponse(val items: List<ChannelInfo>? = null)
data class ChannelInfo(val snippet: ChannelPageSnippet? = null, val statistics: ChannelStats? = null, val brandingSettings: ChannelBranding? = null)
data class ChannelStats(val subscriberCount: String? = null, val videoCount: String? = null)
data class ChannelBranding(val image: ChannelBanner? = null)
data class ChannelBanner(val bannerExternalUrl: String? = null)
