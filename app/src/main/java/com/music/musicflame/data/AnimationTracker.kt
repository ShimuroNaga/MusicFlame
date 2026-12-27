package com.music.musicflame.data

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Qué animaciones continuas corrieron, para que el aviso de CPU alta de Ajustes > Logs las nombre. */
object AnimationTracker {

    /** Cuadros que dibujó la ventana (lo suma AppHealthMonitor). */
    val frames = AtomicLong()

    // Bucles propios: vueltas desde el último drenado.
    private val ticks = ConcurrentHashMap<String, AtomicInteger>()

    // Animaciones infinitas de Compose: cuántas hay vivas y cuánto tiempo llevan.
    private class Live { var count = 0; var since = 0L; var total = 0L }
    private val live = HashMap<String, Live>()

    private val labels = mapOf(
        "Espectro de audio" to "an_spectrum", "Ecualizador" to "an_eq", "Ondas del botón" to "an_rings",
        "Letras" to "an_lyrics", "Color arcoíris" to "an_rainbow", "Chat IA" to "an_chat", "Órbita" to "an_orbita",
        "Mix" to "an_mix", "Mini player" to "an_miniplayer", "Orbe de Jarvis" to "an_orb",
        "Carga (shimmer)" to "an_shimmer", "Brillo de Experimental" to "an_glow", "Giro del vinilo" to "an_vinyl",
        "Mascota del asistente" to "an_mascot", "Flama de bienvenida" to "an_flame"
    )

    /** "Mix: rotation" → nombre traducible + el identificador técnico. */
    fun label(name: String): String {
        val base = name.substringBefore(": ")
        val rest = name.removePrefix(base)
        if (base.startsWith("Estilo de ecualizador ")) return LogText.of("an_eqstyle", base.substringAfterLast(' ')) + rest
        val id = labels[base] ?: return name
        return (if (id == "an_mix") LogText.of("scr_mix") else LogText.of(id)) + rest
    }

    fun tick(name: String) {
        ticks.getOrPut(name) { AtomicInteger() }.incrementAndGet()
    }

    @Synchronized
    fun start(name: String) {
        val l = live.getOrPut(name) { Live() }
        if (l.count++ == 0) l.since = SystemClock.elapsedRealtime()
    }

    @Synchronized
    fun stop(name: String) {
        val l = live[name] ?: return
        if (--l.count == 0) l.total += SystemClock.elapsedRealtime() - l.since
    }

    class Minute(val ticks: Map<String, Int>, val liveMs: Map<String, Long>, val frames: Long)

    @Synchronized
    fun drainMinute(): Minute {
        val now = SystemClock.elapsedRealtime()
        val ms = HashMap<String, Long>()
        for ((name, l) in live) {
            if (l.count > 0) {
                l.total += now - l.since
                l.since = now
            }
            if (l.total > 0) ms[name] = l.total
            l.total = 0
        }
        val t = HashMap<String, Int>()
        for ((name, n) in ticks) n.getAndSet(0).let { if (it > 0) t[name] = it }
        return Minute(t, ms, frames.getAndSet(0))
    }
}

/** Ponlo junto a una animación infinita: queda registrada mientras siga en pantalla. */
@Composable
fun TrackAnimation(name: String) {
    DisposableEffect(name) {
        AnimationTracker.start(name)
        onDispose { AnimationTracker.stop(name) }
    }
}
