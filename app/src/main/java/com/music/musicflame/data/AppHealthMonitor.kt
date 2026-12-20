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
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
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
            "La interfaz no respondió durante ${blockedMs / 1000} s o más",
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
        if (state != windowState || pct < 0) {
            cpuWindow.clear()
            windowState = state
        }
        if (pct >= 0) {
            cpuWindow.add(pct)
            while (cpuWindow.size > HIGH_CPU_SAMPLES) cpuWindow.removeAt(0)
            val limit = if (fg && screenOn) HIGH_CPU_FOREGROUND_PCT else HIGH_CPU_BACKGROUND_PCT
            if (cpuWindow.size == HIGH_CPU_SAMPLES && cpuWindow.all { it > limit } &&
                nowWall - lastCpuAlertAt >= ALERT_COOLDOWN_MS
            ) {
                lastCpuAlertAt = nowWall
                AppLog.event(
                    LogKind.BATTERY, "CPU",
                    "CPU alta sostenida: ${cpuWindow.average().toInt()}% de un núcleo durante $HIGH_CPU_SAMPLES min ($state). " +
                        "Normal: menos de ${limit.toInt()}%.",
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
