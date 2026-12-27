package com.music.musicflame.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.music.musicflame.api.AppHttp
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Descarga de audio MP3 desde YouTube con yt-dlp (vía Chaquopy) y QuickJS.
 *
 * Flujo: yt-dlp baja el M4A a la caché y se convierte a MP3 (Mp3Encoder, LAME) -> se etiquetan título/artista/álbum/carátula con
 * jaudiotagger según Ajustes > YouTube -> se copia al destino (Música/<carpeta> vía MediaStore, o la
 * carpeta personalizada elegida con el selector del sistema). De una en una, en segundo plano.
 */
object YoutubeDownloader {

    enum class Phase { QUEUED, PREPARING, DOWNLOADING, CONVERTING, SAVING, DONE, ERROR }

    data class Job(
        val videoId: String,
        val title: String,
        val phase: Phase = Phase.QUEUED,
        val progress: Float = 0f,
        /** DONE: ruta/nombre guardado. ERROR: motivo. */
        val message: String? = null,
        /** ERROR por la verificación anti-bot / PO Token de YouTube: la UI muestra un texto corto traducido. */
        val blocked: Boolean = false
    ) {
        val active: Boolean get() = phase != Phase.DONE && phase != Phase.ERROR
    }

    class Request(
        val videoId: String,
        val title: String,
        val artist: String,
        val album: String,
        /** Carátula propia (YouTube Music: portada del álbum). Si es null se usa la miniatura del video. */
        val coverUrl: String? = null
    )

    val jobs = MutableStateFlow<List<Job>>(emptyList())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueLock = Mutex()
    private val initLock = Any()
    @Volatile private var initialized = false
    @Volatile private var updateTried = false
    /** Hasta cuándo no se debe pedir nada a YouTube (tras un bloqueo anti-bot o un reset de conexión). */
    @Volatile private var cooldownUntil = 0L
    @Volatile private var lastFinishedAt = 0L
    @Volatile private var consecutiveBlocks = 0

    /** Pausa corta entre descargas de una cola (álbumes): descargar 10 canciones seguidas dispara el anti-bot. */
    private const val GAP_BETWEEN_MS = 1_500L
    private const val MAX_COOLDOWN_MS = 90_000L

    private fun waitTurn(id: String) {
        val gap = GAP_BETWEEN_MS + (0..1_000).random()
        val until = maxOf(cooldownUntil, lastFinishedAt + gap)
        while (true) {
            val left = until - System.currentTimeMillis()
            if (left <= 0) return
            set(id) { it.copy(phase = Phase.QUEUED) }
            Thread.sleep(minOf(left, 500L))
        }
    }

    private fun registerBlock() {
        consecutiveBlocks++
        val wait = (15_000L * consecutiveBlocks).coerceAtMost(MAX_COOLDOWN_MS)
        cooldownUntil = System.currentTimeMillis() + wait
    }

    fun isBusy(videoId: String): Boolean = jobs.value.any { it.videoId == videoId && it.active }

    fun dismiss(videoId: String) = jobs.update { l -> l.filterNot { it.videoId == videoId && !it.active } }

    fun enqueue(context: Context, req: Request) {
        if (isBusy(req.videoId)) return
        val app = context.applicationContext
        jobs.update { l -> l.filterNot { it.videoId == req.videoId } + Job(req.videoId, req.title) }
        scope.launch {
            queueLock.withLock {
                try {
                    run(app, req)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) { com.music.musicflame.data.AppLog.caught(e);
                    com.music.musicflame.data.AppLog.e(TAG, com.music.musicflame.data.LogText.of("e_download"), e)
                    set(req.videoId) {
                        it.copy(
                            phase = Phase.ERROR,
                            message = e.message?.trim()?.takeLast(350) ?: e.javaClass.simpleName,
                            blocked = looksBlocked(e)
                        )
                    }
                }
            }
        }
    }

    private fun set(id: String, f: (Job) -> Job) = jobs.update { l -> l.map { if (it.videoId == id) f(it) else it } }

