package com.music.musicflame.api

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Caché de la primera página del feed "Para ti" de YouTube, para que la pestaña abra al instante con
 * las últimas recomendaciones en vez de vacía mientras se pide la versión nueva.
 *
 * Solo se guarda la primera página (no el token de continuación, que caduca). Se borra al cerrar sesión.
 */
object YoutubeFeedCache {

    data class Cached(val videos: List<YoutubeAccountFeed.FeedVideo>, val avatar: String?, val savedAt: Long)

    private const val PREFS = "youtube_feed_cache"
    private const val K_FEED = "feed"
    private const val K_AVATAR = "avatar"
    private const val K_TIME = "saved_at"

    fun load(context: Context): Cached? {
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val raw = prefs.getString(K_FEED, null) ?: return null
            val arr = JSONArray(raw)
            val videos = ArrayList<YoutubeAccountFeed.FeedVideo>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                videos.add(
                    YoutubeAccountFeed.FeedVideo(
                        videoId = id,
                        title = o.optString("title"),
                        channel = o.optString("channel"),
                        channelId = o.optString("channelId").ifBlank { null },
                        thumb = o.optString("thumb"),
                        durationText = o.optString("duration"),
                        viewsText = o.optString("views"),
                        publishedText = o.optString("published")
                    )
                )
            }
            if (videos.isEmpty()) null
            else Cached(videos, prefs.getString(K_AVATAR, null), prefs.getLong(K_TIME, 0L))
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
            null
        }
    }

    fun save(context: Context, videos: List<YoutubeAccountFeed.FeedVideo>, avatar: String?) {
        if (videos.isEmpty()) return
        try {
            val arr = JSONArray()
            videos.forEach { v ->
                arr.put(
                    JSONObject()
                        .put("id", v.videoId)
                        .put("title", v.title)
                        .put("channel", v.channel)
                        .put("channelId", v.channelId ?: "")
                        .put("thumb", v.thumb)
                        .put("duration", v.durationText)
                        .put("views", v.viewsText)
                        .put("published", v.publishedText)
                )
            }
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(K_FEED, arr.toString())
                .putString(K_AVATAR, avatar)
                .putLong(K_TIME, System.currentTimeMillis())
                .apply()
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); }
    }

    fun clear(context: Context) {
        try {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); }
    }
}
