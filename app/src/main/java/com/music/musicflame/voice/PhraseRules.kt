package com.music.musicflame.voice

import com.music.musicflame.data.JarvisBrain
import com.music.musicflame.data.JarvisCall
import com.music.musicflame.data.JarvisPhoneSpec
import com.music.musicflame.data.JarvisTool
import org.json.JSONArray
import org.json.JSONObject

/** Una frase de la lista blanca: al oírla (casi) igual, Jarvis ejecuta [calls] sin pasar por el modelo. */
class PhraseEntry(val id: String, val phrase: String, val calls: List<JarvisCall>)

/** Las dos listas del panel de Ajustes > IA. La negra tiene prioridad sobre la blanca. */
class PhraseRules(val whitelist: List<PhraseEntry> = emptyList(), val blacklist: List<String> = emptyList()) {
    companion object { val EMPTY = PhraseRules() }
}

sealed class PhraseMatch {
    /** Ninguna regla aplica: sigue el flujo normal (VoiceBrain.decide). */
    object None : PhraseMatch()
    /** Lista negra: se descarta lo oído sin responder ni ejecutar nada. */
    object Ignore : PhraseMatch()
    /** Lista blanca: se ejecuta directo con el mismo ejecutor y las mismas validaciones que las del modelo. */
    class Run(val entry: PhraseEntry) : PhraseMatch()
}

/** Herramientas y parámetros entre los que se puede elegir al crear una frase de la lista blanca. */
enum class FieldKind { TEXT, NUMBER, CHOICE }

class PhraseField(val key: String, val kind: FieldKind, val choices: List<String> = emptyList(), val min: Int = 0, val max: Int = 0)

class PhraseTool(val tool: JarvisTool, val fields: List<PhraseField> = emptyList())

object PhraseCatalog {
    private fun text(k: String) = PhraseField(k, FieldKind.TEXT)
    private fun num(k: String, lo: Int, hi: Int) = PhraseField(k, FieldKind.NUMBER, min = lo, max = hi)
    private fun pick(k: String, vararg c: String) = PhraseField(k, FieldKind.CHOICE, choices = c.toList())

    /** Solo herramientas cuyos parámetros se pueden escribir a mano (las que necesitan elegir canciones no están). */
    val tools: List<PhraseTool> = listOf(
        PhraseTool(JarvisTool.PAUSE), PhraseTool(JarvisTool.RESUME), PhraseTool(JarvisTool.NEXT), PhraseTool(JarvisTool.PREVIOUS),
        PhraseTool(JarvisTool.VOLUME, listOf(num("value", 0, 100), pick("direction", "up", "down"))),
        PhraseTool(JarvisTool.PLAY_PLAYLIST, listOf(text("name"))),
        PhraseTool(JarvisTool.PLAY_ARTIST, listOf(text("name"))),
        PhraseTool(JarvisTool.PLAY_SONG, listOf(text("name"))),
        PhraseTool(JarvisTool.SHUFFLE_MODE, listOf(pick("direction", "on", "off"))),
        PhraseTool(JarvisTool.REPEAT, listOf(pick("direction", "off", "all", "one"))),
        PhraseTool(JarvisTool.SLEEP_TIMER, listOf(num("value", 1, 600))),
        PhraseTool(JarvisTool.EQ_PRESET),   // sin campos: al ejecutarla, Jarvis ofrece los presets que existen
        PhraseTool(JarvisTool.OPEN_APP, listOf(text("name"))),
        PhraseTool(JarvisTool.FLASHLIGHT, listOf(pick("state", "on", "off", "toggle"))),
        PhraseTool(JarvisTool.SET_ALARM, listOf(num("hour", 0, 23), num("minute", 0, 59), text("label"))),
        PhraseTool(JarvisTool.SET_TIMER, listOf(num("seconds", 1, 86_400), text("label"))),
        PhraseTool(JarvisTool.CALL, listOf(text("contact"), text("number"))),
        PhraseTool(JarvisTool.SEND_SMS, listOf(text("contact"), text("number"), text("text"))),
        PhraseTool(JarvisTool.OPEN_SETTINGS, listOf(pick("page", *JarvisPhoneSpec.SETTINGS_PAGES.toTypedArray()))),
        PhraseTool(JarvisTool.BRIGHTNESS, listOf(num("value", 0, 100), pick("direction", "up", "down"))),
        PhraseTool(JarvisTool.SCREEN_TIMEOUT, listOf(num("seconds", 15, 1800))),
        PhraseTool(JarvisTool.DND, listOf(pick("state", "on", "off"))),
        PhraseTool(JarvisTool.BACK), PhraseTool(JarvisTool.HOME), PhraseTool(JarvisTool.RECENTS),
        PhraseTool(JarvisTool.NOTIFICATIONS), PhraseTool(JarvisTool.QUICK_SETTINGS),
        PhraseTool(JarvisTool.SCROLL, listOf(pick("direction", "up", "down"))),
        PhraseTool(JarvisTool.SCREENSHOT),
        PhraseTool(JarvisTool.PLAY_ANY)   // sin campos: una de las más escuchadas, al azar
    )

