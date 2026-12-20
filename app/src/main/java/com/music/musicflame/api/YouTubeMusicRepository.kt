package com.music.musicflame.api

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * YouTube Music (API interna "InnerTube", cliente WEB_REMIX): búsqueda de canciones y álbumes con
 * metadatos oficiales (título, artista, álbum, duración, portada cuadrada) y pistas de un álbum.
 * No usa la cuota de YouTube Data API ni necesita API key ni cuenta.
 *
 * La API no es pública ni documentada: el parser busca los `musicResponsiveListItemRenderer` en cualquier
 * parte de la respuesta (en vez de seguir una ruta fija) para tolerar cambios de estructura.
 * La descarga a MP3 se hace con [com.music.musicflame.data.YoutubeDownloader] usando el videoId.
 */
object YouTubeMusicRepository {

    enum class Kind { SONG, ALBUM }

    data class Item(
        val kind: Kind,
        /** Canciones: id del video para yt-dlp. */
        val videoId: String?,
        /** Álbumes: browseId "MPREb_..." para pedir sus pistas. */
        val browseId: String?,
        val title: String,
        val artist: String,
        val album: String,
        val durationSec: Long?,
        val year: String?,
        /** Portada pequeña para listas. */
        val thumb: String,
        /** Portada grande para etiquetar el MP3. */
        val coverHd: String
    ) {
        val key: String get() = videoId ?: browseId ?: "$title|$artist"
    }

    private const val ORIGIN = "https://music.youtube.com"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

    // Filtros de la búsqueda de YouTube Music (mismos valores que usa ytmusicapi).
    private const val PARAMS_SONGS = "EgWKAQIIAWoMEA4QChADEAQQCRAF"
    private const val PARAMS_ALBUMS = "EgWKAQIYAWoMEA4QChADEAQQCRAF"

    private const val MAX_ENTRIES = 30
    private const val TTL_MS = 20 * 60_000L

    private class Entry(val at: Long, val items: List<Item>)

