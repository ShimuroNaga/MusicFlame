package com.music.musicflame.data

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.BatteryManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Registro de errores de MusicFlame (Ajustes > Logs).
 *
 * Qué captura:
 *  - Cierres inesperados (excepciones no atrapadas), con la pila completa, guardados antes de morir.
 *  - Errores "ocultos": cada `catch` y `runCatching` de la app llama a [caught], aunque el código
 *    siga y el usuario no vea nada.
 *  - Errores del reproductor y los que ya se reportaban con Log.e (vía [e]).
 *  - Bloqueos de la interfaz, CPU alta sostenida y bajada rápida de batería (AppHealthMonitor).
 *  - Cierres del proceso que el sistema registra (ANR, memoria, uso excesivo de recursos).
 *
 * Errores repetidos = una sola línea con contador. Todo se queda en el celular: solo sale si el usuario
 * toca "Enviar por correo". Claves, tokens y correos se tachan antes de guardar ([LogRedactor]).
 */
object AppLog {

    private const val MAX_ENTRIES = 200
    private const val MAX_STACK_CHARS = 4000
    private const val MAX_MESSAGE_CHARS = 1500 // los textos van como código + datos (ver LogText)
    private const val PUBLISH_DELAY_MS = 250L
    private const val SAVE_DELAY_MS = 2000L

    private val lock = Any()
    private val buffer = LogBuffer(MAX_ENTRIES)

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Lista viva para la pantalla de Logs (la más reciente primero). */
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    @Volatile private var logFile: File? = null
    private val loaded = CountDownLatch(1)
    private val publishScheduled = AtomicBoolean(false)
    private val saveScheduled = AtomicBoolean(false)
    private val inLogger = ThreadLocal<Boolean>()

