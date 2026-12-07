package com.music.musicflame

import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.launch
import com.music.musicflame.R
import com.music.musicflame.api.bestUrl

internal fun MainState.fetchInitialYoutubeVideos() {
    coroutineScope.launch {
        youtubeRecommendedLoading = true
        try {
            val response = com.music.musicflame.api.RetrofitClient.instance.getPopularMusicVideos()
            youtubeRecommendedSongs = response.items.mapNotNull { item ->
                val realVideoId = item.id?.videoId ?: (item.id as? String) ?: return@mapNotNull null
                Song(
                    id = realVideoId.hashCode().toLong(),
                    title = item.snippet?.title ?: context.getString(R.string.yt_untitled),
                    artist = item.snippet?.channelTitle ?: context.getString(R.string.common_unknown),
                    albumArtUri = item.snippet?.thumbnails?.bestUrl() ?: "",
                    path = "",
                    dateAdded = 0L,
                    duration = 0L,
                    youtubeVideoId = realVideoId
                )
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            android.util.Log.e("YOUTUBE_API", "Error al cargar recomendados", e)
        } finally {
            youtubeRecommendedLoading = false
        }
    }
}