    private val cache = object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean = size > MAX_ENTRIES
    }

    fun normalize(query: String): String = query.trim().lowercase().replace(Regex("\\s+"), " ")

    suspend fun search(query: String, kind: Kind, force: Boolean = false): List<Item> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val key = "${kind.name}|$q"
        val now = SystemClock.elapsedRealtime()
        synchronized(cache) {
            if (!force) cache[key]?.takeIf { now - it.at < TTL_MS }?.let { return it.items }
        }
        val body = baseBody().put("query", q).put("params", if (kind == Kind.SONG) PARAMS_SONGS else PARAMS_ALBUMS)
        val root = post("search", body)
        val items = ArrayList<JSONObject>().also { collect(root, it) }
            .mapNotNull { parseSearchItem(it, kind) }
            .distinctBy { it.key }
        synchronized(cache) { cache[key] = Entry(now, items) }
        return items
    }

    /** Pistas de un álbum. El artista, el álbum y la portada se heredan del [album] elegido en la búsqueda. */
    suspend fun albumTracks(album: Item): List<Item> {
        val id = album.browseId ?: return emptyList()
        val root = post("browse", baseBody().put("browseId", id))
        return ArrayList<JSONObject>().also { collect(root, it) }.mapNotNull { r ->
            val videoId = videoIdOf(r) ?: return@mapNotNull null
            val title = columnSegments(r, 0).firstOrNull().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val fixed = r.optJSONArray("fixedColumns")?.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")?.optJSONObject("text")
                ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            Item(
                kind = Kind.SONG, videoId = videoId, browseId = null,
                title = title, artist = album.artist, album = album.title,
                durationSec = parseDuration(fixed), year = album.year,
                thumb = album.thumb, coverHd = album.coverHd
            )
        }.distinctBy { it.key }
    }

    // ---------------------------------------------------------------------------------------------
    //  HTTP
    // ---------------------------------------------------------------------------------------------

    private fun baseBody(): JSONObject {
        // clientVersion con la fecha de ayer (como hace ytmusicapi): YouTube rechaza versiones muy viejas.
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val version = "1." + SimpleDateFormat("yyyyMMdd", Locale.US).format(cal.time) + ".01.00"
        val locale = Locale.getDefault()
        val client = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", version)
            .put("hl", locale.language.ifBlank { "en" })
            .put("gl", locale.country.ifBlank { "US" })
        return JSONObject().put("context", JSONObject().put("client", client))
    }

    private suspend fun post(endpoint: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", UA)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("Cookie", "SOCS=CAI")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        AppHttp.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val text = resp.body?.string().orEmpty()
            if (text.isBlank()) throw IOException("Respuesta vacía")
            JSONObject(text)
        }
    }

    // ---------------------------------------------------------------------------------------------
    //  Parser
    // ---------------------------------------------------------------------------------------------

    /** Recorre todo el JSON y junta cada `musicResponsiveListItemRenderer` (sin entrar dentro de ellos). */
    private fun collect(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (k == "musicResponsiveListItemRenderer" && v is JSONObject) out.add(v) else collect(v, out)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), out)
        }
    }

    /** Junta los `runs` en segmentos separados por " • " (cada segmento une sus runs, p. ej. "A & B"). */
    private fun segmentsOf(runs: JSONArray?): List<String> {
        if (runs == null) return emptyList()
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (i in 0 until runs.length()) {
            val t = runs.optJSONObject(i)?.optString("text").orEmpty()
            if (t.trim() == "•") {
                if (cur.isNotBlank()) out.add(cur.toString().trim())
                cur.setLength(0)
            } else cur.append(t)
        }
        if (cur.isNotBlank()) out.add(cur.toString().trim())
        return out
    }

    /** Textos de una columna de un `musicResponsiveListItemRenderer`, separados por " • ". */
    private fun columnSegments(item: JSONObject, column: Int): List<String> = segmentsOf(
        item.optJSONArray("flexColumns")?.optJSONObject(column)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
            ?.optJSONArray("runs")
    )

    private fun videoIdOf(item: JSONObject): String? {
        item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }?.let { return it }
        return item.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")
            ?.optString("videoId")?.takeIf { it.isNotBlank() }
    }

    private fun browseIdOf(item: JSONObject): String? {
        val direct = item.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId")
        val viaTitle = item.optJSONArray("flexColumns")?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
            ?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")?.optString("browseId")
        return listOf(direct, viaTitle).firstOrNull { !it.isNullOrBlank() && it.startsWith("MPRE") }
    }

    private fun thumbOf(item: JSONObject): String? {
        val arr = item.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails") ?: return null
        return arr.optJSONObject(arr.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
    }

    /** Pide a googleusercontent una portada cuadrada de [size] px (si la URL no admite tamaño, queda igual). */
    private fun sized(url: String, size: Int): String =
        url.replace(Regex("=w\\d+-h\\d+[^&]*$"), "=w$size-h$size")
            .replace(Regex("=s\\d+[^&]*$"), "=s$size")

    private val DURATION = Regex("^\\d+(:\\d{2}){1,2}$")
    private val YEAR = Regex("^\\d{4}$")
    private val SONG_LABELS = setOf("song", "canción", "cancion", "música", "musica", "video", "vídeo", "música (vídeo)")

    private fun parseDuration(text: String?): Long? {
        if (text == null || !DURATION.matches(text.trim())) return null
        return text.trim().split(":").map { it.toLong() }.fold(0L) { acc, n -> acc * 60 + n }
    }

    private fun parseSearchItem(r: JSONObject, kind: Kind): Item? {
        val title = columnSegments(r, 0).firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        var seg = columnSegments(r, 1)
        val thumb = thumbOf(r) ?: ""
        return when (kind) {
            Kind.SONG -> {
                val videoId = videoIdOf(r) ?: return null
                if (seg.isNotEmpty() && seg.first().lowercase() in SONG_LABELS) seg = seg.drop(1)
                val duration = seg.lastOrNull()?.let { parseDuration(it) }
                val body = if (duration != null) seg.dropLast(1) else seg
                Item(
                    kind = kind, videoId = videoId, browseId = null, title = title,
                    artist = body.getOrNull(0).orEmpty(), album = body.getOrNull(1).orEmpty(),
                    durationSec = duration, year = null,
                    thumb = sized(thumb, 226), coverHd = sized(thumb, 1200)
                )
            }
            Kind.ALBUM -> {
                val browseId = browseIdOf(r) ?: return null
                // El primer segmento es el tipo ("Álbum", "Sencillo", "EP"); el último, el año.
                if (seg.isNotEmpty()) seg = seg.drop(1)
                val year = seg.lastOrNull()?.takeIf { YEAR.matches(it) }
                val body = if (year != null) seg.dropLast(1) else seg
                Item(
                    kind = kind, videoId = null, browseId = browseId, title = title,
                    artist = body.getOrNull(0).orEmpty(), album = title,
                    durationSec = null, year = year,
                    thumb = sized(thumb, 226), coverHd = sized(thumb, 1200)
                )
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    //  Inicio (sin cuenta): estantes de la portada de YouTube Music
    // ---------------------------------------------------------------------------------------------

    data class Shelf(val title: String, val items: List<Item>)

    private const val HOME_TTL_MS = 30 * 60_000L
    @Volatile private var homeCache: Pair<Long, List<Shelf>>? = null

    private val ALBUM_LABELS = setOf("album", "álbum", "single", "sencillo", "ep")

    /**
     * Portada de YouTube Music sin iniciar sesión (canciones y álbumes populares). Si la portada no trae nada
     * utilizable, cae a dos búsquedas ("top hits" y "best albums") para que la pantalla nunca quede vacía.
     */
    suspend fun home(force: Boolean = false): List<Shelf> {
        val now = SystemClock.elapsedRealtime()
        homeCache?.takeIf { !force && now - it.first < HOME_TTL_MS }?.let { return it.second }
        var shelves = try {
            parseHome(post("browse", baseBody().put("browseId", "FEmusic_home")))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            android.util.Log.w("YOUTUBE_MUSIC", "Portada no disponible, uso búsquedas", e)
            emptyList()
        }
        if (shelves.isEmpty()) {
            val songs = search("top hits", Kind.SONG).take(15)
            val albums = search("best albums", Kind.ALBUM).take(15)
            shelves = listOfNotNull(
                if (songs.isNotEmpty()) Shelf("", songs) else null,
                if (albums.isNotEmpty()) Shelf("", albums) else null
            )
        }
        if (shelves.isNotEmpty()) homeCache = now to shelves
        return shelves
    }

    private fun collectShelves(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if ((k == "musicCarouselShelfRenderer" || k == "musicShelfRenderer") && v is JSONObject) out.add(v)
                    else collectShelves(v, out)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) collectShelves(node.opt(i), out)
        }
    }

    private fun parseHome(root: JSONObject): List<Shelf> {
        val renderers = ArrayList<JSONObject>().also { collectShelves(root, it) }
        val out = ArrayList<Shelf>()
        for (r in renderers) {
            val title = r.optJSONObject("header")?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                ?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                ?: r.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                ?: ""
            val contents = r.optJSONArray("contents") ?: continue
            val items = ArrayList<Item>()
            for (i in 0 until contents.length()) {
                val c = contents.optJSONObject(i) ?: continue
                val item = c.optJSONObject("musicResponsiveListItemRenderer")?.let { parseSearchItem(it, Kind.SONG) }
                    ?: c.optJSONObject("musicTwoRowItemRenderer")?.let { parseTwoRow(it) }
                if (item != null) items.add(item)
            }
            val unique = items.distinctBy { it.key }.take(12)
            if (unique.isNotEmpty()) out.add(Shelf(title, unique))
            if (out.size >= 8) break
        }
        return out
    }

    /** Tarjeta de dos filas de la portada: álbum (browseId MPRE...) o canción/video (watchEndpoint). */
    private fun parseTwoRow(r: JSONObject): Item? {
        val title = r.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?.takeIf { it.isNotBlank() } ?: return null
        var seg = segmentsOf(r.optJSONObject("subtitle")?.optJSONArray("runs"))
        val nav = r.optJSONObject("navigationEndpoint")
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId")?.takeIf { it.startsWith("MPRE") }
        val videoId = nav?.optJSONObject("watchEndpoint")?.optString("videoId")?.takeIf { it.isNotBlank() }
        val thumbs = r.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumb = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
        if (seg.isNotEmpty() && seg.first().lowercase() in ALBUM_LABELS + SONG_LABELS) seg = seg.drop(1)
        return when {
            browseId != null -> {
                val year = seg.lastOrNull()?.takeIf { YEAR.matches(it) }
                val body = if (year != null) seg.dropLast(1) else seg
                Item(Kind.ALBUM, null, browseId, title, body.getOrNull(0).orEmpty(), title, null, year, sized(thumb, 226), sized(thumb, 1200))
            }
            videoId != null -> Item(Kind.SONG, videoId, null, title, seg.getOrNull(0).orEmpty(), "", null, null, sized(thumb, 226), sized(thumb, 1200))
            else -> null
        }
    }

    // ---------------------------------------------------------------------------------------------
    //  Búsquedas recientes
    // ---------------------------------------------------------------------------------------------

    private const val PREFS = "youtube_music"
    private const val K_RECENT = "recent"
    private const val RECENT_MAX = 8

    fun recent(ctx: Context): List<String> =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(K_RECENT, "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun addRecent(ctx: Context, query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val list = (listOf(q) + recent(ctx).filterNot { it.equals(q, ignoreCase = true) }).take(RECENT_MAX)
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(K_RECENT, list.joinToString("\n")).apply()
    }

    fun clearRecent(ctx: Context) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(K_RECENT).apply()
    }
}
