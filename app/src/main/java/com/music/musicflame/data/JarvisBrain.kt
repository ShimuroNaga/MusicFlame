package com.music.musicflame.data

import android.content.Context
import android.media.AudioManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.Normalizer

/**
 * "Cerebro" de acciones de la IA (Jarvis).
 *
 * Reglas de seguridad (a propósito):
 *  1) LISTA BLANCA: la IA solo puede pedir las herramientas de [JarvisTool]. Cualquier otra cosa que
 *     invente se descarta. No existe ninguna herramienta para borrar archivos ni tocar la papelera.
 *  2) La IA NUNCA elige IDs ni rutas: describe lo que quiere (título, artista, "las más escuchadas"...) y
 *     la app lo resuelve contra la biblioteca real. Si no existe, se dice tal cual (nada de inventar).
 *  3) Lo que cambia muchas cosas (quitar favoritos en masa, vaciar una playlist...) pide confirmación Sí / No.
 *  4) Privacidad con Groq: solo salen el texto del usuario, la canción que suena, NOMBRES de playlists y un
 *     resumen de nombres (artistas/géneros). Jamás rutas de archivo.
 */
enum class JarvisTool(val id: String) {
    PLAY_SONG("play_song"), PLAY_ARTIST("play_artist"), PLAY_ALBUM("play_album"),
    PLAY_GENRE("play_genre"), PLAY_PLAYLIST("play_playlist"), PLAY_SELECTION("play_selection"),
    /** Solo la lista blanca: una canción cualquiera entre las más escuchadas según las estadísticas. */
    PLAY_ANY("play_any"),
    QUEUE_NEXT("queue_next"), QUEUE_ADD("queue_add"),
    FAVORITE("favorite"), UNFAVORITE("unfavorite"),
    CREATE_PLAYLIST("create_playlist"), ADD_TO_PLAYLIST("add_to_playlist"), REMOVE_FROM_PLAYLIST("remove_from_playlist"),
    PAUSE("pause"), RESUME("resume"), NEXT("next"), PREVIOUS("previous"),
    VOLUME("volume"), SLEEP_TIMER("sleep_timer"), CANCEL_SLEEP_TIMER("cancel_sleep_timer"),
    REPEAT("repeat"), SHUFFLE_MODE("shuffle_mode"), RENAME_PLAYLIST("rename_playlist"),
    EQ_PRESET("eq_preset"), EQ_BAND("eq_band"), SONG_TITLE("song_title"), SONG_COVER("song_cover"),
    /** Sala de Juntos: las ejecuta la pantalla de voz (necesitan la Activity para abrir el menú de invitar). */
    TOGETHER_CREATE("together_create"), TOGETHER_INVITE("together_invite"),
    /** Teléfono, nivel 1 (sin permisos especiales). Ver [JarvisPhoneSpec] y [JarvisPhone]. */
    OPEN_APP("open_app"), FLASHLIGHT("flashlight"), SET_ALARM("set_alarm"), SET_TIMER("set_timer"),
    CALL("call"), SEND_SMS("send_sms"), OPEN_SETTINGS("open_settings"),
    /** Teléfono, nivel 2 (permisos que concede el usuario). */
    BRIGHTNESS("brightness"), SCREEN_TIMEOUT("screen_timeout"), DND("dnd"),
    /** Teléfono, nivel 3 (Servicio de Accesibilidad propio, apagado por defecto). */
    BACK("back"), HOME("home"), RECENTS("recents"), NOTIFICATIONS("notifications"), QUICK_SETTINGS("quick_settings"),
    SCROLL("scroll"), TAP("tap"), SCREENSHOT("screenshot");

    companion object {
        fun fromId(id: String?): JarvisTool? {
            val k = id?.trim()?.lowercase() ?: return null
            return values().firstOrNull { it.id == k }
        }
    }
}

/** Descripción (no IDs) de un conjunto de canciones. La app lo traduce a canciones reales. */
class JarvisSelector(
    val query: String? = null,      // título(s) concreto(s)
    val source: String? = null,     // most_played | never_played | forgotten | favorites | now_playing | random | playlist
    val theme: String? = null,      // "rock de los 2000", "para estudiar"...
    val genre: String? = null,
    val artist: String? = null,
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val minMinutes: Double? = null,
    val maxMinutes: Double? = null,
    val count: Int? = null,
    val shuffle: Boolean = false
)

class JarvisCall(
    val tool: JarvisTool,
    val songs: JarvisSelector? = null,
    val name: String? = null,       // artista / álbum / género / nombre de la playlist nueva
    val playlist: String? = null,   // playlist objetivo (agregar/quitar)
    val value: Int? = null,         // minutos (temporizador) o % (volumen)
    val direction: String? = null,  // up | down (volumen)
    val shuffle: Boolean = false,
    /** Parámetros de las herramientas de teléfono (ya limpios por [JarvisPhoneSpec]): state, hour, minute, seconds, label, contact, number, text, page, x, y. */
    val args: Map<String, String> = emptyMap()
)

class JarvisPlan(val say: String?, val calls: List<JarvisCall>)

/** Una acción ya resuelta contra la biblioteca real (lista para ejecutarse). */
class JarvisStep(
    val call: JarvisCall,
    val songs: List<Song> = emptyList(),
    val candidates: List<Song> = emptyList(),
    /** Resto de la biblioteca (sin marcar) que la tabla del borrador muestra debajo de las canciones elegidas. */
    val extra: List<Song> = emptyList(),
    val label: String? = null,
    val playlistId: String? = null,
    /** Si no se pudo resolver, el texto ya listo para decírselo al usuario. */
    val problem: String? = null,
    /** Herramientas de teléfono: lo ya resuelto (paquete de la app, número de teléfono). */
    val target: String? = null,
    /** Varias coincidencias (apps, contactos): pares etiqueta → valor. Con [ask] la pantalla de voz pregunta cuál. */
    val choices: List<Pair<String, String>> = emptyList(),
    val ask: String? = null
)

/** [failed]: líneas de lo que NO se pudo hacer (para no decir nunca que se hizo algo que no se hizo). */
class JarvisOutcome(val lines: List<String>, val songIds: List<Long>, val playlistsChanged: Boolean, val failed: List<String> = emptyList())

object JarvisBrain {
    private const val MAX_CALLS = 6
    // Sin tope fijo: el maximo es la cantidad de canciones que tenga el usuario en su biblioteca.
    private const val MAX_SONGS_PER_CALL = Int.MAX_VALUE
    private const val FORGOTTEN_DAYS = 90L

    // ---------- Texto ----------
    // Solo se quitan los acentos latinos y los signos opcionales del árabe. En hindi las vocales SON marcas:
    // quitarlas confundiría palabras distintas.
    private val RE_MARKS = Regex("[\\u0300-\\u036F\\u064B-\\u065F\\u0670\\u0640]+")
    private val RE_SEP = Regex("[^\\p{L}\\p{M}\\p{N}]+") // letras y números de cualquier escritura