    private fun ensureInit(ctx: Context) {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            if (!Python.isStarted()) Python.start(AndroidPlatform(ctx))
            py().callAttr("activate", updateDir(ctx))
            initialized = true
        }
    }

    private fun py(): PyObject = Python.getInstance().getModule("mf_ytdl")
    private fun updateDir(ctx: Context) = File(ctx.filesDir, "ytdlp").absolutePath
    private fun qjs(ctx: Context) = File(ctx.applicationInfo.nativeLibraryDir, "libqjs.so").absolutePath

    /** La llama Python durante la descarga (ver proguard-rules.pro). */
    fun interface ProgressListener { fun onProgress(fraction: Float) }

    /**
     * YouTube rompe yt-dlp seguido: se actualiza una vez por proceso, y como mucho una vez cada 24 h.
     * Se baja la última versión estable de PyPI.
     */
    private fun updateYtDlpIfNeeded(ctx: Context) {
        if (updateTried) return
        updateTried = true
        val prefs = ctx.getSharedPreferences("youtube_settings", Context.MODE_PRIVATE)
        val last = prefs.getLong("ytdlp_updated_at", 0L)
        val now = System.currentTimeMillis()
        if (now - last < 24L * 60 * 60 * 1000) return
        updateYtDlp(ctx, prefs, now)
    }

    /**
     * Se llama cuando YouTube bloqueó la descarga: baja la versión más nueva de yt-dlp aunque no hayan pasado
     * 24 h (como mucho una vez por hora). true si se pudo actualizar y vale la pena reintentar.
     */
    private fun forceUpdateYtDlp(ctx: Context): Boolean {
        val prefs = ctx.getSharedPreferences("youtube_settings", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("ytdlp_updated_at", 0L) < 60L * 60 * 1000) return false
        return updateYtDlp(ctx, prefs, now)
    }

    private fun updateYtDlp(ctx: Context, prefs: android.content.SharedPreferences, now: Long): Boolean = try {
        py().callAttr("update", updateDir(ctx))
        prefs.edit().putLong("ytdlp_updated_at", now).apply()
        true
    } catch (e: Throwable) { com.music.musicflame.data.AppLog.caught(e);
        Log.w(TAG, "No se pudo actualizar yt-dlp", e)
        false
    }

    /** Errores de la verificación anti-bot de YouTube (inicio de sesión "no soy un bot", PO Token, 403). */
    /** "YouTube may have enabled the SABR-only streaming experiment": se arregla actualizando yt-dlp, no esperando. */
    private fun looksSabr(e: Throwable): Boolean {
        val m = e.message?.lowercase().orEmpty()
        return "sabr" in m || "issues/12482" in m || "only images are available" in m
    }

    private fun looksBlocked(e: Throwable): Boolean {
        val m = e.message?.lowercase().orEmpty()
        return looksSabr(e) || "not a bot" in m || "po token" in m || "http error 403" in m || "sign in to confirm" in m ||
                "http error 429" in m || "too many requests" in m
    }

    /** Errores de red transitorios ("Errno 104 Connection reset by peer", timeouts): vale la pena reintentar. */
    private fun looksTransient(e: Throwable): Boolean {
        val m = e.message?.lowercase().orEmpty()
        return "errno 104" in m || "connection reset" in m || "timed out" in m || "timeout" in m ||
                "remote end closed" in m || "http error 429" in m || "too many requests" in m ||
                "http error 5" in m || "incompleteread" in m
    }

    /**
     * "Video unavailable / This video is not available": el video se borró, es privado o está bloqueado en tu
     * región. No es un bloqueo anti-bot, así que probar los 7 clientes de yt-dlp solo gasta CPU/batería
     * (en el log salían 6-7 intentos idénticos por canción) y alarga la cola.
     */
    private fun looksUnavailable(e: Throwable): Boolean {
        val m = e.message?.lowercase().orEmpty()
        return "video unavailable" in m || "this video is not available" in m ||
                "private video" in m || "video has been removed" in m
    }

    /** yt-dlp no pudo resolver el reto de JavaScript de YouTube: repetir lo mismo con espera no lo arregla. */
    private fun looksJsChallenge(e: Throwable): Boolean {
        val m = e.message?.lowercase().orEmpty()
        return "challenge solving failed" in m || "signature solving failed" in m || "no supported javascript runtime" in m
    }

    /** "This video is DRM protected": suele ser un experimento del cliente tv o un video de renta/Premium. */
    private fun looksDrm(e: Throwable): Boolean = "drm protected" in e.message?.lowercase().orEmpty()

    private fun looksOffline(e: Throwable): Boolean {
        val m = e.message?.lowercase().orEmpty()
        return "unable to resolve host" in m || "network is unreachable" in m || "no address associated" in m
    }

    class LinkTrack(val videoId: String, val title: String, val artist: String, val durationSec: Long)

    /** Contenido de un enlace. album = nombre de la lista o álbum (null si es un solo video). */
    class LinkInfo(val album: String?, val coverUrl: String?, val tracks: List<LinkTrack>)

    /** oEmbed público de YouTube. null si no responde (privado, sin inserción, sin red): se usa yt-dlp. */
    private fun quickVideoInfo(url: String): LinkInfo? = try {
        val id = android.net.Uri.parse(url).getQueryParameter("v")
        val endpoint = "https://www.youtube.com/oembed?format=json&url=" + android.net.Uri.encode(url)
        val client = com.music.musicflame.api.AppHttp.client.newBuilder()
            .callTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        client.newCall(okhttp3.Request.Builder().url(endpoint).build()).execute().use { r ->
            val o = if (r.isSuccessful) org.json.JSONObject(r.body?.string().orEmpty()) else null
            val title = o?.optString("title").orEmpty()
            if (id == null || title.isEmpty()) null else {
                val artist = o?.optString("author_name").orEmpty().removeSuffix(" - Topic")
                LinkInfo(null, null, listOf(LinkTrack(id, title, artist, 0L)))
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "oEmbed no disponible", e)
        null
    }

    /** Lee el enlace sin descargar nada. Bloquea: llamar desde Dispatchers.IO. */
    fun resolveLink(ctx: Context, link: YoutubeLink.Parsed): LinkInfo {
        // Un solo video: título y canal en ~1 s, sin arrancar yt-dlp. La descarga sigue usando yt-dlp.
        if (!link.playlist) quickVideoInfo(link.url)?.let { return it }
        ensureInit(ctx)
        fun read() = py().callAttr("info", link.url, qjs(ctx), link.playlist).toString()
        // La actualización de yt-dlp (descarga lenta) solo se hace si la lectura falla.
        val out = try {
            read()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!forceUpdateYtDlp(ctx)) throw e
            read()
        }
        val json = org.json.JSONObject(out)
        val entries = json.optJSONArray("entries")
        val items = if (entries == null) listOf(json) else (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
        fun org.json.JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
        val tracks = items.mapNotNull { o ->
            val id = o.text("id")
            val title = o.text("title")
            if (id.isEmpty() || title.isEmpty() || title == "[Private video]" || title == "[Deleted video]") return@mapNotNull null
            val artist = o.text("artist").ifEmpty { o.text("channel").ifEmpty { o.text("uploader") } }
            LinkTrack(id, title, artist.removeSuffix(" - Topic"), o.optDouble("duration", 0.0).toLong())
        }.distinctBy { it.videoId }
        val name = if (entries == null) null else json.text("title")
        // Solo los álbumes traen portada propia; en una playlist cada canción usa su miniatura.
        val isAlbum = name?.startsWith("Album - ") == true || "OLAK5uy_" in link.url
        val thumbs = json.optJSONArray("thumbnails")
        val cover = if (isAlbum && thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.text("url")?.ifEmpty { null }
        } else null
        return LinkInfo(name?.removePrefix("Album - "), cover, tracks)
    }

    private fun run(ctx: Context, req: Request) {
        val cfg = YoutubeSettings.get(ctx)
        val id = req.videoId
        set(id) { it.copy(phase = Phase.PREPARING) }
        ensureInit(ctx)
        waitTurn(id)

        val work = File(ctx.cacheDir, "ytdl/$id").apply { deleteRecursively(); mkdirs() }
        try {
            // Clientes de YouTube que se prueban en orden. QuickJS (libqjs.so) resuelve los retos de JavaScript; los demás clientes quedan de respaldo.
            // Orden pensado para el experimento SABR de YouTube: los clientes web/mweb a veces solo ofrecen SABR
            // (yt-dlp no puede bajarlo), así que van al final; android_vr, tv y web_embedded siguen dando URLs normales.
            val clients = listOf<String?>(null, "android_vr", "tv", "tv_simply", "web_embedded", "ios", "web_safari")
            var lastUi = 0L
            fun exec(client: String?, cookies: File?) {
                val listener = object : ProgressListener {
                    override fun onProgress(fraction: Float) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastUi >= 250L) {
                        lastUi = now
                        set(id) { it.copy(phase = Phase.DOWNLOADING, progress = fraction.coerceIn(0f, 1f)) }
                    }
                    }
                }
                py().callAttr("download", "https://www.youtube.com/watch?v=$id", "${work.absolutePath}/source.%(ext)s",
                    qjs(ctx), client, cookies?.absolutePath, cfg.maxMinutes, listener)
            }
            /** Prueba cada cliente hasta que uno funcione. null = descargó; si no, el error del último intento. */
            fun tryClients(cookies: File? = null): Exception? {
                var last: Exception? = null
                var unavailableHits = 0
                var jsHits = 0
                // Con sesión (cookies) android_vr/ios no las usan: se prueban solo los clientes que sí.
                val list = if (cookies != null) listOf<String?>(null, "tv", "web_safari", "mweb", "web_embedded") else clients
                for (client in list) {
                    try {
                        set(id) { it.copy(phase = Phase.PREPARING, progress = 0f) }
                        exec(client, cookies)
                        Log.i(TAG, "Descarga lista con cliente ${client ?: "por defecto"}")
                        return null
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                        Log.w(TAG, "Falló el cliente ${client ?: "por defecto"}", e)
                        last = e
                        if (looksOffline(e)) break // sin internet no sirve probar otro cliente
                        // Si 2 clientes distintos (p. ej. por defecto y android_vr) dicen "no disponible", el video
                        // de verdad no está disponible: no se siguen probando los demás.
                        // Igual con DRM: si 2 clientes lo reportan, no se gastan los demás (CPU/batería).
                        if ((looksUnavailable(e) || looksDrm(e)) && ++unavailableHits >= 2) break
                        // Tres clientes con el reto de JavaScript sin resolver: los siguientes no lo van a arreglar.
                        if (looksJsChallenge(e) && ++jsHits >= 3) break
                    }
                }
                return last
            }
            var failure = tryClients()
            if (failure != null && looksBlocked(failure)) {
                registerBlock()
                if (forceUpdateYtDlp(ctx)) {
                    Log.i(TAG, "YouTube bloqueó la descarga: yt-dlp actualizado, reintento")
                    failure = tryClients()
                }
                // Último recurso para "Sign in to confirm you're not a bot": reintentar con la sesión de YouTube
                // que el usuario inició en la app (Ajustes > YouTube). El archivo vive en la carpeta de trabajo
                // y se borra al terminar.
                if (failure != null && looksBlocked(failure)) {
                    val ck = com.music.musicflame.api.YoutubeAccountFeed.writeNetscapeCookies(File(work, "cookies.txt"))
                    if (ck != null) {
                        Log.i(TAG, "Reintento con la sesión de YouTube de la app")
                        failure = tryClients(ck)
                    }
                }
            }
            // Resets de conexión / 429: espera con backoff y reintenta hasta 2 veces más.
            var attempt = 0
            while (failure != null && !looksOffline(failure) && !looksSabr(failure) && !looksJsChallenge(failure) && (looksTransient(failure) || looksBlocked(failure)) && attempt < 2) {
                attempt++
                val backoff = 6_000L * attempt + (0..2_000).random()
                Log.i(TAG, "Fallo transitorio, reintento $attempt en ${backoff}ms")
                set(id) { it.copy(phase = Phase.QUEUED, progress = 0f) }
                Thread.sleep(backoff)
                failure = tryClients()
            }
            if (failure == null) consecutiveBlocks = 0
            lastFinishedAt = System.currentTimeMillis()
            if (failure != null) throw failure

            val source = File(work, "source.m4a")
            if (!source.exists() || source.length() == 0L) {
                throw IllegalStateException(
                    if (cfg.maxMinutes > 0) "Sin archivo (¿supera ${cfg.maxMinutes} min o no está disponible?)"
                    else "Sin archivo de salida"
                )
            }

            set(id) { it.copy(phase = Phase.CONVERTING, progress = 0f) }
            val m4a = cfg.saveM4a
            val ext = if (m4a) "m4a" else "mp3"
            val audio = File(work, "audio.$ext")
            if (m4a) remux(source, audio) else {
                var lastPct = -1
                com.music.musicflame.audio.Mp3Encoder.convert(source, audio) { f ->
                    val pct = (f * 100).toInt()
                    if (pct != lastPct) {
                        lastPct = pct
                        set(id) { it.copy(progress = f) }
                    }
                }
            }

            set(id) { it.copy(phase = Phase.SAVING, progress = 1f) }
            tag(audio, req, cfg)

            val safe = "${req.artist} - ${req.title}".trim(' ', '-').ifBlank { id }
                .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").take(120)
            val saved = save(ctx, audio, "$safe.$ext", cfg)
            YoutubeDownloads.record(ctx, id, saved.uri)
            set(id) { it.copy(phase = Phase.DONE, progress = 1f, message = saved.label) }
        } finally {
            lastFinishedAt = System.currentTimeMillis()
            work.deleteRecursively()
            // Al final, para que la actualización diaria no retrase esta descarga.
            updateYtDlpIfNeeded(ctx)
        }
    }

    // ---------------------------------------------------------------------------------------------
    //  M4A
    // ---------------------------------------------------------------------------------------------

    private fun mimeOf(name: String) = if (name.endsWith(".m4a")) "audio/mp4" else "audio/mpeg"

    /** El M4A de YouTube viene fragmentado: se reempaqueta sin recodificar para que se pueda etiquetar e indexar. */
    private fun remux(src: File, dst: File) {
        val extractor = android.media.MediaExtractor()
        var muxer: android.media.MediaMuxer? = null
        try {
            extractor.setDataSource(src.absolutePath)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            extractor.selectTrack(track)
            val out = android.media.MediaMuxer(dst.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = out
            val outTrack = out.addTrack(extractor.getTrackFormat(track))
            out.start()
            val buffer = java.nio.ByteBuffer.allocate(1 shl 20)
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.set(0, size, extractor.sampleTime, android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME)
                out.writeSampleData(outTrack, buffer, info)
                extractor.advance()
            }
            out.stop()
        } finally {
            muxer?.release()
            extractor.release()
        }
    }

    // ---------------------------------------------------------------------------------------------
    //  Etiquetas
    // ---------------------------------------------------------------------------------------------

    private fun tag(file: File, req: Request, cfg: YoutubeSettings) {
        try {
            val audio = AudioFileIO.read(file)
            val tag = audio.tagOrCreateAndSetDefault
            if (!cfg.tagTitle) tag.deleteField(FieldKey.TITLE)
            else if (req.title.isNotBlank()) tag.setField(FieldKey.TITLE, req.title)
            if (!cfg.tagArtist) tag.deleteField(FieldKey.ARTIST)
            else if (req.artist.isNotBlank()) tag.setField(FieldKey.ARTIST, req.artist)
            if (!cfg.tagAlbum) tag.deleteField(FieldKey.ALBUM)
            else if (req.album.isNotBlank()) tag.setField(FieldKey.ALBUM, req.album)
            if (!cfg.coverHd) {
                tag.deleteArtworkField()
            } else {
                fetchCover(req.videoId, cfg.coverSquare, req.coverUrl)?.let { bytes ->
                    val art = ArtworkFactory.getNew()
                    art.binaryData = bytes
                    art.mimeType = "image/jpeg"
                    art.pictureType = 3 // portada frontal (sin esto queda en -1)
                    try { tag.deleteArtworkField() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); }
                    tag.setField(art)
                }
            }
            audio.commit()
        } catch (e: Throwable) { com.music.musicflame.data.AppLog.caught(e);
            // Sin etiquetas el MP3 sigue siendo válido: se guarda igual.
            Log.w(TAG, "No se pudieron escribir las etiquetas", e)
        }
    }

    /** Descarga [url], la recorta al centro en 1:1 si [square] y la devuelve como JPEG; null si falla o es muy chica. */
    private fun fetchCoverFrom(url: String, square: Boolean): ByteArray? {
        val bytes = try {
            val r = okhttp3.Request.Builder().url(url).build()
            AppHttp.client.newCall(r).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); null }
        if (bytes == null || bytes.size < 2000) return null
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val out = if (square) {
            val side = minOf(bmp.width, bmp.height)
            Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        } else bmp
        return ByteArrayOutputStream().use { bos ->
            out.compress(Bitmap.CompressFormat.JPEG, 95, bos)
            bos.toByteArray()
        }
    }

    /** [coverUrl] si hay (YouTube Music); si no, miniatura de mayor resolución disponible (maxres > sd > hq). */
    private fun fetchCover(videoId: String, square: Boolean, coverUrl: String? = null): ByteArray? {
        if (!coverUrl.isNullOrBlank()) fetchCoverFrom(coverUrl, square)?.let { return it }
        for (name in listOf("maxresdefault", "sddefault", "hqdefault")) {
            fetchCoverFrom("https://i.ytimg.com/vi/$videoId/$name.jpg", square)?.let { return it }
        }
        return null
    }

    // ---------------------------------------------------------------------------------------------
    //  Destino
    // ---------------------------------------------------------------------------------------------

    private class Saved(val label: String, val uri: String)

    private fun save(ctx: Context, src: File, displayName: String, cfg: YoutubeSettings): Saved {
        val resolver = ctx.contentResolver
        val tree = cfg.treeUri?.let { Uri.parse(it) }
        if (tree != null) {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(resolver, parent, mimeOf(displayName), displayName)
                ?: throw java.io.IOException("No se pudo crear el archivo en la carpeta elegida")
            resolver.openOutputStream(doc)?.use { out -> src.inputStream().use { it.copyTo(out) } }
                ?: throw java.io.IOException("No se pudo escribir en la carpeta elegida")
            scanDocument(ctx, doc)
            return Saved(displayName, doc.toString())
        }
        val folder = normalizeFolder(cfg.folderName)
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeOf(displayName))
            put(MediaStore.Audio.Media.RELATIVE_PATH, if (folder.isEmpty()) "Music" else "Music/$folder")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw java.io.IOException("MediaStore no creó el archivo")
        try {
            resolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } }
                ?: throw java.io.IOException("No se pudo escribir el archivo")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            resolver.delete(uri, null, null)
            throw e
        }
        return Saved(if (folder.isEmpty()) "Music/$displayName" else "Music/$folder/$displayName", uri.toString())
    }

    /**
     * Carpeta dentro de Música según Ajustes > YouTube. Acepta "MusicFlame", "Rock/Korn" o incluso
     * "Music/Rock" (el prefijo "Music/" que ya pone la pantalla de Ajustes no se duplica), y limpia
     * caracteres que Android no permite y los ".." para que nunca se salga de Música.
     */
    private fun normalizeFolder(raw: String): String {
        val parts = raw.replace('\\', '/').split('/')
            .map { it.replace(Regex("[:*?\"<>|\\p{Cntrl}]"), "_").trim().trim('.') }
            .filter { it.isNotEmpty() }
        val cleaned = if (parts.firstOrNull().equals("music", ignoreCase = true) ||
            parts.firstOrNull().equals("música", ignoreCase = true)) parts.drop(1) else parts
        // Vacío de verdad (ajuste en blanco) = carpeta por defecto; "Music" a secas = raíz de Música.
        if (parts.isEmpty()) return YoutubeSettings.DEFAULT_FOLDER
        return cleaned.joinToString("/")
    }

    /**
     * Un archivo creado en una carpeta elegida con el selector (SAF) no entra solo a MediaStore, por eso la
     * canción descargada no aparecía en la biblioteca. Se deduce su ruta real (almacenamiento interno o SD)
     * y se le pide al sistema que la indexe.
     */
    private fun scanDocument(ctx: Context, doc: Uri) {
        try {
            val docId = DocumentsContract.getDocumentId(doc) // p. ej. "primary:Music/Rock/a.mp3"
            val volume = docId.substringBefore(':')
            val rel = docId.substringAfter(':', "")
            if (rel.isBlank()) return
            val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
            val path = "$root/$rel"
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(path), arrayOf(mimeOf(path)), null)
        } catch (e: Throwable) { com.music.musicflame.data.AppLog.caught(e);
            Log.w(TAG, "No se pudo indexar la canción en la carpeta elegida", e)
        }
    }

    private const val TAG = "YoutubeDownloader"
}