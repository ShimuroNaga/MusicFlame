package com.music.musicflame.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import android.content.Context
import com.music.musicflame.api.AppHttp
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OnlineErrorKind { NO_KEY, INVALID_KEY, RATE_LIMIT, NETWORK, SERVER, OTHER }

/** Error de la IA online con un [kind] para que la UI muestre un texto claro (y decida si cae a la IA offline). */
class OnlineAiException(val kind: OnlineErrorKind, message: String, val retryAfterSec: Int? = null) : Exception(message)

/**
 * IA online: Groq (API compatible con OpenAI). Se conecta DIRECTO desde el teléfono con la key del propio
 * usuario; MusicFlame no tiene servidor en medio ni recibe las conversaciones. Usa OkHttp (EventSource) para el
 * streaming SSE y org.json para los trozos, igual que la IA offline en cuanto a respuesta progresiva.
 *
 * Reutiliza el prompt de sistema y el recorte de historial de [LocalLlm] para que las dos IAs se comporten igual
 * (mismas reglas, mismos datos reales de la biblioteca).
 */
object OnlineLlm {
    private const val BASE = "https://api.groq.com/openai/v1"
    private const val MAX_COMPLETION_TOKENS = 900            // incluye el "razonamiento" de gpt-oss
    private const val HISTORY_CHAR_BUDGET = 1200             // más generoso que offline: aquí no hay RAM que cuidar...
    private const val HISTORY_CHAR_BUDGET_WITH_DATA = 700    // ...pero los tokens del día sí son limitados
    private val RE_THINK = Regex("(?s)<think>.*?(</think>|$)")

