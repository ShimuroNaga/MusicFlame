package com.music.musicflame.api

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Recomendaciones de la cuenta real de YouTube del usuario (el feed de inicio "Para ti").
 *
 * La API oficial (Data API v3) ya no ofrece el feed de inicio, así que se pide al mismo endpoint que usa
 * la web de YouTube (youtubei/v1/browse, browseId FEwhat_to_watch) con las cookies de la sesión que el
 * usuario inició en el WebView de [com.music.musicflame.ui.components.YoutubeLoginWebView].
 * No hay API key ni OAuth: la sesión vive en las cookies del WebView (CookieManager) y se firma cada
 * petición con SAPISIDHASH, igual que hace el navegador.
 *
 * Es una API no documentada: si YouTube cambia la forma de la respuesta, solo hay que tocar [parse].
 */
object YoutubeAccountFeed {

    data class FeedVideo(
        val videoId: String,
        val title: String,
        val channel: String,
        val channelId: String?,
        val thumb: String,
        /** Textos ya localizados por YouTube ("3:45", "1,2 M de vistas", "hace 3 días"); vacíos si no vinieron. */
        val durationText: String = "",
        val viewsText: String = "",
        val publishedText: String = ""
    )

    data class Page(val videos: List<FeedVideo>, val continuation: String?, val avatar: String? = null)

    class NotLoggedInException : Exception("No hay sesión de YouTube")

    private const val ORIGIN = "https://www.youtube.com"
    private const val ENDPOINT = "$ORIGIN/youtubei/v1/browse?prettyPrint=false"

    /** Si el feed deja de cargar, lo primero a probar es subir esta versión del cliente web. */
    private const val CLIENT_VERSION = "2.20250912.01.00"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Safari/537.36"

    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    // ---------- Sesión ----------

