package com.music.musicflame.data

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Vigilante de salud de la app para Ajustes > Logs. Todo con relojes de "uptime": nada de esto despierta
 * el procesador cuando el celular duerme, así que no consume batería por sí mismo.
 *
 *  1. Bloqueos de la interfaz: mientras la app está al frente, un hilo revisa cada segundo que el hilo
 *     principal responda; si pasa de 4 s registra la pila de lo que lo tiene trabado.
 *  2. Consumo: cada minuto compara el CPU usado por la app. CPU alta sostenida (3 muestras seguidas)
 *     y bajadas rápidas de batería con la pantalla apagada se registran como BATERÍA.
 *  3. Al arrancar: lee por qué murió el proceso la última vez (ANR, poca memoria, uso excesivo de recursos
 *     de batería/CPU, cierre nativo, señal del sistema) y lo registra.
 */
object AppHealthMonitor {

    private const val FREEZE_THRESHOLD_MS = 4_000L
    private const val WATCHDOG_STEP_MS = 1_000L

    private const val SAMPLE_PERIOD_MS = 60_000L
    private const val HIGH_CPU_SAMPLES = 3
    private const val HIGH_CPU_FOREGROUND_PCT = 40.0
    private const val HIGH_CPU_BACKGROUND_PCT = 12.0
    private const val HIGH_CPU_SCREEN_OFF_PCT = 22.0
    private const val ALERT_COOLDOWN_MS = 10 * 60_000L

    private const val DRAIN_MIN_POINTS = 4
    private const val DRAIN_MAX_WINDOW_MS = 30 * 60_000L

    private val started = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var app: Application

    // --- Primer plano / watchdog ---
    private var startedActivities = 0 // solo se toca desde el hilo principal
    @Volatile private var foreground = false
    @Volatile private var watching = false
    private var watchdog: Thread? = null
    private val mainResponded = AtomicBoolean(true)

    // --- Muestras de consumo (solo hilo principal) ---
    private var lastWall = 0L
    private var lastCpu = 0L
    private val cpuWindow = ArrayList<Double>()
    // Mismo tamaño de ventana que cpuWindow: qué pantallas se usaron y qué hilos gastaron CPU cada minuto.
    private val screenWindow = ArrayList<Map<String, Long>>()
    private val threadWindow = ArrayList<Map<String, Double>>()
    private val lastThreadTicks = HashMap<Int, Long>()
    private val animWindow = ArrayList<AnimationTracker.Minute>()
    private val frameListener = android.view.Window.OnFrameMetricsAvailableListener { _, _, _ ->
        AnimationTracker.frames.incrementAndGet()
    }
    private var windowState = ""
    private var lastCpuAlertAt = -ALERT_COOLDOWN_MS
    private var refLevel = -1
    private var refWall = 0L
    private var refCpu = 0L

    fun start(application: Application) {
        if (!started.compareAndSet(false, true)) return
        app = application
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) {
                startedActivities++
                if (startedActivities == 1) {
                    foreground = true
                    startWatchdog()
                }
            }

