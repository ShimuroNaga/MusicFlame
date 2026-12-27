package com.music.musicflame.data

import android.os.SystemClock

/**
 * Recuerda en qué pantalla está el usuario para que Ajustes > Logs pueda decir DÓNDE pasó algo (CPU alta,
 * bloqueo de la interfaz, error). Solo guarda nombres de pantalla y milisegundos: nada del contenido.
 * La pantalla se actualiza desde MainEffects (pestaña, reproductor expandido, Ajustes...) y la sección de
 * Ajustes desde SettingsScreen. Es seguro llamarlo desde cualquier hilo.
 */
object ScreenTracker {

    private val lock = Any()
    private var screen = "Inicio de la app"
    private var section: String? = null
    @Volatile private var detailText = ""

    /** Lo pone MusicPlaybackService: ¿está sonando música? (la pantalla puede no existir, p. ej. pantalla apagada). */
    @Volatile var musicPlaying = false
    private var since = SystemClock.elapsedRealtime()
    private val minute = LinkedHashMap<String, Long>()

    private val screenIds = mapOf(
        "Inicio de la app" to "scr_start", "Canciones" to "scr_songs", "Playlists" to "scr_playlists",
        "Álbumes" to "scr_albums", "YouTube" to "scr_youtube", "Mix" to "scr_mix", "IA" to "scr_ai",
        "Papelera" to "scr_trash", "Principal" to "scr_main", "Reproductor expandido" to "scr_player",
        "Ajustes" to "scr_settings", "Together" to "scr_together", "Wrapped" to "scr_wrapped", "Bienvenida" to "scr_welcome"
    )

    private fun labelLocked(): String {
        val s = section
        val name = screenIds[screen]?.let { LogText.of(it) } ?: screen
        return if (screen == "Ajustes" && s != null) "$name > ${LogText.of("sec:$s")}" else name
    }

    private fun closeSegmentLocked() {
        val now = SystemClock.elapsedRealtime()
        val label = labelLocked()
        minute[label] = (minute[label] ?: 0L) + (now - since)
        since = now
    }

    fun setScreen(name: String, detail: String = "") {
        synchronized(lock) {
            if (name != screen) {
                closeSegmentLocked()
                screen = name
            }
            detailText = detail
        }
    }

    fun setSection(name: String?) {
        synchronized(lock) {
            if (name != section) {
                closeSegmentLocked()
                section = name
            }
        }
    }

    /** "Reproductor expandido — estilo VINYL, reproduciendo". */
    fun describe(): String = synchronized(lock) {
        val d = detailText
        if (d.isBlank()) labelLocked() else "${labelLocked()} — $d"
    }

    /** Cierra el minuto actual: milisegundos pasados en cada pantalla desde la última llamada. */
    fun drainMinute(): Map<String, Long> = synchronized(lock) {
        closeSegmentLocked()
        val copy = LinkedHashMap(minute)
        minute.clear()
        copy
    }
}