    private val byTool = tools.associateBy { it.tool }
    fun find(tool: JarvisTool): PhraseTool? = byTool[tool]
    fun isAllowed(tool: JarvisTool) = byTool.containsKey(tool)

    /** Construye la llamada pasando por el MISMO parseo y limpieza que lo que devuelve el modelo. */
    fun buildCall(tool: JarvisTool, values: Map<String, String>): JarvisCall? {
        val o = JSONObject().put("tool", tool.id)
        val allowed = find(tool)?.fields?.map { it.key }?.toSet() ?: return null
        values.forEach { (k, v) -> if (k in allowed && v.isNotBlank()) o.put(k, v.trim()) }
        return JarvisBrain.parseCall(o)
    }

    /** Valores actuales de la llamada, por clave de campo (para rellenar el editor). */
    fun valuesOf(c: JarvisCall): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        c.name?.let { m["name"] = it }
        c.value?.let { m["value"] = it.toString() }
        c.direction?.let { m["direction"] = it }
        m.putAll(c.args)
        return m
    }

    /** ¿La llamada trae lo necesario? Amplía [JarvisPhoneSpec.isComplete] con las herramientas de música. */
    fun isComplete(c: JarvisCall): Boolean = isAllowed(c.tool) && when (c.tool) {
        JarvisTool.PLAY_PLAYLIST, JarvisTool.PLAY_ARTIST, JarvisTool.PLAY_SONG, JarvisTool.OPEN_APP -> !c.name.isNullOrBlank()
        JarvisTool.EQ_PRESET -> true   // el preset se elige al hablar (frases viejas con nombre siguen valiendo)
        JarvisTool.VOLUME -> c.value != null || c.direction == "up" || c.direction == "down"
        JarvisTool.SLEEP_TIMER -> c.value != null
        JarvisTool.SHUFFLE_MODE -> c.direction == "on" || c.direction == "off"
        JarvisTool.REPEAT -> c.direction == "off" || c.direction == "all" || c.direction == "one"
        else -> JarvisPhoneSpec.isComplete(c)
    }
}

object PhraseMatcher {
    const val MAX_WHITE = 30
    const val MAX_BLACK = 50
    const val MAX_PHRASE = 60
    const val MIN_PHRASE_FOLDED = 2
    const val MAX_ACTIONS = 4

    private val FILLERS = listOf("por favor", "porfa", "please", "por favor jarvis", "pf", "कृपया", "من فضلك", "لو سمحت")

    // El chino no separa palabras con espacios: se compara sin ellos.
    private val RE_HAN = Regex("\\p{IsHan}")
    private fun compact(f: String) = if (RE_HAN.containsMatchIn(f)) f.replace(" ", "") else f

    fun fold(s: String) = JarvisBrain.fold(s)

    /** Frase válida para guardar: algo que quede tras fold() y no demasiado larga. */
    fun isValidPhrase(raw: String): Boolean {
        val t = raw.trim()
        return t.length <= MAX_PHRASE && fold(t).length >= MIN_PHRASE_FOLDED
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }

    /** Errores de reconocimiento tolerados según el largo: frases cortas, exactas; largas, 1 a 3 letras. */
    fun tolerance(len: Int): Int = if (len < 6) 0 else (len / 6).coerceAtMost(3)