    private fun cookieMap(): Map<String, String> {
        val raw = try { CookieManager.getInstance().getCookie(ORIGIN) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); null }
            ?: return emptyMap()
        return raw.split(";").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1).trim()
        }.toMap()
    }

    private fun sapisid(cookies: Map<String, String>): String? =
        cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"]

    fun isLoggedIn(): Boolean = sapisid(cookieMap()) != null

    /**
     * Escribe la sesión de YouTube del WebView en [file] (formato Netscape, el que lee `yt-dlp --cookies`).
     * Sirve para el error "Sign in to confirm you're not a bot". null si no hay sesión iniciada.
     */
    fun writeNetscapeCookies(file: File): File? {
        val cookies = cookieMap()
        if (sapisid(cookies) == null) return null
        val expiry = System.currentTimeMillis() / 1000 + 180L * 24 * 3600
        val text = buildString {
            append("# Netscape HTTP Cookie File\n")
            cookies.forEach { (name, value) -> append(".youtube.com\tTRUE\t/\tTRUE\t$expiry\t$name\t$value\n") }
        }
        return try { file.writeText(text); file } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); null }
    }

    /** Borra las cookies del WebView (cierra la sesión de YouTube/Google dentro de la app). */
    fun logout() {
        try {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); }
    }

    private fun sha1Hex(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun authHeader(sapisid: String): String {
        val ts = System.currentTimeMillis() / 1000
        return "SAPISIDHASH ${ts}_${sha1Hex("$ts $sapisid $ORIGIN")}"
    }

    // ---------- Petición ----------

    /** Primera página del feed, o la siguiente si se pasa el token [continuation]. */
    suspend fun fetch(continuation: String? = null): Page = withContext(Dispatchers.IO) {
        val cookies = cookieMap()
        val sid = sapisid(cookies) ?: throw NotLoggedInException()
        val cookieHeader = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

        val locale = Locale.getDefault()
        val client = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", locale.language.ifBlank { "es" })
            .put("gl", locale.country.ifBlank { "MX" })
        val body = JSONObject().put("context", JSONObject().put("client", client))
        if (continuation == null) body.put("browseId", "FEwhat_to_watch")
        else body.put("continuation", continuation)

        val request = Request.Builder()
            .url(ENDPOINT)
            .post(body.toString().toRequestBody(JSON_TYPE))
            .header("User-Agent", USER_AGENT)
            .header("Cookie", cookieHeader)
            .header("Authorization", authHeader(sid))
            .header("Origin", ORIGIN)
            .header("X-Origin", ORIGIN)
            .header("X-Goog-AuthUser", "0")
            .header("X-Youtube-Client-Name", "1")
            .header("X-Youtube-Client-Version", CLIENT_VERSION)
            .build()

        AppHttp.client.newCall(request).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) throw NotLoggedInException()
            if (!resp.isSuccessful) throw java.io.IOException("YouTube respondió ${resp.code}")
            val text = resp.body?.string() ?: throw java.io.IOException("Respuesta vacía")
            parse(JSONObject(text))
        }
    }

    // ---------- Parseo ----------

    private class Acc {
        val videos = ArrayList<FeedVideo>()
        val seen = HashSet<String>()
        var continuation: String? = null
        var avatar: String? = null
    }

    private fun parse(root: JSONObject): Page {
        val acc = Acc()
        walk(root, acc)
        return Page(acc.videos, acc.continuation, acc.avatar)
    }

    private fun walk(node: Any?, acc: Acc) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = node.opt(key)
                    when (key) {
                        // Publicidad: no se muestra ni se recorre.
                        "adSlotRenderer", "displayAdRenderer", "promotedSponsoredVideoRenderer" -> Unit
                        "videoRenderer" -> (value as? JSONObject)?.let { parseVideoRenderer(it) }?.let { add(acc, it) }
                        "lockupViewModel" -> (value as? JSONObject)?.let { parseLockup(it) }?.let { add(acc, it) }
                        // Botón de cuenta de la barra superior: trae la foto de perfil de Google.
                        "topbarMenuButtonRenderer" -> {
                            val thumbs = (value as? JSONObject)?.path("avatar")?.optJSONArray("thumbnails")
                            val url = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            if (url.isNotBlank()) acc.avatar = if (url.startsWith("//")) "https:$url" else url
                        }
                        "continuationItemRenderer" -> {
                            val token = (value as? JSONObject)
                                ?.path("continuationEndpoint", "continuationCommand")?.optString("token")
                            if (!token.isNullOrBlank()) acc.continuation = token
                        }
                        else -> walk(value, acc)
                    }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), acc)
        }
    }

    private fun add(acc: Acc, v: FeedVideo) {
        if (v.videoId.isNotBlank() && v.title.isNotBlank() && acc.seen.add(v.videoId)) acc.videos.add(v)
    }

    /** Formato clásico de tarjeta de video. */
    private fun parseVideoRenderer(o: JSONObject): FeedVideo? {
        val id = o.optString("videoId").ifBlank { return null }
        val url = o.path("navigationEndpoint", "commandMetadata", "webCommandMetadata")?.optString("url").orEmpty()
        if (url.startsWith("/shorts/")) return null
        val owner = o.optJSONObject("ownerText") ?: o.optJSONObject("longBylineText") ?: o.optJSONObject("shortBylineText")
        val channelId = owner?.optJSONArray("runs")?.optJSONObject(0)
            ?.path("navigationEndpoint", "browseEndpoint")?.optString("browseId")?.ifBlank { null }
        val thumbs = o.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        // Duración: lengthText, o la insignia de tiempo sobre la miniatura (los directos no tienen).
        var duration = text(o.optJSONObject("lengthText"))
        if (duration.isBlank()) {
            val overlays = o.optJSONArray("thumbnailOverlays")
            if (overlays != null) for (i in 0 until overlays.length()) {
                val t = overlays.optJSONObject(i)?.path("thumbnailOverlayTimeStatusRenderer")?.optJSONObject("text")
                if (t != null) { duration = text(t); break }
            }
        }
        return FeedVideo(
            videoId = id,
            title = text(o.optJSONObject("title")),
            channel = text(owner),
            channelId = channelId,
            thumb = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty(),
            durationText = duration,
            viewsText = text(o.optJSONObject("viewCountText")),
            publishedText = text(o.optJSONObject("publishedTimeText"))
        )
    }

    /** Formato nuevo (lockupViewModel) que YouTube está migrando en el feed. Solo videos, no listas ni mixes. */
    private fun parseLockup(o: JSONObject): FeedVideo? {
        if (o.optString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO") return null
        val id = o.optString("contentId").ifBlank { return null }
        val meta = o.path("metadata", "lockupMetadataViewModel") ?: return null
        val title = meta.path("title")?.optString("content").orEmpty()
        val channel = meta.path("metadata", "contentMetadataViewModel")
            ?.optJSONArray("metadataRows")?.optJSONObject(0)
            ?.optJSONArray("metadataParts")?.optJSONObject(0)
            ?.path("text")?.optString("content").orEmpty()
        val channelId = meta.path("image", "decoratedAvatarViewModel", "rendererContext", "commandContext", "onTap", "innertubeCommand", "browseEndpoint")
            ?.optString("browseId")?.ifBlank { null }
        val sources = o.path("contentImage", "thumbnailViewModel", "image")?.optJSONArray("sources")

        // Filas de metadatos: la 0 trae el canal; la siguiente, [vistas, tiempo]. Se lee de forma defensiva
        // porque YouTube cambia este árbol con frecuencia.
        val rows = meta.path("metadata", "contentMetadataViewModel")?.optJSONArray("metadataRows")
        val extra = ArrayList<String>()
        if (rows != null) for (r in 1 until rows.length()) {
            val parts = rows.optJSONObject(r)?.optJSONArray("metadataParts") ?: continue
            for (p in 0 until parts.length()) {
                val s = parts.optJSONObject(p)?.path("text")?.optString("content").orEmpty()
                if (s.isNotBlank()) extra.add(s)
            }
        }

        // Duración: insignia en la esquina de la miniatura.
        var duration = ""
        val overlays = o.path("contentImage", "thumbnailViewModel")?.optJSONArray("overlays")
        if (overlays != null) outer@ for (i in 0 until overlays.length()) {
            val badges = overlays.optJSONObject(i)?.path("thumbnailBottomOverlayViewModel")?.optJSONArray("badges") ?: continue
            for (b in 0 until badges.length()) {
                val s = badges.optJSONObject(b)?.path("thumbnailBadgeViewModel")?.optString("text").orEmpty()
                if (s.isNotBlank()) { duration = s; break@outer }
            }
        }
        return FeedVideo(
            videoId = id,
            title = title,
            channel = channel,
            channelId = channelId,
            thumb = sources?.optJSONObject(sources.length() - 1)?.optString("url").orEmpty(),
            durationText = duration,
            viewsText = extra.getOrNull(0).orEmpty(),
            publishedText = extra.getOrNull(1).orEmpty()
        )
    }

    private fun text(o: JSONObject?): String {
        o ?: return ""
        o.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = o.optJSONArray("runs") ?: return ""
        return buildString { for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty()) }
    }

    private fun JSONObject.path(vararg keys: String): JSONObject? {
        var cur: JSONObject? = this
        for (k in keys) cur = cur?.optJSONObject(k)
        return cur
    }
}
