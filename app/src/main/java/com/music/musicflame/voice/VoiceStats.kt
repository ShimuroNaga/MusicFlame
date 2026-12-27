package com.music.musicflame.voice

import com.music.musicflame.data.JarvisLang
import android.content.Context
import com.music.musicflame.data.Song
import com.music.musicflame.data.SongLibraryHolder
import com.music.musicflame.data.StatsRepository

/**
 * Estadísticas habladas. Las calcula la app con tus datos reales; el modelo solo elige qué dato quieres
 * ([KINDS]) y nunca ve ni inventa los números. Llamar desde un hilo de fondo con la biblioteca cargada.
 */
object VoiceStats {
    val KINDS = setOf("now_playing", "top_song", "top_artist", "minutes", "wrapped")

    private val UNKNOWN = setOf("", "desconocido", "unknown", "<unknown>")

    fun answer(ctx: Context, kind: String, lang: String, nowPlaying: Song?): String {
        val en = lang == "en"
        val pt = lang == "pt"
        if (kind == "now_playing") {
            return if (nowPlaying == null) (JarvisLang.pick(lang, "Ahora mismo no suena nada.", "Nothing is playing right now.", "Agora não está tocando nada.", "现在没有在播放。", "अभी कुछ नहीं चल रहा।", "لا شيء يعمل الآن."))
            else JarvisLang.pick(lang, "Suena «${nowPlaying.title}» de ${nowPlaying.artist}.", "Now playing «${nowPlaying.title}» by ${nowPlaying.artist}.", "Está tocando «${nowPlaying.title}» de ${nowPlaying.artist}.", "正在播放 ${nowPlaying.artist} 的《${nowPlaying.title}》。", "${nowPlaying.artist} का «${nowPlaying.title}» चल रहा है।", "يعمل الآن «${nowPlaying.title}» لـ ${nowPlaying.artist}.")
        }
        val stats = StatsRepository(ctx).getAllStats().filter { it.value.playCount > 0 }
        if (stats.isEmpty()) return JarvisLang.pick(lang, "Aún no tengo suficiente historial de escucha.", "I don't have enough listening history yet.", "Ainda não tenho histórico de audição suficiente.", "我还没有足够的收听记录。", "अभी सुनने का पर्याप्त इतिहास नहीं है।", "لا يوجد سجل استماع كافٍ بعد.")
        val byId = SongLibraryHolder.songs.associateBy { it.id }
        val topSong = stats.entries.sortedByDescending { it.value.playCount }
            .firstNotNullOfOrNull { e -> byId[e.key]?.let { it to e.value.playCount } }
        val topArtist = stats.entries.mapNotNull { e -> byId[e.key]?.artist?.let { it to e.value.playCount } }
            .filter { it.first.trim().lowercase() !in UNKNOWN }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
            .maxByOrNull { it.value }
        val minutes = stats.values.sumOf { it.totalListenedMs } / 60_000L
        val time = if (minutes >= 120) (JarvisLang.pick(lang, "${minutes / 60} horas", "${minutes / 60} hours", "${minutes / 60} horas", "${minutes / 60} 小时", "${minutes / 60} घंटे", "${minutes / 60} ساعة")) else (JarvisLang.pick(lang, "$minutes minutos", "$minutes minutes", "$minutes minutos", "$minutes 分钟", "$minutes मिनट", "$minutes دقيقة"))

        val song = topSong?.let { JarvisLang.pick(lang, "tu canción más escuchada es «${it.first.title}» con ${it.second} reproducciones", "your most played song is «${it.first.title}» with ${it.second} plays", "sua música mais ouvida é «${it.first.title}» com ${it.second} reproduções", "你听得最多的歌是《${it.first.title}》，播放了 ${it.second} 次", "आपका सबसे ज़्यादा सुना गाना «${it.first.title}» है, ${it.second} बार", "أكثر أغنية استمعت إليها هي «${it.first.title}» بعدد ${it.second} مرة") }
        val artist = topArtist?.let { JarvisLang.pick(lang, "tu artista más escuchado es ${it.key}", "your top artist is ${it.key}", "seu artista mais ouvido é ${it.key}", "你听得最多的歌手是 ${it.key}", "आपके सबसे ज़्यादा सुने कलाकार ${it.key} हैं", "أكثر فنان تستمع إليه هو ${it.key}") }
        val total = JarvisLang.pick(lang, "llevas unos $time escuchando", "you've listened for about $time", "você já ouviu cerca de $time", "你大约听了 $time", "आपने लगभग $time तक सुना है", "استمعت لمدة $time تقريبًا")
        return when (kind) {
            "top_song" -> song?.replaceFirstChar { it.uppercase() }?.plus(".") ?: (JarvisLang.pick(lang, "No encontré una canción top.", "I couldn't find a top song.", "Não encontrei uma música top.", "找不到最常听的歌。", "कोई टॉप गाना नहीं मिला।", "لم أجد أغنية متصدّرة."))
            "top_artist" -> artist?.replaceFirstChar { it.uppercase() }?.plus(".") ?: (JarvisLang.pick(lang, "No encontré un artista top.", "I couldn't find a top artist.", "Não encontrei um artista top.", "找不到最常听的歌手。", "कोई टॉप कलाकार नहीं मिला।", "لم أجد فنانًا متصدّرًا."))
            "minutes" -> total.replaceFirstChar { it.uppercase() } + "."
            else -> listOfNotNull(song, artist, total).joinToString(if (en) "; " else if (pt) "; " else "; ").replaceFirstChar { it.uppercase() } + "."
        }
    }
}
