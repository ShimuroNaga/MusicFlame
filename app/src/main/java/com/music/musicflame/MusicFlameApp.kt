package com.music.musicflame

import android.app.Application
import com.music.musicflame.data.ProStatusHolder
import com.music.musicflame.data.SettingsStore

/**
 * Application de MusicFlame.
 *
 * Su única misión por ahora: arrancar la carga de los ajustes (DataStore) en segundo plano lo antes
 * posible. Application.onCreate corre antes que cualquier Activity, Service, widget, tile o receiver,
 * así que cuando alguno de ellos lee un ajuste de forma síncrona, normalmente la carga ya terminó
 * (o está a punto) y no hay "parpadeo" de tema ni lecturas de disco en el hilo principal.
 */
class MusicFlameApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Registro de errores (Ajustes > Logs): primero, para captar hasta fallos del arranque.
        com.music.musicflame.data.AppLog.init(this)
        com.music.musicflame.data.AppHealthMonitor.start(this)
        com.music.musicflame.api.AppHttp.init(this)
        SettingsStore.preload(this)
        ProStatusHolder.preload(this)
        // Cuadro flotante opcional: saber si la app está al frente y reactivarlo si estaba encendido.
        com.music.musicflame.overlay.FloatingPlayerVisibility.register(this)
        if (com.music.musicflame.data.SettingsRepository(this).isFloatingPlayerEnabled()) {
            com.music.musicflame.overlay.FloatingPlayerService.start(this)
        }
        // Una sola vez y fuera del hilo principal (lee ajustes de disco y puede tocar el PackageManager).
        kotlin.concurrent.thread(name = "icon-migration") {
            com.music.musicflame.data.AppIconManager.migrateRemovedIcon(this)
        }
        // Si la escucha siempre debía estar activa pero el sistema mató el proceso, se avisa (3 s después, por si ya se está reactivando).
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
            { com.music.musicflame.voice.wake.WakeWordService.checkStopped(this) }, 3000L
        )
    }

    // Con la interfaz oculta las carátulas solo ocupan RAM y hacen a la app candidata a que la cierren.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            com.music.musicflame.ui.components.SharedAlbumArtImageLoader.trimMemory()
        }
        if (level >= TRIM_MEMORY_BACKGROUND) {
            com.music.musicflame.data.SongArtLoader.clearCache()
        }
    }
}