    fun fold(s: String): String =
        RE_SEP.replace(RE_MARKS.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), ""), " ").trim()

    // ---------- Atajos sin IA (instantáneos, 0 tokens, funcionan sin internet) ----------
    private val RE_PAUSE = Regex("^(pon )?(pausa|pausar|pausa la musica|pausa la cancion|pausa musica|pause|detente|deten la musica|para la musica|stop|stop the music|pare|parar|pare a musica|parar a musica|pausa a musica|pausar a musica)$")
    private val RE_RESUME = Regex("^(continua|continuar|reanuda|reanudar|resume|play|reproduce|dale play|sigue|continue|retoma|retomar|toca|tocar|toque|da play|de play|segue)$")
    private val RE_NEXT = Regex("^(siguiente|sig|next|skip|salta|saltar|siguiente cancion|next song|salta la cancion|skip song|proxima|proximo|proxima musica|proxima faixa|pula|pule|pular|pula a musica|pular musica|avanca|avancar)$")
    private val RE_PREV = Regex("^(anterior|previous|atras|cancion anterior|previous song|regresa|voltar|volta|volte|musica anterior|faixa anterior|volta a musica)$")
    private val RE_SLEEP = Regex("(apagate|apaga|duermete|temporizador|sleep timer|sleep|apagar|desligar|desliga|desligue|dormir|durma|timer)(?: la musica| a musica| la cancion| the music| music)?( en| de| a los| in| for| em| daqui a| daqui| por)? (\\d{1,3}) ?(min|minuto|minutos|m|minutes)")
    private val RE_SLEEP_OFF = Regex("(cancela|quita|apaga|cancel|stop|cancelar|cancele|remove|remova|desativa|desative|desativar|para|pare) (el |o |a )?(temporizador|sleep timer|timer)")
    private val RE_VOL_SET = Regex("(volumen|volume) (al |a |to |at |ao |em |para |no |na )?(\\d{1,3})")
    private val RE_VOL_UP = Regex("^(sube|subele|sube el volumen|subele al volumen|aumenta el volumen|volume up|turn it up|louder|aumenta|aumentar|aumente|aumenta o volume|aumente o volume|sobe|suba|sobe o volume|suba o volume|mais alto|mais volume)$")
    private val RE_VOL_DOWN = Regex("^(baja|bajale|baja el volumen|bajale al volumen|reduce el volumen|volume down|turn it down|quieter|abaixa|abaixar|abaixe|abaixa o volume|abaixe o volume|baixa|baixe|baixa o volume|baixe o volume|diminui|diminua|diminui o volume|diminua o volume|mais baixo|menos volume)$")

    // ---------- Crear playlists aleatorias sin depender del modelo ----------
    private val RE_MK_VERB = Regex("\\b(crea|creame|crear|haz|hazme|hacer|arma|armame|armar|genera|generame|generar|arroja|arrojame|muestrame|ensename|dame|quiero|necesito|create|make|build|generate|show|want|need|give|cria|crie|criar|faz|faca|fazer|monta|monte|montar|gera|gere|gerar|mostra|mostre|me de|me da|quero|preciso)\\b")
    private val RE_MK_PLAYLIST = Regex("play ?lists?|listas? de reproduccion|listas? de reproducao")
    private val RE_MK_RANDOM = Regex("aleatori|al azar|random|sorpresa|variad|revuelt|surpresa|misturad|embaralhad|ao acaso")
    // "una tabla de mis canciones para elegirlas": sin tema ni artista, la tabla se arma con una muestra de la biblioteca.
    private val RE_MK_PICK = Regex("\\btabla\\b|elegir|escoger|seleccionar|mis canciones|mi musica|table|pick|choose|\\btabela\\b|escolher|selecionar|minhas musicas|minha musica")
    private val RE_MK_COUNT = Regex("(\\d{1,3}|[a-z]+) (canciones|cancion|temas|songs|tracks|musicas|musica|faixas|faixa)")
    private val RE_MK_THEMED = Regex("\\b(playlists?|listas?) (de|del|con|of|with|by|do|da|dos|das|com) (?!mis\\b|mi\\b|todas\\b|toda\\b|minhas\\b|minha\\b|\\d)")
    private val RE_MK_SONGS = Regex("(\\d{1,3}|[a-z]+) (canciones|cancion|temas|musicas|musica|songs|tracks|piezas|faixas|faixa)")
    private val RE_MK_LISTS = Regex("(\\d{1,2}|[a-z]+) (playlists?|listas)")
    private val NUM_WORDS = mapOf(
        "un" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "diez" to 10, "quince" to 15,
        "veinte" to 20, "veinticinco" to 25, "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60,
        "setenta" to 70, "ochenta" to 80, "noventa" to 90, "cien" to 100, "quinientas" to 500, "quinientos" to 500, "ciento" to 100, "doscientas" to 200, "doscientos" to 200,
        "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "hundred" to 100, "five hundred" to 500, "um" to 1, "dois" to 2, "duas" to 2, "dez" to 10, "quinze" to 15, "vinte" to 20, "trinta" to 30, "quarenta" to 40, "cinquenta" to 50, "sessenta" to 60, "setenta" to 70, "oitenta" to 80, "cem" to 100, "duzentas" to 200, "duzentos" to 200, "quinhentas" to 500, "quinhentos" to 500
    )
    private fun numOf(tok: String): Int? = tok.toIntOrNull() ?: NUM_WORDS[tok]

    /**
     * "Crea una playlist de 50 canciones aleatorias" (también "2 playlists aleatorias de 30 canciones").
     * Se resuelve aquí, sin modelo: así siempre sale la tabla de borrador y nunca se queda en un "listo" inventado.
     * Pedidos con artista, género o tema siguen yendo al modelo.
     */
    fun quickCreatePlaylists(text: String, lang: String): JarvisPlan? {
        val f = fold(text)
        if (f.isEmpty() || f.length > 160) return null
        JarvisIntl.randomPlaylistCount(text)?.let { n ->
            val call = JarvisCall(
                JarvisTool.CREATE_PLAYLIST,
                songs = JarvisSelector(source = "random", count = n.coerceIn(1, MAX_SONGS_PER_CALL), shuffle = true),
                name = JarvisStrings(lang)(Msg.PLAYLIST_NAME_RANDOM)
            )
            return JarvisPlan(null, listOf(call))
        }
        // "una playlist de 50 canciones" (con cantidad) tambien cuenta como pedir la tabla para elegir.
        val hasCount = RE_MK_COUNT.findAll(f).any { numOf(it.groupValues[1]) != null }
        val pick = RE_MK_PICK.containsMatchIn(f) || hasCount
        // "playlist de rock / de Queen para elegir": trae tema o artista -> que lo resuelva el modelo.
        // "playlist de cincuenta canciones" NO es un tema: despues del "de" hay un numero escrito con letras.
        val themed = RE_MK_THEMED.find(f)?.let { m -> numOf(f.substring(m.range.last + 1).trim().substringBefore(' ')) == null } ?: false

        if (pick && !RE_MK_RANDOM.containsMatchIn(f) && themed) return null
        if (!RE_MK_VERB.containsMatchIn(f) || !RE_MK_PLAYLIST.containsMatchIn(f) || !(RE_MK_RANDOM.containsMatchIn(f) || pick)) return null
        val given = RE_MK_SONGS.findAll(f).mapNotNull { numOf(it.groupValues[1]) }.firstOrNull()
        // "una tabla de mis canciones para elegirlas" (sin cantidad ni "aleatoria"): tabla con TODA la biblioteca y 0 marcadas.
        val browse = pick && given == null && !RE_MK_RANDOM.containsMatchIn(f)
        val perList = given ?: (if (pick) 50 else 20)
        val lists = RE_MK_LISTS.findAll(f).mapNotNull { numOf(it.groupValues[1]) }.firstOrNull() ?: 1
        val count = perList.coerceIn(1, MAX_SONGS_PER_CALL)
        val n = if (browse) 1 else lists.coerceIn(1, 4)
        val base = JarvisStrings(lang)(if (browse) Msg.PLAYLIST_NAME_PICKS else Msg.PLAYLIST_NAME_RANDOM)
        val calls = (1..n).map { i ->
            JarvisCall(
                JarvisTool.CREATE_PLAYLIST,
                songs = if (browse) JarvisSelector(source = "browse") else JarvisSelector(source = "random", count = count, shuffle = true),
                name = if (n == 1) base else "$base $i"
            )
        }
        return JarvisPlan(null, calls)
    }

    private val RE_MK_TOPIC = Regex("\\b(playlists?|listas?) (de|del|con|of|with|by|do|da|dos|das|com) (.+)")
    private val RE_MK_LEAD = Regex("^(canciones|cancion|temas|musica|songs|music|musicas|faixas|faixa)\\s+(de|del|of|by|do|da)\\s+")
    private val RE_MK_EDGE = Regex("^(de|del|con|of|with|by|para|for|do|da|com)\\s+|\\s+(de|del|con|of|with|by|para|for|do|da|com)$")
    private val RE_MK_TAIL = Regex("\\s+(songs|tracks|music|canciones|cancion|temas|musica|musicas|faixas|faixa)$")
    private val RE_MK_PICKTAIL = Regex("\\s+((para|pa|to)\\s+)?(elegir|escoger|seleccionar|pick|choose|escolher|selecionar)\\w*$")

    /**
     * Respaldo para "hazme una playlist de Ado / de rock": si el modelo contesta con charla en vez de create_playlist,
     * se arma aqui el pedido con el tema o artista dicho, para que SIEMPRE salga la tabla.
     */
    fun themedCreatePlaylist(text: String, lang: String): JarvisPlan? {
        val f = fold(text)
        if (f.isEmpty() || f.length > 160) return null
        if (!RE_MK_VERB.containsMatchIn(f) || !RE_MK_PLAYLIST.containsMatchIn(f)) return null
        val given = RE_MK_SONGS.findAll(f).mapNotNull { numOf(it.groupValues[1]) }.firstOrNull() ?: 30
        var topic = RE_MK_TOPIC.find(f)?.groupValues?.get(3) ?: return null
        // Solo se quita "30 canciones" / "treinta canciones" (numero + palabra); "Ado songs" conserva "Ado".
        topic = RE_MK_SONGS.replace(topic) { m -> if (numOf(m.groupValues[1]) != null) " " else m.value }.trim()
        topic = RE_MK_TAIL.replace(RE_MK_PICKTAIL.replace(topic, ""), "").trim()
        topic = RE_MK_EDGE.replace(RE_MK_LEAD.replace(topic, ""), "").trim().take(40)
        if (topic.isEmpty()) return null
        val name = topic.replaceFirstChar { it.uppercase() }

        val call = JarvisCall(
            JarvisTool.CREATE_PLAYLIST,
            songs = JarvisSelector(theme = topic, count = given.coerceIn(1, MAX_SONGS_PER_CALL), shuffle = true),
            name = name
        )
        return JarvisPlan(null, listOf(call))
    }

    // Muletillas que no cambian la orden: "oye Jarvis ..." al inicio y "... por favor" al final. Se quitan ANTES
    // de medir el largo, así el tope de 60 caracteres se aplica a la orden real y no a la cortesía.
    // (Con una orden larga el tope sigue protegiendo: RE_SLEEP / RE_VOL_SET usan containsMatchIn.)
    private val RE_LEAD = Regex("^(?:(?:oye|hey|ey|ei|ok|okay|hola|fala|e ai) )?(?:jarvis|yarvis)(?: |$)")
    private val RE_TAIL = Regex("(?: (?:por favor|porfa|porfavor|please|pls|pf|ahora|agora|now|jarvis|gracias|obrigado|obrigada|thanks|thank you))+$")

    /** Quita wake word inicial y cortesías finales de un texto ya normalizado con [fold]. */
    fun stripFiller(f: String): String = RE_TAIL.replace(RE_LEAD.replace(f, ""), "").trim()

    // "ecualizador pop", "pon el ecualizador en rock", "ecualizador estilo jazz", "equalizer to pop"...
    private val RE_EQ = Regex("^(?:(?:pon|pone|ponme|poner|activa|activar|usa|usar|cambia|cambiar|ajusta|ajustar|coloca|set|put|use|switch|change)\\s+)?(?:(?:el|o|the)\\s+)?(?:ecualizador|equalizador|equalizer|eq)(?:\\s+(?:en|a|de|con|para|to|on|in|em|no))?(?:\\s+(?:estilo|preset|modo|mode|style|perfil))?(?:\\s+(?:de|en))?\\s+(.{2,30})$")

    fun quickPlan(text: String): JarvisPlan? {
        JarvisIntl.quickCall(text)?.let { return JarvisPlan(null, listOf(it)) }   // zh, hi, ar
        val f = stripFiller(fold(text))
        if (f.isEmpty() || f.length > 60) return null
        val call: JarvisCall? = when {
            RE_EQ.matches(f) -> RE_EQ.find(f)?.groupValues?.getOrNull(1)?.trim()?.let { JarvisCall(JarvisTool.EQ_PRESET, name = it) }
            RE_PAUSE.matches(f) -> JarvisCall(JarvisTool.PAUSE)
            RE_RESUME.matches(f) -> JarvisCall(JarvisTool.RESUME)
            RE_NEXT.matches(f) -> JarvisCall(JarvisTool.NEXT)
            RE_PREV.matches(f) -> JarvisCall(JarvisTool.PREVIOUS)
            RE_SLEEP_OFF.containsMatchIn(f) -> JarvisCall(JarvisTool.CANCEL_SLEEP_TIMER)
            RE_SLEEP.containsMatchIn(f) -> RE_SLEEP.find(f)?.groupValues?.getOrNull(3)?.toIntOrNull()
                ?.let { JarvisCall(JarvisTool.SLEEP_TIMER, value = it) }
            RE_VOL_SET.containsMatchIn(f) -> RE_VOL_SET.find(f)?.groupValues?.getOrNull(3)?.toIntOrNull()
                ?.let { JarvisCall(JarvisTool.VOLUME, value = it) }
            RE_VOL_UP.matches(f) -> JarvisCall(JarvisTool.VOLUME, direction = "up")
            RE_VOL_DOWN.matches(f) -> JarvisCall(JarvisTool.VOLUME, direction = "down")
            else -> null
        }
        return call?.let { JarvisPlan(null, listOf(it)) }
    }

    // ---------- Parseo del plan que devuelve el modelo ----------
    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key, "").trim().ifEmpty { null }

    private fun JSONObject.intOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return when (val v = opt(key)) { is Number -> v.toInt(); is String -> v.trim().toIntOrNull(); else -> null }
    }

    private fun JSONObject.dblOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return when (val v = opt(key)) { is Number -> v.toDouble(); is String -> v.trim().toDoubleOrNull(); else -> null }
    }

    private fun JSONObject.flag(key: String): Boolean = when (val v = opt(key)) {
        is Boolean -> v
        is String -> v.equals("true", true)
        else -> false
    }

    private fun parseSelector(o: JSONObject) = JarvisSelector(
        query = o.str("query"), source = o.str("source")?.lowercase(), theme = o.str("theme"),
        genre = o.str("genre"), artist = o.str("artist"),
        yearFrom = o.intOrNull("year_from"), yearTo = o.intOrNull("year_to"),
        minMinutes = o.dblOrNull("min_minutes"), maxMinutes = o.dblOrNull("max_minutes"),
        count = o.intOrNull("count"), shuffle = o.flag("shuffle")
    )

    /** Devuelve null si la respuesta no es un JSON utilizable (entonces el chat sigue como siempre). */
    fun parsePlan(raw: String): JarvisPlan? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = try { JSONObject(raw.substring(start, end + 1)) } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); return null }
        val say = root.str("say")
        val arr = root.optJSONArray("actions")
        val calls = ArrayList<JarvisCall>()
        if (arr != null) {
            for (i in 0 until minOf(arr.length(), MAX_CALLS)) {
                val o = arr.optJSONObject(i) ?: continue
                calls += parseCall(o) ?: continue   // fuera de la lista blanca → se ignora
            }
        }
        return JarvisPlan(say, calls)
    }

    /** Una acción del JSON → [JarvisCall], o null si la herramienta no está en la lista blanca. Lo usa también la lista de frases. */
    fun parseCall(o: JSONObject): JarvisCall? {
        val tool = JarvisTool.fromId(o.str("tool")) ?: return null
        val selObj = o.optJSONObject("songs")
            ?: if (listOf("query", "source", "theme", "genre", "artist").any { o.has(it) }) o else null
        return JarvisCall(
            tool = tool, songs = selObj?.let { parseSelector(it) }, name = o.str("name"), playlist = o.str("playlist"),
            value = o.intOrNull("value"), direction = o.str("direction")?.lowercase(), shuffle = o.flag("shuffle"),
            args = JarvisPhoneSpec.parseArgs(tool) { k -> o.str(k) ?: o.intOrNull(k)?.toString() }
        )
    }

    /** Inverso de [parseCall] para lo que la lista de frases puede guardar (sin selectores de canciones). */
    fun callToJson(c: JarvisCall): JSONObject = JSONObject().apply {
        put("tool", c.tool.id)
        c.name?.let { put("name", it) }
        c.playlist?.let { put("playlist", it) }
        c.value?.let { put("value", it) }
        c.direction?.let { put("direction", it) }
        if (c.shuffle) put("shuffle", true)
        c.args.forEach { (k, v) -> put(k, v) }
    }

    // ---------- Confirmaciones ----------
    fun confirmQuestion(steps: List<JarvisStep>, lang: String): String? {
        val str = JarvisStrings(lang)
        val parts = ArrayList<String>()
        val phone = ArrayList<String>()
        val en = lang == "en"
        val pt = lang == "pt"
        for (s in steps) {
            if (s.problem != null || s.ask != null) continue
            if (JarvisPhoneSpec.needsConfirmation(s.call)) {
                val who = s.label ?: s.call.args["contact"] ?: s.call.args["number"] ?: "?"
                phone += when (s.call.tool) {
                    JarvisTool.CALL -> JarvisLang.pick(lang, "llamar a $who", "call $who", "ligar para $who", "给 $who 打电话", "$who को कॉल करना", "الاتصال بـ $who")
                    JarvisTool.SEND_SMS -> { val t = s.call.args["text"].orEmpty().take(120)
                        JarvisLang.pick(lang, "mandar un SMS a $who: «$t»", "text $who: «$t»", "mandar um SMS para $who: «$t»", "给 $who 发短信：“$t”", "$who को SMS भेजना: «$t»", "إرسال رسالة إلى $who: «$t»") }
                    else -> JarvisLang.pick(lang, "tocar la pantalla en (${s.call.args["x"]}, ${s.call.args["y"]})", "tap the screen at (${s.call.args["x"]}, ${s.call.args["y"]})", "tocar na tela em (${s.call.args["x"]}, ${s.call.args["y"]})", "点击屏幕 (${s.call.args["x"]}, ${s.call.args["y"]})", "स्क्रीन पर (${s.call.args["x"]}, ${s.call.args["y"]}) टैप करना", "النقر على الشاشة عند (${s.call.args["x"]}, ${s.call.args["y"]})")
                }
                continue
            }
            val n = s.songs.size
            when (s.call.tool) {
                JarvisTool.UNFAVORITE -> if (n >= 3) parts += str(Msg.CONFIRM_UNFAV, n)
                JarvisTool.REMOVE_FROM_PLAYLIST -> if (n >= 3)
                    parts += str(Msg.CONFIRM_REMOVE, n, s.label)
                JarvisTool.FAVORITE -> if (n >= 15) parts += str(Msg.CONFIRM_FAV, n)
                else -> {}
            }
        }
        if (parts.isEmpty() && phone.isEmpty()) return null
        if (parts.isEmpty()) {
            val l = phone.joinToString(", ")
            return JarvisLang.pick(lang, "Voy a $l. ¿Lo hago?", "I'm about to $l. Shall I go ahead?", "Vou $l. Posso fazer?", "我将要$l。要执行吗？", "मैं यह करने वाला हूँ: $l। क्या करूँ?", "سأقوم بـ: $l. هل أتابع؟")
        }
        val list = (parts + phone).joinToString(", ")
        return str(Msg.CONFIRM_WRAP, list)
    }

    // ---------- Resolver contra la biblioteca real ----------
    private class NamedList(val name: String, val ids: List<Long>, val editableId: String?)

    private fun findList(ctx: Context, query: String?): NamedList? {
        val q = fold(query ?: return null)
        if (q.isEmpty()) return null
        val regular = PlaylistRepository(ctx).getAllPlaylists()
        regular.firstOrNull { fold(it.name) == q }?.let { return NamedList(it.name, it.songIds, if (it.isDefault) null else it.id) }
        if (q.contains("favorit")) return NamedList("Favoritos", FavoritesRepository(ctx).getAllFavoriteIds().toList(), null)
        val most = buildMostPlayedPlaylist(ctx)
        if (fold(most.name) == q || q.contains("sonado") || q.contains("most played") || q.contains("mas escuchad") || q.contains("mais tocad") || q.contains("mais ouvid"))
            return NamedList(most.name, most.songIds, null)
        val never = buildNeverPlayedPlaylist(ctx)
        if (fold(never.name) == q || q.contains("descubrir") || q.contains("discover") || q.contains("never played") || q.contains("descobrir") || q.contains("nunca ouvid"))
            return NamedList(never.name, never.songIds, null)
        regular.firstOrNull { val n = fold(it.name); n.isNotEmpty() && (n.contains(q) || q.contains(n)) }
            ?.let { return NamedList(it.name, it.songIds, if (it.isDefault) null else it.id) }
        return null
    }

    private class Resolution(val songs: List<Song>, val candidates: List<Song> = emptyList(), val notFound: List<String> = emptyList())

    private fun resolveSongs(
        sel: JarvisSelector?, library: List<Song>, stats: Map<Long, SongStat>, favIds: Set<Long>,
        nowId: Long?, context: NamedList?, defaultCount: Int
    ): Resolution {
        if (sel == null) return Resolution(emptyList())
        val cap = (sel.count ?: defaultCount).coerceIn(1, MAX_SONGS_PER_CALL)
        val listMode = sel.source != null || sel.theme != null || sel.genre != null || sel.artist != null ||
            sel.yearFrom != null || sel.yearTo != null || sel.minMinutes != null || sel.maxMinutes != null

        // Título(s) concreto(s)
        if (!listMode && !sel.query.isNullOrBlank()) {
            val q: String = requireNotNull(sel.query) { "sel.query es null" }
            AiLibraryContext.findSong(q, library)?.let { return Resolution(listOf(it)) }
            val r = AiCommands.resolveSongs(q, library)
            if (r.songs.isNotEmpty()) return Resolution(r.songs.take(cap), notFound = r.notFound)
            return Resolution(emptyList(), candidates = AiLibraryContext.matchTheme(q, library).take(5), notFound = listOf(q))
        }

        val now = System.currentTimeMillis()
        var base: List<Song> = when (sel.source) {
            "most_played" -> stats.entries.filter { it.value.playCount > 0 }
                .sortedByDescending { it.value.playCount }.mapNotNull { e -> library.firstOrNull { it.id == e.key } }
            "never_played" -> library.filter { (stats[it.id]?.playCount ?: 0) == 0 }.sortedByDescending { it.dateAdded }
            "forgotten" -> library.filter {
                val st = stats[it.id]
                st != null && st.playCount > 0 && st.lastPlayedAt > 0 && now - st.lastPlayedAt > FORGOTTEN_DAYS * 86_400_000L
            }.sortedBy { stats[it.id]?.lastPlayedAt ?: 0L }
            "favorites" -> library.filter { it.id in favIds }
            "now_playing" -> library.filter { it.id == nowId }
            "playlist" -> context?.let { c -> library.filter { it.id in c.ids } } ?: emptyList()
            "random", "all" -> library
            else -> if (!sel.theme.isNullOrBlank()) AiLibraryContext.matchTheme(sel.theme, library) else library
        }
        // Un tema además de otra fuente: se usa para afinar
        if (sel.source != null && !sel.theme.isNullOrBlank()) {
            val themed = AiLibraryContext.matchTheme(sel.theme, base).toSet()
            if (themed.isNotEmpty()) base = base.filter { it in themed }
        }
        sel.genre?.let { g -> val n = fold(g); base = base.filter { fold(it.genre ?: "").contains(n) } }
        sel.artist?.let { a -> val n = fold(a); base = base.filter { fold(it.artist).contains(n) } }
        sel.yearFrom?.let { y -> base = base.filter { (it.year ?: 0) >= y } }
        sel.yearTo?.let { y -> base = base.filter { val v = it.year ?: 0; v in 1..y } }
        sel.minMinutes?.let { m -> base = base.filter { it.duration >= (m * 60_000).toLong() } }
        sel.maxMinutes?.let { m -> base = base.filter { it.duration in 1..(m * 60_000).toLong() } }
        if (sel.shuffle || sel.source == "random") base = base.shuffled()
        return Resolution(base.take(cap))
    }

    // ---------- Preparar y ejecutar ----------
    suspend fun prepare(ctx: Context, lang: String, calls: List<JarvisCall>, nowId: Long?): List<JarvisStep> =
        withContext(Dispatchers.Default) {
            val str = JarvisStrings(lang)
            val library = SongLibraryHolder.songs
            val stats = StatsRepository(ctx).getAllStats()
            val favIds = FavoritesRepository(ctx).getAllFavoriteIds()
            val steps = ArrayList<JarvisStep>()

            fun missing(what: String?) = str(Msg.NOT_FOUND, what ?: "?")

            for (c in calls) {
                when (c.tool) {
                    JarvisTool.PLAY_SONG, JarvisTool.QUEUE_NEXT, JarvisTool.QUEUE_ADD, JarvisTool.FAVORITE, JarvisTool.UNFAVORITE,
                    JarvisTool.PLAY_SELECTION -> {
                        val sel = c.songs ?: c.name?.let { JarvisSelector(query = it) }
                        val r = resolveSongs(sel, library, stats, favIds, nowId, null, if (c.tool == JarvisTool.PLAY_SELECTION) 30 else 10)
                        if (r.songs.isEmpty()) {
                            val q = sel?.query ?: sel?.theme ?: c.name
                            val msg = if (r.candidates.isNotEmpty())
                                str(Msg.NOT_EXACT, q)
                            else if (sel?.source != null) str(Msg.NO_SONGS_FOR_THAT)
                            else missing(q)
                            steps += JarvisStep(c, candidates = r.candidates, problem = msg)
                        } else {
                            val songs = if (c.tool == JarvisTool.PLAY_SONG && r.songs.size == 1) {
                                val s = r.songs[0]   // suena la canción y luego otras del mismo artista
                                listOf(s) + library.filter { it.id != s.id && it.artist == s.artist }.shuffled().take(25)
                            } else r.songs
                            steps += JarvisStep(c, songs = songs)
                        }
                    }
                    JarvisTool.PLAY_ARTIST -> {
                        val q = c.name ?: c.songs?.artist ?: c.songs?.query
                        val artist = q?.let { AiLibraryContext.findArtist(it, library) }
                        val songs = if (artist == null) emptyList() else library.filter { it.artist == artist }
                            .let { if (c.shuffle || c.songs?.shuffle == true) it.shuffled() else it }
                        steps += if (songs.isEmpty()) JarvisStep(c, problem = missing(q)) else JarvisStep(c, songs = songs, label = artist)
                    }
                    JarvisTool.PLAY_ALBUM -> {
                        val q = c.name ?: c.songs?.query
                        val n = fold(q ?: "")
                        val hits = if (n.isEmpty()) emptyList() else library.filter { fold(it.album).let { a -> a.isNotEmpty() && (a == n || a.contains(n)) } }
                        val best = hits.groupingBy { it.album }.eachCount().maxByOrNull { it.value }?.key
                        val songs = hits.filter { it.album == best }
                        steps += if (songs.isEmpty()) JarvisStep(c, problem = missing(q)) else JarvisStep(c, songs = songs, label = best)
                    }
                    JarvisTool.PLAY_GENRE -> {
                        val q = c.name ?: c.songs?.genre
                        val n = fold(q ?: "")
                        val songs = if (n.isEmpty()) emptyList() else library.filter { fold(it.genre ?: "").contains(n) }
                            .let { if (c.shuffle || c.songs?.shuffle == true) it.shuffled() else it }
                        steps += if (songs.isEmpty()) JarvisStep(c, problem = missing(q)) else JarvisStep(c, songs = songs, label = q)
                    }
                    JarvisTool.PLAY_ANY -> {
                        // Entre las 10 más escuchadas (según las estadísticas) se elige una al azar: no siempre suena la misma.
                        // Sin estadísticas todavía, cualquier canción de la biblioteca. Después siguen las otras más escuchadas.
                        val byId = library.associateBy { it.id }
                        val top = stats.entries.filter { it.value.playCount > 0 }.sortedByDescending { it.value.playCount }
                            .mapNotNull { byId[it.key] }.take(10)
                        val pick = (if (top.isNotEmpty()) top else library).randomOrNull()
                        steps += if (pick == null) JarvisStep(c, problem = str(Msg.NOTHING_TO_PLAY))
                        else JarvisStep(c, songs = listOf(pick) + top.filter { it.id != pick.id }.shuffled())
                    }
                    JarvisTool.PLAY_PLAYLIST -> {
                        val q = c.name ?: c.playlist
                        val list = findList(ctx, q)
                        val songs = list?.ids?.mapNotNull { id -> library.firstOrNull { it.id == id } } ?: emptyList()
                        val shuffled = if (c.shuffle || c.songs?.shuffle == true) songs.shuffled() else songs
                        steps += if (list == null) JarvisStep(c, problem = str(Msg.NO_PLAYLIST_NAMED, q))
                        else if (shuffled.isEmpty()) JarvisStep(c, problem = str(Msg.PLAYLIST_EMPTY, list.name))
                        else JarvisStep(c, songs = shuffled, label = list.name)
                    }
                    JarvisTool.CREATE_PLAYLIST -> {
                        val browse = c.songs?.source == "browse"
                        val r = if (browse) Resolution(emptyList()) else resolveSongs(c.songs, library, stats, favIds, nowId, null, 20)

                        val name = c.name ?: c.songs?.theme ?: "MusicFlame"
                        // La tabla siempre muestra TODA la biblioteca: lo pedido va marcado y el resto sin marcar.
                        val pickedIds = r.songs.map { it.id }.toHashSet()
                        val rest = library.filter { it.id !in pickedIds }.sortedBy { it.title.lowercase() }
                        steps += if (browse && rest.isNotEmpty()) {
                            JarvisStep(c, songs = emptyList(), extra = rest, label = name)
                        } else if (r.songs.isEmpty()) {
                            val candIds = r.candidates.map { it.id }.toHashSet()
                            val all = r.candidates + rest.filter { it.id !in candIds }
                            JarvisStep(c, candidates = all, label = name, problem = str(Msg.NO_SONGS_TO_BUILD, name))
                        } else JarvisStep(c, songs = r.songs, extra = rest, label = name)
                    }
                    JarvisTool.ADD_TO_PLAYLIST, JarvisTool.REMOVE_FROM_PLAYLIST -> {
                        val list = findList(ctx, c.playlist ?: c.name)
                        if (list == null || list.editableId == null) {
                            steps += JarvisStep(c, problem = if (list == null)
                                str(Msg.NO_PLAYLIST_NAMED, c.playlist ?: c.name)
                            else str(Msg.PLAYLIST_NOT_EDITABLE, list.name))
                        } else {
                            val r = resolveSongs(c.songs, library, stats, favIds, nowId, list, 10)
                            val songs = if (c.tool == JarvisTool.REMOVE_FROM_PLAYLIST) r.songs.filter { it.id in list.ids } else r.songs
                            steps += if (songs.isEmpty()) JarvisStep(c, candidates = r.candidates, problem = missing(c.songs?.query ?: c.songs?.theme))
                            else JarvisStep(c, songs = songs, label = list.name, playlistId = list.editableId)
                        }
                    }
                    JarvisTool.RENAME_PLAYLIST -> {
                        val list = findList(ctx, c.playlist)
                        val newName = c.name?.trim()?.take(40)
                        steps += if (list == null) JarvisStep(c, problem = str(Msg.NO_PLAYLIST_NAMED, c.playlist))
                        else if (list.editableId == null) JarvisStep(c, problem = str(Msg.PLAYLIST_NOT_RENAMEABLE, list.name))
                        else if (newName.isNullOrBlank()) JarvisStep(c, problem = str(Msg.ASK_NEW_NAME))
                        else JarvisStep(c, label = newName, playlistId = list.editableId)
                    }
                    JarvisTool.EQ_PRESET -> {
                        android.util.Log.d("JarvisEQ", "intención eq_preset detectada, preset pedido=\"${c.name}\"")
                        val name = com.music.musicflame.audio.EqVoice.findPreset(ctx, c.name)
                        steps += if (name == null) JarvisStep(c, problem = str(Msg.EQ_PRESET_UNKNOWN, c.name))
                        else JarvisStep(c, label = name)
                    }
                    JarvisTool.EQ_BAND -> {
                        val ok = com.music.musicflame.audio.EqVoice.BAND_IDS.contains(c.name?.trim()?.lowercase())
                        steps += if (ok) JarvisStep(c) else JarvisStep(c, problem = str(Msg.EQ_BAND_ASK))
                    }
                    JarvisTool.SONG_TITLE, JarvisTool.SONG_COVER -> {
                        // La canción objetivo es la que dijo el usuario o, si no dijo ninguna, la que suena.
                        val sel = c.songs ?: JarvisSelector(source = "now_playing")
                        val r = resolveSongs(sel, library, stats, favIds, nowId, null, 1)
                        val target = r.songs.firstOrNull()
                        if (target == null) {
                            steps += JarvisStep(c, problem = if (sel.source == "now_playing") str(Msg.NOTHING_NOW_PLAYING) else missing(sel.query))
                        } else if (c.tool == JarvisTool.SONG_COVER && c.direction != "reset") {
                            // songs = [canción a cambiar, canción de la que se copia la carátula]
                            val src = c.name?.let { AiLibraryContext.findSong(it, library) }
                            steps += if (src == null) JarvisStep(c, problem = missing(c.name))
                            else JarvisStep(c, songs = listOf(target, src))
                        } else if (c.tool == JarvisTool.SONG_TITLE && c.direction != "reset" && c.name.isNullOrBlank()) {
                            steps += JarvisStep(c, problem = str(Msg.ASK_NEW_TITLE))
                        } else steps += JarvisStep(c, songs = listOf(target), label = c.name?.trim()?.take(80))
                    }
                    JarvisTool.OPEN_APP, JarvisTool.FLASHLIGHT, JarvisTool.SET_ALARM, JarvisTool.SET_TIMER, JarvisTool.CALL, JarvisTool.SEND_SMS,
                    JarvisTool.OPEN_SETTINGS, JarvisTool.BRIGHTNESS, JarvisTool.SCREEN_TIMEOUT, JarvisTool.DND,
                    JarvisTool.BACK, JarvisTool.HOME, JarvisTool.RECENTS, JarvisTool.NOTIFICATIONS, JarvisTool.QUICK_SETTINGS,
                    JarvisTool.SCROLL, JarvisTool.TAP, JarvisTool.SCREENSHOT -> steps += JarvisPhone.prepare(ctx, lang, c)
                    else -> steps += JarvisStep(c)   // controles del reproductor: no necesitan canciones
                }
            }
            steps
        }

    /** Estado mutable compartido por los ejecutores de cada herramienta durante un execute(). */
    private class ExecState(
        val ctx: Context,
        val lang: String,
        val player: MusicPlayerManager?,
        val play: (Song, List<Song>) -> Unit
    ) {
        /** Textos en el idioma activo: `st.s(Msg.X, args...)`. */
        private val strings = JarvisStrings(lang)
        fun s(msg: Msg, vararg args: Any?): String = strings(msg, *args)

        val lines = ArrayList<String>()
        val failed = ArrayList<String>()
        val ids = LinkedHashSet<Long>()
        var plChanged = false

        /** Devuelve el reproductor o deja el aviso de error y devuelve null. */
        fun playerOrNotice(): MusicPlayerManager? {
            if (player == null) lines += s(Msg.NO_PLAYER)
            return player
        }
    }

    suspend fun execute(
        ctx: Context, lang: String, steps: List<JarvisStep>,
        player: MusicPlayerManager?, play: (Song, List<Song>) -> Unit
    ): JarvisOutcome {
        val st = ExecState(ctx, lang, player, play)
        for (s in steps) {
            if (s.problem != null) {
                st.lines += s.problem; st.ids += s.candidates.map { it.id }
                if (JarvisPhoneSpec.PHONE_TOOLS.contains(s.call.tool)) st.failed += s.problem
                continue
            }
            if (s.ask != null && s.target == null && JarvisPhoneSpec.PHONE_TOOLS.contains(s.call.tool)) {
                st.lines += s.ask; st.failed += s.ask; continue   // sin elegir cuál, no se ejecuta
            }
            try {
                dispatch(st, s)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                st.lines += st.s(Msg.ACTION_FAILED, e.javaClass.simpleName)
            }
        }
        return JarvisOutcome(st.lines, st.ids.toList(), st.plChanged, st.failed)
    }

    private suspend fun dispatch(st: ExecState, s: JarvisStep) {
        when (s.call.tool) {
            JarvisTool.PLAY_SONG, JarvisTool.PLAY_ARTIST, JarvisTool.PLAY_ALBUM, JarvisTool.PLAY_GENRE,
            JarvisTool.PLAY_PLAYLIST, JarvisTool.PLAY_SELECTION, JarvisTool.PLAY_ANY -> executePlay(st, s)
            JarvisTool.QUEUE_NEXT, JarvisTool.QUEUE_ADD -> executeQueue(st, s)
            JarvisTool.FAVORITE, JarvisTool.UNFAVORITE -> executeFavorite(st, s)
            JarvisTool.CREATE_PLAYLIST -> executeCreatePlaylist(st, s)
            JarvisTool.ADD_TO_PLAYLIST -> executeAddToPlaylist(st, s)
            JarvisTool.REMOVE_FROM_PLAYLIST -> executeRemoveFromPlaylist(st, s)
            JarvisTool.RENAME_PLAYLIST -> executeRenamePlaylist(st, s)
            JarvisTool.PAUSE, JarvisTool.RESUME, JarvisTool.NEXT, JarvisTool.PREVIOUS,
            JarvisTool.SLEEP_TIMER, JarvisTool.CANCEL_SLEEP_TIMER -> executeTransport(st, s)
            JarvisTool.REPEAT, JarvisTool.SHUFFLE_MODE -> executeCycleMode(st, s)
            JarvisTool.EQ_PRESET -> executeEqPreset(st, s)
            JarvisTool.EQ_BAND -> executeEqBand(st, s)
            JarvisTool.SONG_TITLE -> executeSongTitle(st, s)
            JarvisTool.SONG_COVER -> executeSongCover(st, s)
            JarvisTool.TOGETHER_CREATE, JarvisTool.TOGETHER_INVITE -> { /* los resuelve la pantalla de voz */ }
            JarvisTool.VOLUME -> executeVolume(st, s)
            JarvisTool.OPEN_APP, JarvisTool.FLASHLIGHT, JarvisTool.SET_ALARM, JarvisTool.SET_TIMER, JarvisTool.CALL, JarvisTool.SEND_SMS,
            JarvisTool.OPEN_SETTINGS, JarvisTool.BRIGHTNESS, JarvisTool.SCREEN_TIMEOUT, JarvisTool.DND,
            JarvisTool.BACK, JarvisTool.HOME, JarvisTool.RECENTS, JarvisTool.NOTIFICATIONS, JarvisTool.QUICK_SETTINGS,
            JarvisTool.SCROLL, JarvisTool.TAP, JarvisTool.SCREENSHOT -> executePhone(st, s)
        }
    }

    /** Herramientas de teléfono: el código vive en [JarvisPhone]; lo que falle va a [JarvisOutcome.failed]. */
    private suspend fun executePhone(st: ExecState, s: JarvisStep) {
        val r = JarvisPhone.execute(st.ctx, st.lang, s)
        st.lines += r.line
        if (!r.ok) st.failed += r.line
    }

    private suspend fun executePlay(st: ExecState, s: JarvisStep) {
        val first = s.songs.firstOrNull()
        if (first == null) { st.lines += st.s(Msg.NOTHING_TO_PLAY); return }
        withContext(Dispatchers.Main) { st.play(first, s.songs) }
        st.lines += if (s.call.tool == JarvisTool.PLAY_SONG || s.call.tool == JarvisTool.PLAY_ANY) st.s(Msg.PLAYING_SONG, first.title, first.artist)
        else st.s(Msg.PLAYING_SELECTION, s.label ?: st.s(Msg.YOUR_SELECTION), s.songs.size)
    }

    private suspend fun executeQueue(st: ExecState, s: JarvisStep) {
        val p = st.playerOrNotice() ?: return
        val idle = p.currentSong.value == null
        val isNext = s.call.tool == JarvisTool.QUEUE_NEXT
        withContext(Dispatchers.Main) {
            if (idle) st.play(s.songs.first(), s.songs)
            else if (isNext) p.playNext(s.songs) else p.addToQueue(s.songs)
        }
        val what = if (s.songs.size == 1) "«${s.songs[0].title}»" else st.s(Msg.SONGS_COUNT, s.songs.size)
        st.lines += when {
            idle -> st.s(Msg.QUEUE_STARTED, what)
            isNext -> st.s(Msg.QUEUE_NEXT, what)
            else -> st.s(Msg.QUEUE_ADDED, what)
        }
    }

    private suspend fun executeFavorite(st: ExecState, s: JarvisStep) = withContext(Dispatchers.IO) {
        val repo = FavoritesRepository(st.ctx)
        val add = s.call.tool == JarvisTool.FAVORITE
        var changed = 0
        for (song in s.songs) {
            if (repo.isFavorite(song.id) != add) { if (add) repo.addFavorite(song.id) else repo.removeFavorite(song.id); changed++ }
        }
        val same = s.songs.size - changed
        val tail = if (same > 0) st.s(Msg.FAV_TAIL, same) else ""
        st.lines += st.s(if (add) Msg.FAV_ADDED else Msg.FAV_REMOVED, changed, tail)
        if (s.songs.size <= 5) st.ids += s.songs.map { it.id }
        Unit
    }

    private suspend fun executeCreatePlaylist(st: ExecState, s: JarvisStep) = withContext(Dispatchers.IO) {
        val created = PlaylistRepository(st.ctx).createPlaylistWithSongs(s.label ?: "MusicFlame", s.songs.map { it.id })
        st.plChanged = true
        st.lines += st.s(Msg.PLAYLIST_CREATED, created.name, created.songIds.size)
        st.ids += s.songs.take(8).map { it.id }
    }

    private suspend fun executeAddToPlaylist(st: ExecState, s: JarvisStep) = withContext(Dispatchers.IO) {
        val repo = PlaylistRepository(st.ctx)
        s.songs.forEach { repo.addSongToPlaylist(requireNotNull(s.playlistId) { "s.playlistId es null" }, it.id) }
        st.plChanged = true
        st.lines += st.s(Msg.PLAYLIST_ADDED, s.songs.size, s.label)
    }

    private suspend fun executeRemoveFromPlaylist(st: ExecState, s: JarvisStep) = withContext(Dispatchers.IO) {
        PlaylistRepository(st.ctx).removeSongsFromPlaylist(requireNotNull(s.playlistId) { "s.playlistId es null" }, s.songs.map { it.id }.toSet())
        st.plChanged = true
        st.lines += st.s(Msg.PLAYLIST_REMOVED, s.songs.size, s.label)
    }

    private suspend fun executeRenamePlaylist(st: ExecState, s: JarvisStep) = withContext(Dispatchers.IO) {
        PlaylistRepository(st.ctx).renamePlaylist(requireNotNull(s.playlistId) { "s.playlistId es null" }, requireNotNull(s.label) { "s.label es null" })
        st.plChanged = true
        st.lines += st.s(Msg.PLAYLIST_RENAMED, s.label)
    }

    private suspend fun executeTransport(st: ExecState, s: JarvisStep) {
        val p = st.playerOrNotice() ?: return
        withContext(Dispatchers.Main) {
            when (s.call.tool) {
                JarvisTool.PAUSE -> { p.pause(); st.lines += st.s(Msg.PAUSED) }
                JarvisTool.RESUME -> {
                    if (p.currentSong.value == null) st.lines += st.s(Msg.NOTHING_LOADED)
                    else {
                        if (!p.isPlayingState.value) p.togglePlayPause()
                        st.lines += st.s(Msg.PLAYING)
                    }
                }
                JarvisTool.NEXT -> { p.skipNext(); st.lines += st.s(Msg.NEXT_SONG) }
                JarvisTool.PREVIOUS -> { p.skipPrevious(); st.lines += st.s(Msg.PREV_SONG) }
                JarvisTool.SLEEP_TIMER -> {
                    val m = (s.call.value ?: 0).coerceIn(1, 600)
                    p.startSleepTimer(m)
                    st.lines += st.s(Msg.SLEEP_SET, m)
                }
                else -> { p.cancelSleepTimer(); st.lines += st.s(Msg.SLEEP_CANCELLED) }
            }
            Unit
        }
    }

    private suspend fun executeCycleMode(st: ExecState, s: JarvisStep) {
        val p = st.playerOrNotice() ?: return
        withContext(Dispatchers.Main) {
            val cur = p.cycleMode.value
            var shuffle = cur == PlaybackCycle.SHUFFLE || cur == PlaybackCycle.SHUFFLE_REPEAT_ALL
            var rep = when (cur) {
                PlaybackCycle.REPEAT_ALL, PlaybackCycle.SHUFFLE_REPEAT_ALL -> "all"
                PlaybackCycle.REPEAT_ONE -> "one"
                else -> "off"
            }
            if (s.call.tool == JarvisTool.SHUFFLE_MODE) shuffle = s.call.direction != "off"
            else rep = when (s.call.direction) { "one" -> "one"; "off" -> "off"; else -> "all" }
            val target = when {
                rep == "one" -> PlaybackCycle.REPEAT_ONE
                rep == "all" && shuffle -> PlaybackCycle.SHUFFLE_REPEAT_ALL
                rep == "all" -> PlaybackCycle.REPEAT_ALL
                shuffle -> PlaybackCycle.SHUFFLE
                else -> PlaybackCycle.NORMAL
            }
            p.setCycleMode(target)
            st.lines += st.s(
                if (s.call.tool == JarvisTool.SHUFFLE_MODE) { if (shuffle) Msg.SHUFFLE_ON else Msg.SHUFFLE_OFF }
                else when (rep) { "one" -> Msg.REPEAT_ONE; "all" -> Msg.REPEAT_ALL; else -> Msg.REPEAT_OFF }
            )
        }
    }

    private fun executeEqPreset(st: ExecState, s: JarvisStep) {
        val r = com.music.musicflame.audio.EqVoice.applyPreset(st.ctx, s.label)
        android.util.Log.d("JarvisEQ", "executeEqPreset: preset=\"${s.label}\" resultado=${r?.let { "OK ${it.name} (${if (it.pro) "EQ PRO 10 bandas" else "Studio Pro EQ 5 bandas"})" } ?: "FALLÓ"}")
        if (r == null) {   // nunca en silencio: se dice el motivo
            val line = st.s(Msg.EQ_PRESET_UNKNOWN, s.label?.let { JarvisIntl.presetLabel(st.lang, it) })
            st.lines += line; st.failed += line
            return
        }
        st.lines += st.s(if (r.pro) Msg.EQ_PRESET_SET_PRO else Msg.EQ_PRESET_SET, JarvisIntl.presetLabel(st.lang, r.name))
    }

    private fun executeEqBand(st: ExecState, s: JarvisStep) {
        val up = s.call.direction != "down"
        val idx = com.music.musicflame.audio.EqVoice.nudgeBand(st.ctx, s.call.name, up)
        if (idx == null) {
            val line = st.s(Msg.EQ_BAND_ASK)
            st.lines += line; st.failed += line
            return
        }
        st.lines += st.s(if (up) Msg.EQ_BAND_UP else Msg.EQ_BAND_DOWN, JarvisIntl.bandLabel(st.lang, s.call.name))
    }

    private suspend fun executeSongTitle(st: ExecState, s: JarvisStep) = withContext(Dispatchers.IO) {
        val song = s.songs[0]
        val repo = SongCustomizationRepository(st.ctx)
        if (s.call.direction == "reset") {
            repo.setCustomization(song.id, clearTitle = true)
            st.lines += st.s(Msg.TITLE_RESTORED, song.title)
        } else {
            repo.setCustomization(song.id, title = s.label)
            st.lines += st.s(Msg.TITLE_RENAMED, song.title, s.label)
        }
        Unit
    }

    private suspend fun executeSongCover(st: ExecState, s: JarvisStep) = withContext(Dispatchers.IO) {
        val song = s.songs[0]
        val repo = SongCustomizationRepository(st.ctx)
        val srcCover = s.songs.getOrNull(1)?.albumArtUri
        if (s.call.direction == "reset") {
            repo.setCustomization(song.id, clearCover = true)
            st.lines += st.s(Msg.COVER_RESTORED, song.title)
        } else if (srcCover.isNullOrBlank()) {
            st.lines += st.s(Msg.COVER_NONE, s.songs[1].title)
        } else {
            repo.setCustomization(song.id, coverUri = srcCover)
            st.lines += st.s(Msg.COVER_COPIED, song.title, s.songs[1].title)
        }
        Unit
    }

    private fun executeVolume(st: ExecState, s: JarvisStep) {
        val am = st.ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val target = when {
            s.call.value != null -> (max * s.call.value.coerceIn(0, 100) / 100f).toInt()
            s.call.direction == "down" -> cur - (max / 8).coerceAtLeast(1)
            else -> cur + (max / 8).coerceAtLeast(1)
        }.coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        st.lines += st.s(Msg.VOLUME_AT, target * 100 / max)
    }
}