            override fun onActivityStopped(activity: android.app.Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0) {
                    foreground = false
                    stopWatchdog()
                }
            }

            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {
                activity.window.addOnFrameMetricsAvailableListener(frameListener, mainHandler)
            }
            override fun onActivityPaused(activity: android.app.Activity) {
                try {
                    activity.window.removeOnFrameMetricsAvailableListener(frameListener)
                } catch (_: IllegalArgumentException) {
                }
            }
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
        mainHandler.postDelayed(sampleTask, SAMPLE_PERIOD_MS)
        AppLog.io.execute { scanPreviousExit() }
    }

    // ------------------------------------------------------------------------------------------
    //  1. Bloqueos de la interfaz
    // ------------------------------------------------------------------------------------------

    private fun startWatchdog() {
        if (watchdog?.isAlive == true) return
        watching = true
        watchdog = Thread({ runWatchdog() }, "applog-watchdog").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    private fun stopWatchdog() {
        watching = false
        watchdog?.interrupt()
        watchdog = null
    }

    private fun runWatchdog() {
        var pendingSince = 0L
        var reported = false
        while (watching) {
            val now = SystemClock.uptimeMillis()
            if (pendingSince == 0L) {
                pendingSince = now
                reported = false
                mainResponded.set(false)
                mainHandler.post { mainResponded.set(true) }
            } else if (mainResponded.get()) {
                pendingSince = 0L
            } else if (!reported && now - pendingSince >= FREEZE_THRESHOLD_MS) {
                reported = true
                reportFreeze(now - pendingSince)
            }
            try {
                Thread.sleep(WATCHDOG_STEP_MS)
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    private fun reportFreeze(blockedMs: Long) {
        val frames = Looper.getMainLooper().thread.stackTrace
        val top = frames.firstOrNull { it.className.startsWith("com.music.musicflame") } ?: frames.firstOrNull()
        val where = if (top != null) "${top.className.substringAfterLast('.')}.${top.methodName}:${top.lineNumber}" else "?"
        val stack = frames.take(40).joinToString("\n") { "    at $it" }
        AppLog.event(
            LogKind.FREEZE, where,
            "La interfaz no respondió durante ${blockedMs / 1000} s o más. Pantalla: ${ScreenTracker.describe()}",
            stack, key = "FREEZE|$where"
        )
    }

    // ------------------------------------------------------------------------------------------
    //  2. Consumo (CPU de la app y batería del equipo)
    // ------------------------------------------------------------------------------------------

    private val sampleTask = object : Runnable {
        override fun run() {
            try {
                sample()
            } catch (e: Throwable) {
                AppLog.caught(e)
            }
            mainHandler.postDelayed(this, SAMPLE_PERIOD_MS)
        }
    }

    private var lastWallForThreads = 0L

    /** Une los minutos de screenWindow: "Reproductor expandido 2 min 10 s, Ajustes > Apariencia 50 s". */
    private fun describeScreens(): String {
        val total = LinkedHashMap<String, Long>()
        for (m in screenWindow) for ((k, v) in m) total[k] = (total[k] ?: 0L) + v
        val parts = total.entries.filter { it.value >= 3_000L }.sortedByDescending { it.value }.take(4)
            .joinToString(", ") { "${it.key} ${fmtDuration(it.value)}" }
        return parts.ifBlank { ScreenTracker.describe() }
    }

    /** Si AutoMix analizó canciones durante la ventana medida: es la tarea pesada más común sin pantalla. */
    private fun describeAutomix(): String {
        val last = com.music.musicflame.audio.AutomixAnalyzer.lastActiveAt
        val active = last != 0L && SystemClock.elapsedRealtime() - last < HIGH_CPU_SAMPLES * SAMPLE_PERIOD_MS
        return if (active) "Análisis AutoMix: SÍ en este lapso." else "Análisis AutoMix: no en este lapso."
    }

    /** Componentes en segundo plano que pueden explicar CPU aunque no haya pantalla (música, escucha de voz). */
    private fun describeActive(): String {
        val wake = try { com.music.musicflame.voice.wake.WakeWord.state.value.name } catch (_: Throwable) { "?" }
        val listening = when (wake) {
            "OFF" -> "escucha de palabra de activación apagada"
            "LISTENING" -> "escucha de palabra de activación ENCENDIDA y oyendo (micrófono + análisis de voz)"
            else -> "escucha de palabra de activación en pausa ($wake)"
        }
        return "música ${if (ScreenTracker.musicPlaying) "sonando" else "sin sonar"}, $listening"
    }

    private fun fmtDuration(ms: Long): String {
        val s = ms / 1000
        return if (s >= 60) "${s / 60} min ${s % 60} s" else "$s s"
    }

    /** Promedia threadWindow y deja los 4 hilos con más CPU, con una pista de a qué componente pertenecen. */
    private fun describeThreads(): String {
        val sum = HashMap<String, Double>()
        for (m in threadWindow) for ((k, v) in m) sum[k] = (sum[k] ?: 0.0) + v
        val n = threadWindow.size.coerceAtLeast(1)
        val top = sum.entries.map { it.key to it.value / n }.filter { it.second >= 2.0 }.sortedByDescending { it.second }.take(4)
        if (top.isEmpty()) return "ninguno destaca"
        return top.joinToString(", ") { (name, pct) ->
            val hint = threadHint(name)
            "$name ${pct.toInt()}%" + if (hint != null) " ($hint)" else ""
        }
    }

    /** Animaciones que corrieron en la ventana y cuadros por segundo dibujados. */
    private fun describeAnimations(): String {
        val seconds = (animWindow.size * SAMPLE_PERIOD_MS / 1000).coerceAtLeast(1)
        val ticks = HashMap<String, Long>()
        val ms = HashMap<String, Long>()
        for (m in animWindow) {
            for ((k, v) in m.ticks) ticks[k] = (ticks[k] ?: 0L) + v
            for ((k, v) in m.liveMs) ms[k] = (ms[k] ?: 0L) + v
        }
        val parts = ms.entries.sortedByDescending { it.value }.map { "${it.key} (${fmtDuration(it.value)})" } +
            ticks.entries.sortedByDescending { it.value }.map { "${it.key} (${it.value / seconds} veces/s)" }
        val fps = animWindow.sumOf { it.frames } / seconds
        return "Animaciones en ese lapso: ${parts.joinToString(", ").ifEmpty { "ninguna registrada" }}. " +
            "Cuadros dibujados: $fps por segundo en promedio."
    }

    private fun threadHint(name: String): String? = when {
        name == "main" -> "interfaz / Compose en el hilo principal"
        name.startsWith("RenderThread") -> "dibujo de pantalla (GPU/HWUI): animaciones, blur, ecualizador"
        name.startsWith("hwuiTask") -> "dibujo de pantalla (HWUI)"
        name.startsWith("AudioVisualizer") -> "ecualizador en vivo (Visualizer/FFT)"
        name.startsWith("ExoPlayer") || name.startsWith("exo") -> "reproductor de audio (ExoPlayer)"
        name.startsWith("AudioTrack") || name.startsWith("AudioOut") -> "salida de audio"
        name.startsWith("DefaultDispatch") -> "corrutinas de Kotlin (Dispatchers.Default/IO): análisis, descargas, carátulas"
        name.startsWith("pool-") || name.startsWith("OkHttp") -> "red / tareas en segundo plano"
        name.startsWith("Binder") -> "llamadas al sistema (Binder)"
        name.startsWith("applog") -> "el propio registro de logs"
        else -> null
    }

    /**
     * CPU por hilo del propio proceso desde la lectura anterior (/proc/self/task/<tid>/stat), agrupado por nombre
     * ("DefaultDispatcher-worker-1" y "-2" suman como uno). Devuelve % de un núcleo; vacío en la primera lectura.
     */
    private fun sampleThreads(dWallMs: Long): Map<String, Double> {
        return try {
            val tick = (Os.sysconf(OsConstants._SC_CLK_TCK).takeIf { it > 0 } ?: 100L)
            val msPerTick = 1000.0 / tick
            val dirs = File("/proc/self/task").listFiles() ?: return emptyMap()
            val firstRead = lastThreadTicks.isEmpty()
            val now = HashMap<Int, Long>()
            val out = HashMap<String, Double>()
            for (d in dirs) {
                val tid = d.name.toIntOrNull() ?: continue
                val stat = try { File(d, "stat").readText() } catch (_: Throwable) { continue }
                val open = stat.indexOf('(')
                val close = stat.lastIndexOf(')')
                if (open < 0 || close < open) continue
                val comm = stat.substring(open + 1, close)
                val rest = stat.substring(close + 2).split(' ')
                if (rest.size < 13) continue
                val ticks = (rest[11].toLongOrNull() ?: 0L) + (rest[12].toLongOrNull() ?: 0L)
                now[tid] = ticks
                if (firstRead || dWallMs <= 0) continue
                val delta = ticks - (lastThreadTicks[tid] ?: 0L)
                if (delta <= 0) continue
                val name = comm.replace(Regex("[-_ #]?\\d+$"), "")
                out[name] = (out[name] ?: 0.0) + 100.0 * delta * msPerTick / dWallMs
            }
            lastThreadTicks.clear()
            lastThreadTicks.putAll(now)
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private class Battery(val level: Int, val charging: Boolean, val tempC: Double)

    private fun readBattery(): Battery? {
        val i = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return null
        val charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0
        return Battery(level * 100 / scale, charging, temp)
    }

    private fun sample() {
        val nowWall = SystemClock.elapsedRealtime()
        val cpu = Process.getElapsedCpuTime()
        val pm = app.getSystemService(PowerManager::class.java)
        val screenOn = pm?.isInteractive ?: true
        val fg = foreground
        val state = if (fg && screenOn) "primer plano" else if (screenOn) "segundo plano con pantalla encendida" else "pantalla apagada"

        // --- CPU de la app (% de un núcleo sobre tiempo real) ---
        var pct = -1.0
        if (lastWall != 0L) {
            val dWall = nowWall - lastWall
            // Si pasó mucho más de un periodo, el celular durmió: esa muestra no sirve.
            if (dWall in 1..(SAMPLE_PERIOD_MS * 3)) pct = 100.0 * (cpu - lastCpu) / dWall
        }
        lastWall = nowWall
        lastCpu = cpu
        // Se leen SIEMPRE (aunque la muestra no sirva) para que los deltas por hilo y por pantalla no se acumulen.
        val minuteScreens = ScreenTracker.drainMinute()
        val minuteThreads = sampleThreads(if (lastWallForThreads != 0L) nowWall - lastWallForThreads else 0L)
        lastWallForThreads = nowWall
        val minuteAnims = AnimationTracker.drainMinute()
        if (state != windowState || pct < 0) {
            cpuWindow.clear()
            screenWindow.clear()
            threadWindow.clear()
            animWindow.clear()
            windowState = state
        }
        if (pct >= 0) {
            cpuWindow.add(pct)
            screenWindow.add(minuteScreens)
            threadWindow.add(minuteThreads)
            animWindow.add(minuteAnims)
            while (animWindow.size > HIGH_CPU_SAMPLES) animWindow.removeAt(0)
            while (cpuWindow.size > HIGH_CPU_SAMPLES) cpuWindow.removeAt(0)
            while (screenWindow.size > HIGH_CPU_SAMPLES) screenWindow.removeAt(0)
            while (threadWindow.size > HIGH_CPU_SAMPLES) threadWindow.removeAt(0)
            // Con pantalla apagada, solo decodificar audio ya ronda 16%.
            val limit = when {
                !screenOn -> HIGH_CPU_SCREEN_OFF_PCT
                fg -> HIGH_CPU_FOREGROUND_PCT
                else -> HIGH_CPU_BACKGROUND_PCT
            }
            if (cpuWindow.size == HIGH_CPU_SAMPLES && cpuWindow.all { it > limit } &&
                nowWall - lastCpuAlertAt >= ALERT_COOLDOWN_MS
            ) {
                lastCpuAlertAt = nowWall
                AppLog.event(
                    LogKind.BATTERY, "CPU",
                    "CPU alta sostenida: ${cpuWindow.average().toInt()}% de un núcleo durante $HIGH_CPU_SAMPLES min ($state). " +
                        "Normal: menos de ${limit.toInt()}%.\n" +
                        "${describeAutomix()}\n" +
                        "Pantallas en ese lapso: ${describeScreens()}. Ahora: ${ScreenTracker.describe()}.\n" +
                        "Hilos que más CPU usaron (% de un núcleo, promedio): ${describeThreads()}.\n" +
                        "${describeAnimations()}\n" +
                        "Activo ahora: ${describeActive()}.",
                    key = "BATTERY|cpu|$state"
                )
            }
        }

        // --- Batería del equipo con la pantalla apagada ---
        val b = readBattery()
        if (b == null || b.charging || screenOn) {
            refLevel = b?.level ?: -1
            refWall = nowWall
            refCpu = cpu
            return
        }
        if (refLevel < 0 || b.level > refLevel) {
            refLevel = b.level
            refWall = nowWall
            refCpu = cpu
            return
        }
        val dt = nowWall - refWall
        val drop = refLevel - b.level
        if (drop >= DRAIN_MIN_POINTS && dt in 1..DRAIN_MAX_WINDOW_MS) {
            val ratePerHour = (drop * 3_600_000.0 / dt).toInt()
            val appCpu = (100.0 * (cpu - refCpu) / dt).toInt()
            AppLog.event(
                LogKind.BATTERY, "Batería",
                "La batería bajó $drop% en ${dt / 60_000} min con la pantalla apagada ($ratePerHour%/h). " +
                    "CPU de la app en ese lapso: $appCpu% de un núcleo (si es baja, el consumo viene de otra cosa). " +
                    "Última pantalla usada: ${ScreenTracker.describe()}. " +
                    "Temperatura: ${b.tempC} °C.",
                key = "BATTERY|drain"
            )
            refLevel = b.level
            refWall = nowWall
            refCpu = cpu
        } else if (dt > DRAIN_MAX_WINDOW_MS) {
            refLevel = b.level
            refWall = nowWall
            refCpu = cpu
        }
    }

    // ------------------------------------------------------------------------------------------
    //  3. Por qué murió el proceso la vez anterior
    // ------------------------------------------------------------------------------------------

    private fun scanPreviousExit() {
        try {
            val prefs = app.getSharedPreferences("applog_state", Context.MODE_PRIVATE)
            val lastSeen = prefs.getLong("last_exit_ts", 0L)
            val am = app.getSystemService(ActivityManager::class.java) ?: return
            var newest = lastSeen
            // Algunos equipos (Honor) entregan la misma muerte dos veces con milisegundos de diferencia.
            val seen = HashSet<String>()
            for (r in am.getHistoricalProcessExitReasons(null, 0, 8)) {
                if (r.timestamp <= lastSeen) continue
                newest = maxOf(newest, r.timestamp)
                val label = when (r.reason) {
                    ApplicationExitInfo.REASON_ANR -> "ANR: la app se congeló y el sistema la cerró"
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "Cierre nativo (fallo en código C/C++)"
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "El sistema cerró la app por uso excesivo de recursos (CPU o batería)"
                    ApplicationExitInfo.REASON_LOW_MEMORY -> "El sistema cerró la app por poca memoria"
                    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "Falló el arranque de la app"
                    ApplicationExitInfo.REASON_SIGNALED -> "El sistema terminó el proceso (señal ${r.status}); suele ser el ahorro de batería del fabricante"
                    ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "Cerrada porque murió un proceso del que depende"
                    else -> null
                } ?: continue
                if (!seen.add("${r.reason}|${r.status}|${r.description}|${r.timestamp / 1000}")) continue
                val detail = r.description?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
                var trace = ""
                if (r.reason == ApplicationExitInfo.REASON_ANR) {
                    try {
                        trace = r.traceInputStream?.use { it.bufferedReader().readText() } ?: ""
                    } catch (_: Throwable) {
                    }
                }
                AppLog.event(
                    LogKind.SYSTEM, "Sistema", label + detail, trace,
                    key = "SYSTEM|exit|${r.reason}|${r.timestamp}", ts = r.timestamp
                )
            }
            if (newest != lastSeen) prefs.edit().putLong("last_exit_ts", newest).apply()
        } catch (_: Throwable) {
            // Algunos equipos no entregan el historial: no pasa nada.
        }
    }
}