    private fun stripFillers(f: String): String {
        var s = f
        var changed = true
        while (changed) {
            changed = false
            for (fill in FILLERS) {
                if (s == fill) continue
                if (s.startsWith("$fill ")) { s = s.removePrefix("$fill ").trim(); changed = true }
                else if (s.endsWith(" $fill")) { s = s.removeSuffix(" $fill").trim(); changed = true }
            }
        }
        return s
    }

    /** ¿Aparece [phrase] (ya con fold) dentro de [heard] (ya con fold)? Por palabras completas, con tolerancia solo en frases largas. */
    private fun containsPhrase(heard: String, phrase: String): Boolean {
        if (phrase.isEmpty() || heard.isEmpty()) return false
        if (RE_HAN.containsMatchIn(phrase)) return compact(heard).contains(compact(phrase))
        val hw = heard.split(' ')
        val pw = phrase.split(' ')
        if (pw.size > hw.size) return false
        val tol = tolerance(phrase.length)
        for (i in 0..(hw.size - pw.size)) {
            val window = hw.subList(i, i + pw.size).joinToString(" ")
            if (window == phrase || (tol > 0 && levenshtein(window, phrase) <= tol)) return true
        }
        return false
    }

    fun evaluate(heardRaw: String, rules: PhraseRules): PhraseMatch {
        val heard = fold(heardRaw)
        if (heard.isEmpty()) return PhraseMatch.None
        // 1) Lista negra: tiene prioridad sobre la blanca.
        for (b in rules.blacklist) if (containsPhrase(heard, fold(b))) return PhraseMatch.Ignore
        // 2) Lista blanca: la frase completa (con tolerancia a errores pequeños), tal vez con un "por favor".
        val h = compact(stripFillers(heard)).let { if (RE_HAN.containsMatchIn(it)) it.removePrefix("请") else it }
        var best: PhraseEntry? = null
        var bestDist = Int.MAX_VALUE
        for (e in rules.whitelist) {
            val p = compact(fold(e.phrase))
            if (p.isEmpty()) continue
            val d = levenshtein(h, p)
            if (d <= tolerance(p.length) && d < bestDist) { best = e; bestDist = d }
        }
        return best?.let { PhraseMatch.Run(it) } ?: PhraseMatch.None
    }

    // ------------------------------------------------------------------ JSON (prefs) con validación al leer

    fun whitelistToJson(list: List<PhraseEntry>): String = JSONArray().also { arr ->
        list.forEach { e ->
            arr.put(JSONObject().put("id", e.id).put("phrase", e.phrase)
                .put("actions", JSONArray().also { a -> e.calls.forEach { a.put(JarvisBrain.callToJson(it)) } }))
        }
    }.toString()

    fun blacklistToJson(list: List<String>): String = JSONArray(list).toString()

    fun parseWhitelist(json: String?): List<PhraseEntry> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = try { JSONArray(json) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); return emptyList() }
        val out = ArrayList<PhraseEntry>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            if (out.size >= MAX_WHITE) break
            val o = arr.optJSONObject(i) ?: continue
            val phrase = o.optString("phrase", "").trim()
            if (!isValidPhrase(phrase) || !seen.add(fold(phrase))) continue
            val acts = o.optJSONArray("actions") ?: continue
            val calls = ArrayList<JarvisCall>()
            for (j in 0 until minOf(acts.length(), MAX_ACTIONS)) {
                val c = acts.optJSONObject(j)?.let { JarvisBrain.parseCall(it) } ?: continue
                if (PhraseCatalog.isComplete(c)) calls += c
            }
            if (calls.isEmpty()) continue
            out += PhraseEntry(o.optString("id", "").ifBlank { "p$i" }.take(40), phrase, calls)
        }
        return out
    }

    fun parseBlacklist(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = try { JSONArray(json) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); return emptyList() }
        val out = ArrayList<String>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            if (out.size >= MAX_BLACK) break
            val s = arr.optString(i, "").trim()
            if (isValidPhrase(s) && seen.add(fold(s))) out += s
        }
        return out
    }
}
