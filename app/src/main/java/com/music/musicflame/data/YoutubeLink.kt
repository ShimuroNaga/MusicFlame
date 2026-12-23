package com.music.musicflame.data

/** Enlace de YouTube / YouTube Music pegado en el buscador. */
object YoutubeLink {

    /** url ya normalizada para yt-dlp; playlist = lista o álbum. */
    class Parsed(val url: String, val playlist: Boolean)

    private val urlRegex = Regex("""(?:https?://)?(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/\S+""", RegexOption.IGNORE_CASE)
    private val idRegex = Regex("[A-Za-z0-9_-]+")

    fun parse(text: String): Parsed? {
        val raw = urlRegex.find(text)?.value ?: return null
        val uri = android.net.Uri.parse(if (raw.startsWith("http", true)) raw else "https://$raw")
        fun String?.clean() = this?.takeIf { idRegex.matches(it) }
        val segments = uri.pathSegments
        val first = segments.firstOrNull()
        // Las mezclas automáticas (RD...) no terminan nunca: de ellas solo se toma la canción.
        val list = uri.getQueryParameter("list").clean()?.takeIf { !it.startsWith("RD") || it.startsWith("RDCLAK") }
        if (list != null) return Parsed("https://www.youtube.com/playlist?list=$list", true)
        if (first == "browse") {
            val id = segments.getOrNull(1).clean() ?: return null
            return Parsed("https://music.youtube.com/browse/$id", true)
        }
        val video = when {
            uri.host.equals("youtu.be", true) -> first
            first == "shorts" || first == "live" || first == "embed" -> segments.getOrNull(1)
            else -> uri.getQueryParameter("v")
        }.clean() ?: return null
        return Parsed("https://www.youtube.com/watch?v=$video", false)
    }
}