    /**
     * Comprueba la key sin gastar tokens (GET /models). null = la key sirve; si no, el motivo.
     * Llamar desde cualquier corrutina (cambia a IO sola).
     */
    suspend fun verifyKey(key: String): OnlineErrorKind? = withContext(Dispatchers.IO) {
        val conn = URL("$BASE/models").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000; conn.readTimeout = 15_000
            conn.setRequestProperty("Authorization", "Bearer ${key.trim()}")
            when (val code = conn.responseCode) {
                200 -> null
                401, 403 -> OnlineErrorKind.INVALID_KEY
                429 -> OnlineErrorKind.RATE_LIMIT
                in 500..599 -> OnlineErrorKind.SERVER
                else -> { if (code > 0) OnlineErrorKind.OTHER else OnlineErrorKind.NETWORK }
            }
        } catch (_err: IOException) { com.music.musicflame.data.AppLog.caught(_err); OnlineErrorKind.NETWORK }
        finally { conn.disconnect() }
    }

    /**
     * Responde en streaming. [onPartial] recibe el texto acumulado (desde un hilo de fondo, como [LocalLlm.reply]).
     * Lanza [OnlineAiException] con el motivo si algo falla.
     */
    suspend fun reply(
        ctx: Context, aiName: String, nowPlaying: String?, history: List<AiMessage>,
        libraryBlock: String? = null, lang: String = "es",
        librarySummary: String? = null,
        onPartial: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val store = OnlineAiStore(ctx)
        val key = store.getApiKey() ?: throw OnlineAiException(OnlineErrorKind.NO_KEY, "sin API key")
        val model = AiChatSettings(ctx).getOnlineModel()

        val system = LocalLlm.buildSystem(aiName, lang, AiChatSettings(ctx).getUserName(), com.music.musicflame.voice.VoiceSettings(ctx).getCustomPrompt())
        // Datos del momento (qué suena, resumen de biblioteca, selección calculada): pegados al ÚLTIMO mensaje, igual que en offline.
        val context = LocalLlm.buildUserContext(nowPlaying, librarySummary, libraryBlock, lang)
        val turns = LocalLlm.buildTurns(history, if (libraryBlock.isNullOrBlank()) HISTORY_CHAR_BUDGET else HISTORY_CHAR_BUDGET_WITH_DATA)
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        turns.forEachIndexed { i, t ->
            val text = if (i == turns.lastIndex && context.isNotBlank())
                context + "\n\n" + (if (lang != "es") "User message:\n" else "Mensaje del usuario:\n") + t.text
            else t.text
            messages.put(JSONObject().put("role", if (t.user) "user" else "assistant").put("content", text))
        }
        val promptChars = system.length + turns.sumOf { it.text.length } + context.length

        // Primer intento con parámetros opcionales (poco razonamiento + conteo de uso); si Groq los rechaza (400)
        // se repite UNA vez con la petición mínima.
        try {
            stream(store, key, model, messages, promptChars, optionalParams = true, onPartial)
        } catch (e: BadRequest) { com.music.musicflame.data.AppLog.caught(e);
            try {
                stream(store, key, model, messages, promptChars, optionalParams = false, onPartial)
            } catch (e2: BadRequest) { com.music.musicflame.data.AppLog.caught(e2);
                throw OnlineAiException(OnlineErrorKind.OTHER, e2.detail)
            }
        }
    }

    /**
     * Comandos del chat (/analiza, /playlist...): misma conexión y mismo conteo de tokens que [reply], pero con
     * prompt propio, sin historial y con más tokens de salida. [onPartial] recibe el texto acumulado (hilo de fondo).
     */
    suspend fun command(
        ctx: Context, system: String, user: String, maxTokens: Int, temperature: Double = 0.6,
        onPartial: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val store = OnlineAiStore(ctx)
        val key = store.getApiKey() ?: throw OnlineAiException(OnlineErrorKind.NO_KEY, "sin API key")
        val model = AiChatSettings(ctx).getOnlineModel()
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", user))
        val promptChars = system.length + user.length
        try {
            stream(store, key, model, messages, promptChars, optionalParams = true, onPartial, maxTokens, temperature)
        } catch (e: BadRequest) { com.music.musicflame.data.AppLog.caught(e);
            try {
                stream(store, key, model, messages, promptChars, optionalParams = false, onPartial, maxTokens, temperature)
            } catch (e2: BadRequest) { com.music.musicflame.data.AppLog.caught(e2);
                throw OnlineAiException(OnlineErrorKind.OTHER, e2.detail)
            }
        }
    }

    private class BadRequest(val detail: String) : Exception(detail)

    /** Un trozo ya interpretado del stream de Groq. */
    internal class StreamChunk(val content: String?, val totalTokens: Int, val error: String?)

    /**
     * Interpreta el JSON de un evento SSE. Tolerante a cambios de formato: los tokens reales pueden venir
     * en `usage` o en `x_groq.usage` (versiones anteriores de la API) y se ignora todo campo desconocido
     * (p. ej. el "reasoning" de gpt-oss). Devuelve null si el payload no es JSON.
     */
    internal fun parseChunk(payload: String): StreamChunk? {
        val o = try { JSONObject(payload) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); return null }
        o.optJSONObject("error")?.let { return StreamChunk(null, 0, it.optString("message", "error")) }
        val total = (o.optJSONObject("usage") ?: o.optJSONObject("x_groq")?.optJSONObject("usage"))
            ?.optInt("total_tokens", 0) ?: 0
        val delta = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
        val piece = if (delta != null && !delta.isNull("content")) delta.optString("content", "") else ""
        return StreamChunk(piece.ifEmpty { null }, total, null)
    }

    /**
     * Cliente propio para el stream: parte del cliente común (conexiones y timeouts) pero sin caché y sin tope
     * de llamada total (una respuesta larga puede tardar más de 60 s; el corte lo da readTimeout entre eventos).
     */
    private val sseClient: OkHttpClient by lazy {
        AppHttp.client.newBuilder()
            .cache(null)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun stream(
        store: OnlineAiStore, key: String, model: OnlineModel, messages: JSONArray, promptChars: Int,
        optionalParams: Boolean, onPartial: (String) -> Unit,
        maxTokens: Int = MAX_COMPLETION_TOKENS, temperature: Double = 0.6
    ): String {
        val body = JSONObject()
            .put("model", model.id)
            .put("messages", messages)
            .put("stream", true)
            .put("temperature", temperature)
            .put("max_completion_tokens", maxTokens)
        if (optionalParams) {
            body.put("stream_options", JSONObject().put("include_usage", true))
            if (model.usesReasoningEffort) body.put("reasoning_effort", "low")
        }
        val request = Request.Builder()
            .url("$BASE/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val acc = StringBuffer()          // lo escribe el hilo de OkHttp y lo lee el finally: sincronizado
        var reportedTotal = 0
        var tokensCounted = false
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                var lastEmit = 0L
                val listener = object : EventSourceListener() {
                    override fun onOpen(eventSource: EventSource, response: Response) {
                        // La petición se aceptó: cuenta como 1 del día y se guarda lo que Groq dice que queda (si lo dice).
                        store.addRequest(model, response.header("x-ratelimit-remaining-requests")?.trim()?.toIntOrNull())
                    }

                    override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                        val payload = data.trim()
                        if (payload.isEmpty()) return
                        if (payload == "[DONE]") {
                            if (cont.isActive) cont.resume(Unit)
                            eventSource.cancel()
                            return
                        }
                        val chunk = parseChunk(payload) ?: return
                        if (chunk.error != null) {
                            if (cont.isActive) cont.resumeWithException(OnlineAiException(OnlineErrorKind.OTHER, chunk.error))
                            eventSource.cancel()
                            return
                        }
                        if (chunk.totalTokens > 0) reportedTotal = chunk.totalTokens
                        chunk.content?.let { acc.append(it) }
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - lastEmit >= 50L && acc.isNotEmpty()) {
                            lastEmit = now
                            val shown = clean(acc.toString())
                            if (shown.isNotEmpty()) onPartial(shown)
                        }
                    }

                    override fun onClosed(eventSource: EventSource) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                        if (!cont.isActive) return   // fallo provocado por nuestro propio cancel()
                        cont.resumeWithException(mapFailure(t, response))
                    }
                }
                val source = EventSources.createFactory(sseClient).newEventSource(request, listener)
                cont.invokeOnCancellation { source.cancel() }
            }

            val total = if (reportedTotal > 0) reportedTotal else ((promptChars + acc.length) / 3).coerceAtLeast(1)   // sin dato real: estimación
            store.addTokens(model, total); tokensCounted = true
            val answer = clean(acc.toString())
            if (answer.isEmpty()) throw OnlineAiException(OnlineErrorKind.OTHER, "respuesta vacía")
            return answer
        } catch (e: OnlineAiException) { com.music.musicflame.data.AppLog.caught(e); throw e }
        catch (e: BadRequest) { com.music.musicflame.data.AppLog.caught(e); throw e }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: IOException) { com.music.musicflame.data.AppLog.caught(e); throw OnlineAiException(OnlineErrorKind.NETWORK, e.message ?: "sin conexión") }
        finally {
            // Si se cortó a medias (cancelado o error de red) ya se gastaron tokens: se cuentan por estimación.
            if (!tokensCounted && acc.isNotEmpty()) store.addTokens(model, ((promptChars + acc.length) / 3).coerceAtLeast(1))
        }
    }

    /** Traduce un fallo de EventSource (HTTP != 2xx o error de red) a la excepción que espera la UI. */
    private fun mapFailure(t: Throwable?, response: Response?): Throwable {
        if (response != null && !response.isSuccessful) {
            val code = response.code
            val detail = readError(response)
            return when {
                code == 400 -> BadRequest(detail)
                code == 401 || code == 403 -> OnlineAiException(OnlineErrorKind.INVALID_KEY, detail)
                code == 429 -> OnlineAiException(OnlineErrorKind.RATE_LIMIT, detail, response.header("retry-after")?.trim()?.toDoubleOrNull()?.toInt())
                code in 500..599 -> OnlineAiException(OnlineErrorKind.SERVER, detail)
                else -> OnlineAiException(OnlineErrorKind.OTHER, "HTTP $code $detail")
            }
        }
        return t ?: OnlineAiException(OnlineErrorKind.OTHER, "error desconocido")
    }

    private fun clean(raw: String): String = RE_THINK.replace(raw, "").trim()

    private fun readError(response: Response): String = try {
        val txt = (response.body?.string() ?: "").take(2000)
        JSONObject(txt).optJSONObject("error")?.optString("message", txt) ?: txt
    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); "" }
}