    /** Un solo hilo de baja prioridad para disco y análisis; también lo usa AppHealthMonitor. */
    internal val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "applog-io").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }

    // ------------------------------------------------------------------------------------------
    //  Arranque
    // ------------------------------------------------------------------------------------------

    /** Llamar lo primero en Application.onCreate. Instala el captor de cierres y carga lo guardado. */
    fun init(app: Application) {
        if (logFile != null) return
        val dir = File(app.filesDir, "logs")
        dir.mkdirs()
        logFile = File(dir, "applog.json")
        installCrashHandler()
        io.execute {
            try {
                loadFromDisk()
            } finally {
                loaded.countDown()
            }
            publish()
        }
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                report(LogKind.CRASH, throwable, LogText.of("crash", thread.name), null)
                loaded.await(500, TimeUnit.MILLISECONDS)
                writeFile(synchronized(lock) { buffer.snapshot() })
            } catch (_: Throwable) {
                // El captor nunca debe causar un segundo fallo.
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    // ------------------------------------------------------------------------------------------
    //  API para el resto de la app
    // ------------------------------------------------------------------------------------------

    /** Error atrapado y "tragado" (catch / runCatching). Se agrupa por tipo + lugar + mensaje. */
    fun caught(e: Throwable) {
        report(LogKind.CAUGHT, e, null, null)
    }

    /** Error explícito con contexto (reproductor, etc.). */
    fun error(tag: String, message: String, e: Throwable? = null) {
        if (e != null) report(LogKind.ERROR, e, message, tag) else event(LogKind.ERROR, tag, message)
    }

    /** Reemplazo de android.util.Log.e: imprime en Logcat igual que antes y además lo registra. */
    fun e(tag: String, message: String, tr: Throwable? = null): Int {
        val result = android.util.Log.e(tag, LogText.render(message) { null }, tr)
        error(tag, message, tr)
        return result
    }

    /**
     * Evento sin excepción (bloqueo de UI, batería, cierre del sistema). Si ya existe una línea con la misma
     * [key] se suma a ella (contador) y se queda con el mensaje más reciente.
     */
    fun event(
        kind: LogKind,
        tag: String,
        message: String,
        stack: String = "",
        key: String? = null,
        ts: Long = System.currentTimeMillis()
    ) {
        if (inLogger.get() == true) return
        inLogger.set(true)
        try {
            val k = key ?: "${kind.name}|$tag|${message.take(80).hashCode()}"
            synchronized(lock) {
                buffer.add(
                    k, kind, tag,
                    LogRedactor.redact(message).take(MAX_MESSAGE_CHARS),
                    LogRedactor.redact(stack).take(MAX_STACK_CHARS),
                    ts
                )
            }
            schedulePublish()
        } catch (_: Throwable) {
            // Registrar nunca debe romper la app.
        } finally {
            inLogger.set(false)
        }
    }

    fun clear() {
        synchronized(lock) { buffer.clear() }
        _entries.value = emptyList()
        io.execute {
            try {
                logFile?.delete()
            } catch (_: Throwable) {
            }
        }
    }

    /** Texto completo para correo / portapapeles: cabecera con versión y equipo + registros. */
    fun buildReport(context: Context, maxChars: Int, locale: Locale? = null): String {
        val snapshot = synchronized(lock) { buffer.snapshot() }
        val ctx = if (locale != null) LogTextRes.localized(context, locale) else context
        return LogReport.format(LogTextRes.render(ctx, header(context)), snapshot, maxChars) { LogTextRes.render(ctx, it) }
    }

    // ------------------------------------------------------------------------------------------
    //  Interno
    // ------------------------------------------------------------------------------------------

    private fun report(kind: LogKind, e: Throwable, note: String?, tagOverride: String?) {
        if (e is CancellationException || e is InterruptedException) return
        if (kind == LogKind.CAUGHT && isNoNetwork(e)) return
        if (inLogger.get() == true) return
        inLogger.set(true)
        try {
            val frames = e.stackTrace
            val top = frames.firstOrNull { it.className.startsWith("com.music.musicflame") } ?: frames.firstOrNull()
            val where = if (top != null) "${top.className.substringAfterLast('.')}.${top.methodName}:${top.lineNumber}" else "?"
            // La clave usa un hash del mensaje (no el texto) para no guardar nada sensible en ella.
            val key = "${kind.name}|${e.javaClass.name}|$where|${(note ?: e.message ?: "").take(80).hashCode()}"
            val now = System.currentTimeMillis()
            // Camino rápido: el mismo error repetido (p. ej. dentro de un bucle) solo suma al contador.
            if (synchronized(lock) { buffer.bump(key, now) }) {
                schedulePublish()
                return
            }
            val message = buildString {
                if (note != null) append(note).append(" — ")
                append(e.javaClass.simpleName)
                e.message?.let { append(": ").append(it) }
                append("  ").append(LogText.of("at_screen", ScreenTracker.describe()))
            }
            val stack = e.stackTraceToString()
            synchronized(lock) {
                buffer.add(
                    key, kind, tagOverride ?: where,
                    LogRedactor.redact(message).take(MAX_MESSAGE_CHARS),
                    LogRedactor.redact(stack).take(MAX_STACK_CHARS),
                    now
                )
            }
            schedulePublish()
        } catch (_: Throwable) {
            // Registrar nunca debe romper la app.
        } finally {
            inLogger.set(false)
        }
    }

    /** Sin conexión, conexión cortada o que tardó demasiado: es cosa de la red, no un error de la app. */
    fun isNoNetwork(e: Throwable): Boolean =
        generateSequence(e) { it.cause }.take(6).any {
            it is java.net.UnknownHostException || it is java.net.SocketException ||
                it is java.io.InterruptedIOException || // incluye SocketTimeoutException
                (it is java.io.IOException && it.message == "NetworkError") || // GoogleAuthUtil sin red
                it is com.google.firebase.FirebaseNetworkException
        }

    /** Publica a la UI como mucho cada ~250 ms aunque lleguen miles de eventos seguidos. */
    private fun schedulePublish() {
        if (!publishScheduled.compareAndSet(false, true)) return
        io.execute {
            try {
                Thread.sleep(PUBLISH_DELAY_MS)
            } catch (_: InterruptedException) {
            }
            publishScheduled.set(false)
            publish()
            scheduleSave()
        }
    }

    private fun publish() {
        _entries.value = synchronized(lock) { buffer.snapshot() }
    }

    private fun scheduleSave() {
        if (logFile == null || !saveScheduled.compareAndSet(false, true)) return
        io.execute {
            try {
                Thread.sleep(SAVE_DELAY_MS)
            } catch (_: InterruptedException) {
            }
            saveScheduled.set(false)
            loaded.await(2, TimeUnit.SECONDS)
            writeFile(synchronized(lock) { buffer.snapshot() })
        }
    }

    private fun writeFile(snapshot: List<LogEntry>) {
        val file = logFile ?: return
        try {
            val arr = JSONArray()
            for (e in snapshot) {
                arr.put(
                    JSONObject()
                        .put("k", e.key).put("kind", e.kind.name).put("tag", e.tag)
                        .put("msg", e.message).put("stack", e.stack)
                        .put("f", e.firstTs).put("l", e.lastTs).put("c", e.count)
                )
            }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (_: Throwable) {
            // Disco lleno o similar: se sigue con lo que hay en memoria.
        }
    }

    private fun loadFromDisk() {
        val file = logFile ?: return
        if (!file.exists()) return
        try {
            val arr = JSONArray(file.readText())
            val list = ArrayList<LogEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kind = try {
                    LogKind.valueOf(o.optString("kind"))
                } catch (_: IllegalArgumentException) {
                    continue
                }
                list.add(
                    LogEntry(
                        key = o.optString("k"), kind = kind, tag = o.optString("tag"),
                        message = o.optString("msg"), stack = o.optString("stack"),
                        firstTs = o.optLong("f"), lastTs = o.optLong("l"), count = o.optInt("c", 1)
                    )
                )
            }
            synchronized(lock) { buffer.mergeOlder(list) }
        } catch (_: Throwable) {
            // Archivo dañado: se descarta y se empieza limpio.
            file.delete()
        }
    }

    private fun header(context: Context): String {
        val sb = StringBuilder()
        sb.append(LogText.of("r_title")).append('\n')
        try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            sb.append(LogText.of("r_version", pi.versionName, pi.longVersionCode, if (debug) "debug" else "release")).append('\n')
        } catch (_: Throwable) {
        }
        sb.append(LogText.of("r_device", "${Build.MANUFACTURER} ${Build.MODEL}")).append('\n')
        sb.append(LogText.of("r_android", Build.VERSION.RELEASE, Build.VERSION.SDK_INT)).append('\n')
        sb.append(LogText.of("r_language", context.resources.configuration.locales[0].toLanguageTag())).append('\n')
        try {
            val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (i != null) {
                val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0
                if (level >= 0) {
                    val state = if (charging) " " + LogText.of("r_charging") else ""
                    sb.append(LogText.of("r_battery", level * 100 / scale, state, temp)).append('\n')
                }
            }
        } catch (_: Throwable) {
        }
        return sb.toString().trimEnd()
    }
}

/**
 * Igual que runCatching, pero si el bloque falla el error queda en Ajustes > Logs.
 * Mismo comportamiento: devuelve Result y no relanza.
 */
inline fun <R> runLogged(block: () -> R): Result<R> {
    return try {
        Result.success(block())
    } catch (e: Throwable) {
        AppLog.caught(e)
        Result.failure(e)
    }
}
