package com.music.musicflame.api

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray

/**
 * Autocompletado de la búsqueda de YouTube. Usa el endpoint público de sugerencias de Google (sin API key,
 * no gasta cuota de YouTube Data API). La respuesta puede venir como JSONP (`window.google.ac.h([...])`) o
 * como JSON plano, así que se recorta lo que haya fuera del primer `[` y el último `]` y se lee con org.json.
 */
object YouTubeSuggestRepository {
    private const val BASE = "https://suggestqueries.google.com/complete/search"
    private const val MAX_SUGGESTIONS = 6

    suspend fun suggest(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        try {
            val url = "$BASE?client=youtube&ds=yt&hl=es&q=${Uri.encode(query.trim())}"
            val req = Request.Builder().url(url).build()
            AppHttp.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string() ?: return@withContext emptyList()
                parse(body)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            emptyList()
        }
    }

    // Formato: ["consulta", [["sug1",0],["sug2",0],...], {...}]  (o ["consulta", ["sug1","sug2"]])
    private fun parse(body: String): List<String> {
        val start = body.indexOf('[')
        val end = body.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val root = JSONArray(body.substring(start, end + 1))
        val list = root.optJSONArray(1) ?: return emptyList()
        val out = ArrayList<String>(MAX_SUGGESTIONS)
        for (i in 0 until list.length()) {
            val item = list.opt(i)
            val text = when (item) {
                is String -> item
                is JSONArray -> item.optString(0)
                else -> ""
            }.trim()
            if (text.isNotEmpty() && out.none { it.equals(text, ignoreCase = true) }) out.add(text)
            if (out.size >= MAX_SUGGESTIONS) break
        }
        return out
    }
}
