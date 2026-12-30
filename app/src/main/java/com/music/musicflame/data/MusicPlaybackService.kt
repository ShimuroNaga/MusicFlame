package com.music.musicflame.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.music.musicflame.R
import com.music.musicflame.audio.AutomixAnalyzer
import com.music.musicflame.audio.AutomixLibraryAnalysis
import com.music.musicflame.audio.AutomixLibraryScheduler
import com.music.musicflame.audio.AutomixModelManager
import com.music.musicflame.audio.CrossfadeFilterAudioProcessor
import com.music.musicflame.audio.ProBiquadEqualizerAudioProcessor
import com.music.musicflame.audio.Spatial8DAudioProcessor
import com.music.musicflame.audio.VolumeNormalizationAnalyzer
import com.music.musicflame.audio.VolumeNormalizationAudioProcessor
import com.music.musicflame.widget.MusicFlameVinylWidgetProvider
import com.music.musicflame.widget.MusicFlameWidgetProvider
import com.music.musicflame.widget.WidgetPrefs
import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    companion object {
        // Públicas para que MusicPlayerManager pueda pedir el audioSessionId sin duplicar strings
        const val CUSTOM_COMMAND_GET_AUDIO_SESSION_ID = "com.music.musicflame.GET_AUDIO_SESSION_ID"
        const val KEY_AUDIO_SESSION_ID = "audio_session_id"

        // TEMPORIZADOR DE APAGADO: vive en el servicio (la pantalla puede morir sin cancelarlo).
        // La pantalla manda una acción y el servicio responde con el estado (ver sleepStateBundle()).
        const val CUSTOM_COMMAND_SLEEP_TIMER = "com.music.musicflame.SLEEP_TIMER"
        const val KEY_SLEEP_ACTION = "sleep_action"
        const val KEY_SLEEP_MINUTES = "sleep_minutes"
        const val SLEEP_ACTION_START = "start"
        const val SLEEP_ACTION_END_OF_SONG = "end_of_song"
        const val SLEEP_ACTION_CANCEL = "cancel"
        const val SLEEP_ACTION_GET = "get"
        const val KEY_SLEEP_ACTIVE = "sleep_active"
        const val KEY_SLEEP_END_OF_SONG = "sleep_end_of_song"
        // SystemClock.elapsedRealtime() en el que se pausa; 0 = sin cuenta regresiva.
        const val KEY_SLEEP_DEADLINE = "sleep_deadline"

        // Cada cuánto se revisa si la línea de letra activa cambió mientras suena
        // la canción. No hace falta más precisión que esto para que el widget se
        // sienta "en vivo": las líneas LRC casi nunca duran menos de un par de
        // segundos, y actualizar el widget más seguido solo gasta batería sin
        // aportar nada perceptible.
        private const val LYRICS_TICK_INTERVAL_MS = 400L
    }

    private var mediaSession: MediaSession? = null
    lateinit var player: ExoPlayer

    // CROSSFADE (Ajustes > Canciones). Apagado por defecto; ver CrossfadeController.
    private var crossfadeController: CrossfadeController? = null

    // EFECTOS DE AUDIO
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var presetReverb: PresetReverb? = null

    // El Honor (y otros) no puede crear PresetReverb ("Cannot initialize effect engine ... Error: -3").
    // Una vez que falla se recuerda para este proceso y ya no se reintenta en cada canción / cada cola de
    // crossfade (cada intento cuesta una excepción y un registro de log).
    @Volatile private var reverbUnsupported = false

    // MEMORIA DE VALORES
    private var currentBass = 0f
    private var currentVirtualizer = 0f
    private var currentBands = floatArrayOf(0f, 0f, 0f, 0f, 0f)
    private var currentLoudness = 0f
    private var currentReverb = 0

    // ARREGLO GRATIS: guarda qué audioSessionId ya tiene los 5 efectos creados, para
    // no recrearlos (release() + constructor nuevo) en cada cambio de canción. Antes
    // onPlaybackStateChanged(STATE_READY) llamaba a initAudioEffects() en CADA
    // transición de canción, aunque el audioSessionId real de ExoPlayer casi siempre
    // es el mismo durante toda la sesión de reproducción — eso generaba un
    // micro-pop/glitch de audio en cada cambio de canción sin necesidad.
    private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    // EQ PRO (ETAPA 1 — motor biquad de 10 bandas en software, ver clase para detalle).
    // Es un AudioProcessor de Media3, así que vive DENTRO del pipeline de ExoPlayer
    // (RenderersFactory de abajo), NO junto a equalizer/bassBoost/etc de arriba, que son
    // efectos nativos de android.media.audiofx y siguen intactos para el EQ gratis de 5
    // bandas. Ahora mismo el gate está hardcodeado dentro de la propia clase para pruebas
    // (FORCE_ENABLED_FOR_TESTING); todavía NO está conectado a LicenseRepository.
    private val proEqualizerAudioProcessor = ProBiquadEqualizerAudioProcessor()
    // Normalización de volumen entre canciones (gratis, switch propio en Ajustes > Canciones).
    private val volumeNormalizationProcessor = VolumeNormalizationAudioProcessor()
    // Audio 8D + balance izq/der (gratis). Va al final de la cadena, después de la normalización.
    private val spatial8dProcessor = Spatial8DAudioProcessor()
    // Filtros del crossfade (apagados fuera del fundido): pasa-altos en el principal (la que entra)
    // y pasa-bajos en la cola (la que sale). Van al final de cada cadena.
    private val crossfadeMainFilter = CrossfadeFilterAudioProcessor(CrossfadeFilterAudioProcessor.Mode.HIGH_PASS)
    @Volatile private var crossfadeTailFilter: CrossfadeFilterAudioProcessor? = null

    // FIX "el EQ Pro se apaga/prende solo": antes la licencia se leía de ProStatusHolder, que
    // SOLO la llena la UI (MainActivity/Theme/Ajustes). Si Android recrea este servicio sin
    // abrir la app (botón de audífonos, Quick Tile, notificación, proceso reiniciado),
    // ProStatusHolder arrancaba vacío -> licencia "false" -> el EQ Pro quedaba en bypass y el
    // EQ nativo de 5 bandas se volvía a encender; al abrir la app el holder se llenaba y en la
    // siguiente canción el Pro "se reactivaba solo". Ahora el servicio lee la licencia directo
    // de LicenseRepository (SharedPreferences + cuenta de Google ya guardada), que no necesita UI.
    private val licenseRepo by lazy { LicenseRepository(applicationContext) }
    private fun isProEqLicensed(): Boolean = try {
        licenseRepo.isItemUnlocked("pro_eq_10band")
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        ProStatusHolder.isItemUnlocked("pro_eq_10band")
    }

    // ETAPA 2 — normalización de volumen: caché por canción del gain calculado, y un scope
    // propio del servicio para poder analizar canciones en segundo plano (Dispatchers.IO)
    // sin bloquear el hilo principal ni el de audio. Se cancela en onDestroy().
    private lateinit var volumeNormalizationCacheRepo: VolumeNormalizationCacheRepository

    // AUTOMIX: caché de BPM/beat por canción y el trabajo de pre-análisis en segundo plano.
    private lateinit var automixCacheRepo: AutomixCacheRepository
    private var automixJob: Job? = null
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private lateinit var sharedPrefs: SettingsStore

    // --- LETRA EN VIVO EN EL WIDGET ---
    private lateinit var lyricsRepo: LyricsRepository
    private lateinit var lyricsSettingsRepo: SettingsRepository
    private var currentParsedLyrics: ParsedLyrics = ParsedLyrics.EMPTY
    private var lyricsLoadJob: Job? = null
    private var favoriteCheckJob: Job? = null
    private var lastAppliedLyricIndex: Int = -1
    private var lyricsTickingActive = false
    private val lyricsTickHandler = Handler(Looper.getMainLooper())
    private val lyricsTickRunnable = object : Runnable {
        override fun run() {
            updateLyricLinesIfNeeded(player.currentMediaItem?.mediaId)
            lyricsTickHandler.postDelayed(this, LYRICS_TICK_INTERVAL_MS)
        }
    }

    // NOTIFICACIÓN Y ACCIONES CUSTOM
    private val CUSTOM_COMMAND_FAVORITE = "com.music.musicflame.FAVORITE"
    private val CUSTOM_COMMAND_CYCLE_MODE = "com.music.musicflame.CYCLE_MODE" // NUEVO: ÚNICO BOTÓN CÍCLICO

    // --- TEMPORIZADOR DE APAGADO ---
    private var sleepTimerJob: Job? = null
    private var sleepEndOfSong = false
    private var sleepDeadline = 0L

    private fun sleepStateBundle() = Bundle().apply {
        putBoolean(KEY_SLEEP_ACTIVE, sleepEndOfSong || sleepDeadline > 0L)
        putBoolean(KEY_SLEEP_END_OF_SONG, sleepEndOfSong)
        putLong(KEY_SLEEP_DEADLINE, sleepDeadline)
    }

    private fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepEndOfSong = false
        sleepDeadline = 0L
        // En modo "fin de canción" el crossfade se desactiva; al terminar el modo vuelve.
        CrossfadeSignal.suppressedBySleepTimer = false
    }

    private fun startSleepTimer(minutes: Int) {
        cancelSleepTimer()
        val deadline = SystemClock.elapsedRealtime() + minutes.coerceIn(1, 600) * 60_000L
        sleepDeadline = deadline
        sleepTimerJob = serviceScope.launch {
            // Se compara contra elapsedRealtime (cuenta también en suspensión) en vez de confiar en
            // un único delay largo.
            while (isActive) {
                val left = deadline - SystemClock.elapsedRealtime()
                if (left <= 0L) break
                delay(minOf(left, 1000L))
            }
            if (isActive) {
                // Primero se limpia el estado y luego se pausa, para que la pantalla que reciba el
                // cambio de reproducción lea ya el temporizador apagado.
                sleepTimerJob = null
                sleepDeadline = 0L
                player.pause()
            }
        }
    }

    private fun startSleepTimerEndOfSong() {
        cancelSleepTimer()
        sleepEndOfSong = true
        CrossfadeSignal.suppressedBySleepTimer = true
    }

    // Se llama cuando una canción termina sola (avance automático o repetir-una).
    private fun handleSongEndedForSleepTimer() {
        if (sleepEndOfSong) {
            cancelSleepTimer()
            player.pause()
        }
    }

    private var isCurrentSongFavorite = false
    private val favoritesRepo by lazy { FavoritesRepository(applicationContext) }


    // Favoritos cambiados desde la app (corazón del reproductor, listas...): refresca el corazón de la
    // notificación al instante. Si el cambio lo hizo este mismo servicio, el resultado es idéntico (inofensivo).
    private val favoritesChangeListener = FavoritesChangeListener {
        if (::player.isInitialized) checkIfCurrentSongIsFavorite()
    }

    // RECEPTOR DEL "MISIL" DE DATOS DESDE LA UI
    private val eqUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "com.music.musicflame.UPDATE_EQ") {
                // AUTOMIX: el switch de Ajustes avisa por aquí (no cuesta nada si no viene el extra).
                if (intent.getBooleanExtra("automix_changed", false)) onAutomixSettingChanged()
                if (intent.hasExtra("bass_boost")) {
                    currentBass = intent.getFloatExtra("bass_boost", 0f)
                    currentVirtualizer = intent.getFloatExtra("virtualizer", 0f)
                    currentLoudness = intent.getFloatExtra("loudness", 0f)
                    currentReverb = intent.getIntExtra("reverb", 0)

                    for (i in 0 until 5) {
                        currentBands[i] = intent.getFloatExtra("eq_band_$i", 0f)
                    }
                }
                // EQ PRO: el bypass A/B ya NO viaja como extra del intent (se perdía al
                // reiniciar el servicio); ProEqualizerDialog lo guarda en SharedPreferences
                // ("pro_eq_bypass") y syncProEqualizerState() de abajo lo lee de ahí.
                // Se llama SIEMPRE (venga de cualquiera de los dos diálogos), porque cualquiera
                // de los dos puede afectar si el nativo de 5 bandas debe apagarse (modo
                // exclusivo del Pro) y porque no cuesta nada releer 10 floats de SharedPreferences.
                syncProEqualizerState()
                applyAudioSettings()
            }
        }
    }

    // RECEPTOR DE DESCONEXIÓN DE AUDÍFONOS/BLUETOOTH (pausa automática)
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                val pauseOnDisconnect = sharedPrefs.getBoolean("pause_on_disconnect", true)
                if (pauseOnDisconnect && player.isPlaying) {
                    player.pause()
                }
            }
        }
    }

    // RECEPTOR DE PANTALLA APAGADA/ENCENDIDA (ahorro de batería del widget Vinilo).
    /**
     * EQ PRO (ETAPA 1): RenderersFactory propia que reemplaza el AudioSink por defecto de
     * ExoPlayer por uno que incluye a proEqualizerAudioProcessor en su cadena de
     * AudioProcessors. Esto es lo único que hace falta para que Media3 empiece a pasar el
     * PCM real por nuestros filtros biquad antes de mandarlo al AudioTrack del sistema.
     *
     * No toca nada de los efectos nativos (equalizer/bassBoost/virtualizer/loudnessEnhancer/
     * presetReverb) que siguen enganchados por audioSessionId más abajo — ambos caminos
     * conviven: los nativos actúan a nivel de audioSessionId/hardware, este actúa antes,
     * a nivel de los bytes PCM dentro de ExoPlayer.
     */
    private fun buildProEqRenderersFactory(): RenderersFactory {
        return object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(proEqualizerAudioProcessor, volumeNormalizationProcessor, spatial8dProcessor, crossfadeMainFilter))
                    .build()
            }
        }
    }

    /**
     * CROSSFADE: RenderersFactory para el reproductor "cola" (el que toca el final de la canción
     * que sale). Usa la MISMA cadena que el principal (EQ Pro -> normalización -> 8D), pero con
     * instancias NUEVAS: los procesadores guardan estado y no se pueden compartir entre dos
     * players. Se configuran con los ajustes actuales, con el gain de normalización de la
     * canción que está sonando y con la fase del 8D del principal (para que el paneo no salte).
     */
    private fun buildTailRenderersFactory(): RenderersFactory {
        val tailEq = ProBiquadEqualizerAudioProcessor().apply {
            setProLicensed(isProEqLicensed())
            setBypassed(sharedPrefs.getBoolean("pro_eq_bypass", false))
            for (i in 0 until ProBiquadEqualizerAudioProcessor.BAND_COUNT) {
                setBandGainDb(i, sharedPrefs.getFloat("pro_eq_band_$i", 0f))
            }
            setPreAmpGainDb(sharedPrefs.getFloat("pro_eq_preamp", 0f))
        }
        val tailNorm = VolumeNormalizationAudioProcessor().apply {
            // Ajuste manual de volumen de la cola (Ajustes > Canciones > Diagnóstico, dB): sirve para
            // igualar su volumen al del principal si en este celular suena distinto.
            val trimDb = sharedPrefs.getFloat("crossfade_tail_gain_db", 0f)
            val normEnabled = sharedPrefs.getBoolean("volume_normalization_enabled", false)
            setEnabled(normEnabled || trimDb != 0f)
            // CORRECCIÓN BAJÓN AL INICIO: antes se usaba volumeNormalizationProcessor.currentGainDb(),
            // que devuelve 0 si la normalización todavía está analizando la canción actual
            // (applyVolumeNormalizationForCurrentSong lanzó la corutina pero aún no terminó).
            // Ahora se lee el gain DIRECTAMENTE del caché con la ruta de la canción que sale:
            // si ya está en caché (caso habitual) la cola arranca exactamente igual que el principal;
            // si no está en caché, ambos están en 0 dB, así que tampoco hay diferencia.
            val tailSongPath = player.currentMediaItem?.mediaId?.toLongOrNull()
                ?.let { SongLibraryHolder.findById(it)?.path }
            val cachedGainDb = if (normEnabled && tailSongPath != null) {
                volumeNormalizationCacheRepo.get(tailSongPath) ?: 0f
            } else {
                0f
            }
            setGainDb(cachedGainDb + trimDb)
        }
        val tailSpatial = Spatial8DAudioProcessor().apply {
            setEnabled(sharedPrefs.getBoolean("audio8d_enabled", false))
            setPeriodSeconds(
                sharedPrefs.getFloat("audio8d_period_s", Spatial8DAudioProcessor.DEFAULT_PERIOD_SECONDS)
            )
            setDepth(sharedPrefs.getFloat("audio8d_depth", Spatial8DAudioProcessor.DEFAULT_DEPTH))
            setBalance(sharedPrefs.getFloat("audio8d_balance", 0f))
            adoptPhase(spatial8dProcessor.currentPhase())
        }
        val tailFilter = CrossfadeFilterAudioProcessor(CrossfadeFilterAudioProcessor.Mode.LOW_PASS)
        crossfadeTailFilter = tailFilter
        return object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(tailEq, tailNorm, tailSpatial, tailFilter))
                    .build()
            }
        }
    }

    /**
     * Sincroniza el motor del EQ Pro (proEqualizerAudioProcessor) con el estado real:
     * - Licencia: ProStatusHolder.isItemUnlocked("pro_eq_10band") (mismo holder reactivo que ya usa el resto
     *   de la app — Theme.kt, FullScreenPlayer.kt, SettingsScreen.kt — para saber si el Pro
     *   está desbloqueado; MainActivity/SettingsScreen ya lo mantienen al día con
     *   ProStatusHolder.refresh() cada vez que cambia login o licencia).
     * - Las 10 bandas y el pre-amp, leídos de SharedPreferences (mismas keys que guarda
     *   ProEqualizerDialog antes de mandar el broadcast "UPDATE_EQ").
     * Se llama al arrancar el servicio, en cada cambio de canción, y cada vez que llega el
     * broadcast de actualización de EQ (venga del diálogo gratis o del Pro).
     */
    private fun syncProEqualizerState() {
        proEqualizerAudioProcessor.setProLicensed(isProEqLicensed())
        // El A/B ahora se GUARDA ("pro_eq_bypass"): antes vivía solo en memoria y se perdía
        // (volvía a "con EQ") cada vez que se reiniciaba el servicio o se reabría el diálogo.
        proEqualizerAudioProcessor.setBypassed(sharedPrefs.getBoolean("pro_eq_bypass", false))
        for (i in 0 until ProBiquadEqualizerAudioProcessor.BAND_COUNT) {
            proEqualizerAudioProcessor.setBandGainDb(i, sharedPrefs.getFloat("pro_eq_band_$i", 0f))
        }
        proEqualizerAudioProcessor.setPreAmpGainDb(sharedPrefs.getFloat("pro_eq_preamp", 0f))
        // Normalización de volumen: independiente del Pro. Si el usuario acaba de prenderla o
        // apagarla en Ajustes, esto lo recoge en el siguiente cambio de canción o broadcast.
        val normEnabled = sharedPrefs.getBoolean("volume_normalization_enabled", false)
        val wasEnabled = normalizationWasEnabled
        volumeNormalizationProcessor.setEnabled(normEnabled)
        if (normEnabled && !wasEnabled && ::player.isInitialized) applyVolumeNormalizationForCurrentSong()
        normalizationWasEnabled = normEnabled
        syncSpatial8dState()
    }

    /** Audio 8D y balance: lee los ajustes guardados por Audio8DDialog (mismas SharedPreferences). */
    private fun syncSpatial8dState() {
        spatial8dProcessor.setEnabled(sharedPrefs.getBoolean("audio8d_enabled", false))
        spatial8dProcessor.setPeriodSeconds(
            sharedPrefs.getFloat("audio8d_period_s", Spatial8DAudioProcessor.DEFAULT_PERIOD_SECONDS)
        )
        spatial8dProcessor.setDepth(
            sharedPrefs.getFloat("audio8d_depth", Spatial8DAudioProcessor.DEFAULT_DEPTH)
        )
        spatial8dProcessor.setBalance(sharedPrefs.getFloat("audio8d_balance", 0f))
    }

    // SOLO DIAGNÓSTICO (la UI lo muestra únicamente a la cuenta dueña, bajo "Normalizar
    // volumen" en Ajustes > Canciones): deja escrito qué ajuste lleva la canción actual.
    private fun publishNormalizationStatus(status: String) {
        val title = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
        val text = if (title.isNotEmpty()) "$status · $title" else status
        sharedPrefs.edit().putString("volume_normalization_status", text).apply()
    }

    private fun formatGainDb(gainDb: Float): String =
        String.format(java.util.Locale.US, "%+.1f dB", gainDb)

    // Último valor visto del switch, para disparar el análisis al instante cuando se prende.
    private var normalizationWasEnabled = false

    /**
     * true si el EQ Pro debe tener el escenario COMPLETO para él solo: el usuario tiene Pro
     * desbloqueado Y dejó activado el "Modo PRO exclusivo" (por default sí, ver
     * ProEqualizerDialog). En ese caso el Equalizer NATIVO de 5 bandas se apaga por completo
     * en applyAudioSettings() — de lo contrario ambos quedarían sumándose (el nativo de 5
     * bandas del usuario + las 10 bandas del Pro encima), lo cual además de sonar raro hace
     * más difícil notar el efecto real del Pro por separado.
     */
    private fun isProExclusiveModeActive(): Boolean =
        isProEqLicensed() && sharedPrefs.getBoolean("pro_eq_exclusive", true)

    /**
     * ETAPA 2 — aplica (o dispara el cálculo de) el gain de normalización de volumen de la
     * canción que acaba de empezar a sonar (solo si el switch "Normalizar volumen" está activo).
     *
     * Si ya está en caché, se aplica de inmediato (sin ningún trabajo de fondo). Si no está
     * en caché, se deja el EQ Pro en 0 dB de normalización mientras se analiza en segundo
     * plano (Dispatchers.IO) — esto evita que la canción nueva arranque con el gain de la
     * canción ANTERIOR pegado encima por error. En cuanto el análisis termina, se guarda en
     * caché y se aplica en caliente, PERO solo si para entonces la canción actual sigue
     * siendo la misma que arrancó el análisis (si el usuario ya cambió de canción, el
     * resultado se guarda para la próxima vez que suene y no se aplica a la que está sonando
     * ahora — evitaría "pisarle" su propio gain).
     */
    private fun applyVolumeNormalizationForCurrentSong() {
        val normEnabled = sharedPrefs.getBoolean("volume_normalization_enabled", false)
        normalizationWasEnabled = normEnabled
        volumeNormalizationProcessor.setEnabled(normEnabled)
        if (!normEnabled) {
            volumeNormalizationProcessor.setGainDb(0f)
            publishNormalizationStatus("Apagado")
            return
        }
        val songId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val filePath = SongLibraryHolder.findById(songId)?.path
        if (filePath.isNullOrEmpty()) return

        val cachedGainDb = volumeNormalizationCacheRepo.get(filePath)
        if (cachedGainDb != null) {
            volumeNormalizationProcessor.setGainDb(cachedGainDb)
            publishNormalizationStatus("Ajuste ${formatGainDb(cachedGainDb)} (guardado)")
            return
        }

        volumeNormalizationProcessor.setGainDb(0f)
        publishNormalizationStatus("Analizando…")

        serviceScope.launch {
            // CROSSFADE: no decodificar hasta 30 s de audio en pleno fundido (competía por CPU con
            // los dos reproductores y se oía una traba). Se espera a que termine la mezcla (con tope
            // de 15 s por seguridad) y el análisis corre con prioridad de fondo.
            var waitedMs = 0L
            while (CrossfadeSignal.fadeActive && waitedMs < 15_000L) {
                kotlinx.coroutines.delay(250)
                waitedMs += 250
            }
            val gainDb = withContext(Dispatchers.IO) {
                val tid = android.os.Process.myTid()
                val oldPriority = android.os.Process.getThreadPriority(tid)
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                try {
                    VolumeNormalizationAnalyzer.analyze(filePath)
                } finally {
                    try {
                        if (android.os.Process.myTid() == tid) android.os.Process.setThreadPriority(oldPriority)
                    } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);
                    }
                }
            }

            val stillSameSong = player.currentMediaItem?.mediaId?.toLongOrNull() == songId
            if (gainDb == null) {
                if (stillSameSong) publishNormalizationStatus("No se pudo analizar el archivo")
                return@launch
            }

            volumeNormalizationCacheRepo.set(filePath, gainDb)

            if (stillSameSong) {
                volumeNormalizationProcessor.setGainDb(gainDb)
                publishNormalizationStatus("Ajuste ${formatGainDb(gainDb)} (nuevo)")
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // AUTOMIX: pre-análisis de BPM/beat en segundo plano
    // ---------------------------------------------------------------------------------------

    /** Al arrancar el servicio: si AutoMix está activo, baja el modelo (una vez) y calienta el caché fuera del hilo principal. */
    private fun warmUpAutomix() {
        if (!sharedPrefs.getBoolean("automix_enabled", false)) return
        // Pre-análisis de toda la biblioteca solo mientras carga (idempotente: KEEP no reinicia el periodo).
        AutomixLibraryScheduler.update(applicationContext, true)
        serviceScope.launch {
            withContext(Dispatchers.IO) { automixCacheRepo.countAnalyzed() } // parsea el JSON ya, no en el tick del fundido
            AutomixModelManager.ensureModel(applicationContext)
        }
    }

    /** El switch de AutoMix cambió en Ajustes. */
    private fun onAutomixSettingChanged() {
        if (sharedPrefs.getBoolean("automix_enabled", false)) {
            warmUpAutomix()
            scheduleAutomixAnalysis()
        } else {
            automixJob?.cancel()
            AutomixLibraryAnalysis.cancel() // el botón "Analizar biblioteca completa" también se detiene
            AutomixLibraryScheduler.update(applicationContext, false)
        }
    }

    private fun automixPathOf(item: MediaItem?): String? =
        item?.mediaId?.toLongOrNull()
            ?.let { SongLibraryHolder.findById(it)?.path }
            ?.takeIf { it.isNotEmpty() }

    /**
     * Analiza en segundo plano la canción que suena y la SIGUIENTE (el fundido necesita los datos de
     * las dos, y la siguiente aún no ha sonado nunca). Si ya hay datos (aunque sean de baja confianza
     * o un intento fallido) no hace nada; si hay un fundido en curso, espera a que termine.
     */
    private fun scheduleAutomixAnalysis() {
        if (!sharedPrefs.getBoolean("automix_enabled", false)) return
        if (!::player.isInitialized) return
        val currentPath = automixPathOf(player.currentMediaItem)
        val nextIndex = player.nextMediaItemIndex
        val nextPath = if (nextIndex != C.INDEX_UNSET) automixPathOf(player.getMediaItemAt(nextIndex)) else null

        automixJob?.cancel()
        automixJob = serviceScope.launch {
            publishAutomixDiag(currentPath, nextPath)
            for (path in listOfNotNull(currentPath, nextPath).distinct()) {
                if (withContext(Dispatchers.IO) { automixCacheRepo.has(path) }) continue
                var waitedMs = 0L
                while (CrossfadeSignal.fadeActive && waitedMs < 15_000L) {
                    kotlinx.coroutines.delay(250)
                    waitedMs += 250
                }
                // analyze() corre en IO con prioridad de fondo y nunca lanza (salvo cancelación).
                val data = AutomixAnalyzer.analyze(path, applicationContext)
                // Si se canceló (el usuario saltó de canción), no es un fallo del archivo: no se marca.
                if (coroutineContext[Job]?.isActive == false) return@launch
                when {
                    data != null -> automixCacheRepo.set(path, data)
                    // Falló con el modelo ya disponible: se anota para no reintentar en cada reproducción.
                    AutomixModelManager.isReady(applicationContext) && !AutomixAnalyzer.canRetry(path) -> automixCacheRepo.set(path, AutomixData.UNUSABLE)
                }
                publishAutomixDiag(currentPath, nextPath)
            }
        }
    }

    /** Escribe "BPM|confianza%" de la actual y la siguiente para la línea de diagnóstico de Ajustes. */
    private fun publishAutomixDiag(currentPath: String?, nextPath: String?) {
        fun fmt(path: String?): String {
            val d = path?.let { automixCacheRepo.get(it) } ?: return ""
            return String.format(java.util.Locale.US, "%.1f|%d", d.bpm, (d.confidence * 100).toInt())
        }
        try {
            sharedPrefs.edit()
                .putString("automix_diag_current", fmt(currentPath))
                .putString("automix_diag_next", fmt(nextPath))
                .apply()
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
        }
    }

    // ACTION_SCREEN_OFF/ON son "implicit broadcasts": Android ya no los entrega a
    // receivers declarados en el Manifest desde la API 26, así que SÍ o SÍ hay que
    // registrarlos así, en runtime, igual que noisyReceiver de arriba.
    // Con la pantalla apagada nadie ve el widget, así que no se repinta por cada línea de letra
    // (cada repintado decodifica/recorta/envía la carátula). Se refresca una vez al encender.
    @Volatile private var isScreenOn = true

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    stopLyricsTicking()
                    MusicFlameVinylWidgetProvider.onScreenStateChanged(this@MusicPlaybackService, isScreenOnNow = false)
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    MusicFlameVinylWidgetProvider.onScreenStateChanged(this@MusicPlaybackService, isScreenOnNow = true)
                    startLyricsTickingIfNeeded()
                    updateLyricLinesIfNeeded(player.currentMediaItem?.mediaId, force = true)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        sharedPrefs = SettingsStore.get(this)
        lyricsRepo = LyricsRepository(this)
        lyricsSettingsRepo = SettingsRepository(this)
        volumeNormalizationCacheRepo = VolumeNormalizationCacheRepository(this)
        automixCacheRepo = AutomixCacheRepository(this)
        syncProEqualizerState()

        // Cargar valores iniciales
        currentBass = sharedPrefs.getFloat("bass_boost", 0f)
        currentVirtualizer = sharedPrefs.getFloat("virtualizer", 0f)
        currentLoudness = sharedPrefs.getFloat("loudness_enhancer", 0f)
        currentReverb = sharedPrefs.getInt("reverb_preset", 0)

        for (i in 0 until 5) {
            currentBands[i] = sharedPrefs.getFloat("eq_band_$i", 0f)
        }

        val filter = IntentFilter("com.music.musicflame.UPDATE_EQ")
        registerReceiver(eqUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)

        // Registro del receiver de "audio ruidoso" (desconexión de Bluetooth/audífonos).
        // Este SÍ debe registrarse SIN Context.RECEIVER_NOT_EXPORTED, porque
        // ACTION_AUDIO_BECOMING_NOISY lo dispara el propio sistema Android, no nuestra app.
        val noisyFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        registerReceiver(noisyReceiver, noisyFilter)

        // Registro del receiver de pantalla apagada/encendida (mismo motivo que
        // noisyReceiver: son broadcasts del propio sistema, sin NOT_EXPORTED).
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        isScreenOn = (getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)?.isInteractive ?: true
        registerReceiver(screenStateReceiver, screenFilter)
        FavoritesRepository.addOnChangeListener(favoritesChangeListener)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this, buildProEqRenderersFactory())
            .setAudioAttributes(audioAttributes, true)
            .build()

        // Fundido entre canciones: solo actúa si el usuario lo activó en Ajustes > Canciones.
        crossfadeController = CrossfadeController(
            context = this,
            player = player,
            settings = sharedPrefs,
            tailRenderersFactory = { buildTailRenderersFactory() },
            tailEffectsFactory = { session -> createTailEffects(session) },
            mainFilter = crossfadeMainFilter,
            tailFilterProvider = { crossfadeTailFilter },
            automixEnabled = { sharedPrefs.getBoolean("automix_enabled", false) },
            automixCacheRepo = automixCacheRepo
        )
        warmUpAutomix()

        // Listener para actualizar efectos y refrescar la notificación si el estado cambia por otro medio
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                // Solo recrear los efectos si el audioSessionId realmente cambió.
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != currentAudioSessionId) {
                    initAudioEffects(audioSessionId)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val sessionId = player.audioSessionId
                    // Antes esto se disparaba en CADA canción porque STATE_READY se repite en
                    // cada transición, aunque el sessionId no cambie. Ahora solo recrea los
                    // efectos la primera vez (o si de verdad cambió); en canciones siguientes
                    // con el mismo sessionId, los efectos ya existentes se reutilizan tal cual.
                    if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != currentAudioSessionId) {
                        initAudioEffects(sessionId)
                    }
                }
            }

            // NUEVO: sin esto, cualquier error de reproducción (archivo corrupto, borrado
            // del disco pero todavía indexado en MediaStore, permiso de lectura revocado,
            // formato no soportado por el decoder del celular, hipo de I/O, etc.) dejaba a
            // ExoPlayer trabado en STATE_IDLE para siempre: la música se detenía y no había
            // forma de que la app se recuperara sola — se sentía como que "se cierra sola".
            // Ahora, ante un error, saltamos automáticamente a la siguiente canción de la
            // cola (o volvemos al principio si estábamos en la última) en vez de quedarnos
            // trabados esperando un toque manual que nunca iba a arreglar nada por sí solo.
            override fun onPlayerError(error: PlaybackException) {
                error.printStackTrace()
                com.music.musicflame.data.AppLog.error(com.music.musicflame.data.LogText.of("tag_player"), com.music.musicflame.data.LogText.of("e_playback", error.errorCodeName), error)
                when {
                    player.hasNextMediaItem() -> {
                        player.seekToNextMediaItem()
                        player.prepare()
                        player.play()
                    }
                    player.mediaItemCount > 1 -> {
                        // Era la última de la cola (sin repetir): volvemos al principio en
                        // vez de quedarnos parados justo ahí.
                        player.seekTo(0, 0)
                        player.prepare()
                        player.play()
                    }
                    else -> {
                        // Cola de una sola canción y es la que falló: no hay a dónde saltar.
                        // Dejamos el player preparado para que un toque de Play reintente en
                        // vez de quedar en un estado roto sin remedio.
                        player.prepare()
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                super.onMediaItemTransition(mediaItem, reason)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    handleSongEndedForSleepTimer()
                }
                checkIfCurrentSongIsFavorite()
                syncWidgetState()
                loadLyricsForCurrentSong()
                applyVolumeNormalizationForCurrentSong()
                scheduleAutomixAnalysis()
                // Barato (un boolean + 11 floats de SharedPreferences) y cubre el caso de
                // que la licencia se haya activado a media sesión sin pasar por el broadcast
                // UPDATE_EQ (ej. justo después de validar una key nueva en Ajustes).
                // CROSSFADE: en pleno fundido NO se tocan los efectos nativos (graves, virtualizer,
                // reverb, EQ). Comparten la sesión de audio con la cola, y volver a mandarles sus
                // valores justo al arrancar el mezclado reconfigura la cadena de efectos del sistema
                // y se oye como una traba de varios segundos. Si el usuario cambia un ajuste, le
                // llega por el broadcast UPDATE_EQ, así que no se pierde nada.
                if (!CrossfadeSignal.fadeActive) {
                    syncProEqualizerState()
                    applyAudioSettings()
                }

                // (Se quitó el refuerzo con postDelayed: checkIfCurrentSongIsFavorite() ya manda
                // el layout, y mandarlo dos veces provocaba parpadeos del orden de botones.
                // El orden estable ahora lo garantiza AlwaysNavigablePlayer.)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                ScreenTracker.musicPlaying = isPlaying
                syncWidgetState()
                if (isPlaying) startLyricsTickingIfNeeded() else stopLyricsTicking()
            }

            // NUEVO: única enganchada real que hace falta para la letra en vivo del
            // widget. El tick periódico de arriba cubre el avance normal de la
            // canción, pero no reacciona a saltos (el usuario arrastra la barra de
            // progreso, toca una línea de la letra en FullScreenPlayer, o un
            // "repetir una" reinicia la posición a 0): onPositionDiscontinuity SÍ
            // se dispara siempre en esos casos, así que lo usamos para resincronizar
            // la línea activa al instante en vez de esperar hasta 400ms.
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                // Respaldo para "repetir una", donde onMediaItemTransition no siempre llega.
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) handleSongEndedForSleepTimer()
                updateLyricLinesIfNeeded(player.currentMediaItem?.mediaId, force = true)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                mediaSession?.setCustomLayout(getCustomLayout())
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                mediaSession?.setCustomLayout(getCustomLayout())
            }
        })

        mediaSession = MediaSession.Builder(this, AlwaysNavigablePlayer(player))
            .setCallback(CustomMediaSessionCallback())
            // Layout correcto desde la primera lectura del sistema
            .setCustomLayout(getCustomLayout())
            // ARREGLO carátula en la notificación: sin este BitmapLoader, Media3
            // intenta cargar directamente la Uri "de fábrica" de MediaStore por
            // álbum (deprecada en Android 10+) y falla en silencio. Ver
            // SongArtBitmapLoader/SongArtLoader para el detalle del fallback.
            .setBitmapLoader(SongArtBitmapLoader(this))
            .build()

        // Registramos el proveedor de notificación personalizado (ver la clase
        // OrderedMediaNotificationProvider al final del archivo) para fijar el orden
        // exacto de los botones: Cíclico - Anterior - Play/Pausa - Siguiente - Favorito.
        setMediaNotificationProvider(OrderedMediaNotificationProvider(this))
    }

    /**
     * Escribe el estado actual (canción + play/pause) en el "buzón" que lee el widget
     * de home screen, y le pide que se repinte. Barato de llamar: si el usuario no tiene
     * el widget añadido, refreshAllWidgets() no hace nada.
     */
    private fun syncWidgetState() {
        val mediaItem = player.currentMediaItem
        val hasSong = mediaItem != null
        val metadata = mediaItem?.mediaMetadata

        WidgetPrefs.save(
            context = this,
            hasSong = hasSong,
            title = metadata?.title?.toString() ?: "",
            artist = metadata?.artist?.toString() ?: "",
            albumArtUri = metadata?.artworkUri?.toString(),
            isPlaying = player.isPlaying,
            mediaId = mediaItem?.mediaId
        )
        MusicFlameWidgetProvider.refreshAllWidgets(this)

        // Widget de amigos: solo envía algo si el usuario activó "compartir lo que escucho".
        com.music.musicflame.friends.FriendsRepository.onPlayback(
            this,
            metadata?.title?.toString().orEmpty(),
            metadata?.artist?.toString().orEmpty(),
            player.isPlaying,
            player.currentPosition
        )

        // Widget "Vinilo" (catálogo cosmético punto 5): mismo punto de enganche,
        // pinta el estado y arranca/detiene el giro del disco según corresponda.
        MusicFlameVinylWidgetProvider.onPlaybackStateChanged(
            context = this,
            isPlaying = player.isPlaying,
            hasSong = hasSong,
            albumArtUri = metadata?.artworkUri?.toString(),
            mediaId = mediaItem?.mediaId
        )
    }

    /**
     * Carga y parsea la letra guardada de la canción que acaba de empezar a
     * sonar (lectura local, LyricsRepository ya la resolvió de antemano vía
     * LyricsView/scanLibrary; acá NO se busca online, solo se lee lo que ya
     * hay guardado). Si no hay letra o no está sincronizada, deja
     * currentParsedLyrics vacía y el widget simplemente sigue mostrando el
     * nombre del artista como siempre.
     */
    private fun loadLyricsForCurrentSong() {
        val mediaItem = player.currentMediaItem
        val mediaId = mediaItem?.mediaId
        val songId = mediaId?.toLongOrNull()

        lastAppliedLyricIndex = -1
        WidgetPrefs.clearLyricsLines(this)
        stopLyricsTicking()
        currentParsedLyrics = ParsedLyrics.EMPTY

        // Leer el mapa de letras y parsear LRC puede tardar bastante en bibliotecas grandes.
        // El cambio de MediaItem ocurre durante el crossfade, así que el trabajo va a IO.
        lyricsLoadJob?.cancel()
        lyricsLoadJob = serviceScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                songId?.let { id ->
                    lyricsRepo.getLyrics(id)?.let { stored -> LyricsParser.parse(stored.raw) }
                } ?: ParsedLyrics.EMPTY
            }
            if (player.currentMediaItem?.mediaId != mediaId) return@launch
            currentParsedLyrics = parsed
            updateLyricLinesIfNeeded(mediaId, force = true)
            if (player.isPlaying) startLyricsTickingIfNeeded()
        }
    }

    /**
     * Recalcula la línea activa para la posición actual de reproducción y, si
     * cambió (o si [force]), la guarda para el widget junto con hasta 2 líneas
     * siguientes de contexto. No hace nada si la letra no está sincronizada,
     * si el usuario apagó "Letra en el widget" en Ajustes, o si no hay ningún
     * widget añadido (barato de llamar siempre desde el tick y desde
     * onPositionDiscontinuity).
     */
    private fun updateLyricLinesIfNeeded(mediaId: String?, force: Boolean = false) {
        if (mediaId == null) return
        if (!currentParsedLyrics.isSynced || currentParsedLyrics.lines.isEmpty()) return
        if (!lyricsSettingsRepo.isLyricsInWidgetEnabled()) return
        if (!MusicFlameWidgetProvider.hasWidgets(this)) return
        if (!isScreenOn && !force) return

        val activeIndex = currentParsedLyrics.activeIndex(player.currentPosition)
        if (!force && activeIndex == lastAppliedLyricIndex) return
        lastAppliedLyricIndex = activeIndex

        // Antes de la primera marca de tiempo (activeIndex == -1) mostramos las
        // primeras líneas igual, para que el widget no se quede vacío desde el
        // segundo 0 de la canción.
        // Antes solo se generaban 3 líneas (lo único que consumían wide/compact).
        // Ahora se generan hasta WidgetPrefs.MAX_LYRICS_CONTEXT_LINES para que la
        // variante cuadrada tenga contexto de sobra; wide/compact no cambian en
        // nada porque solo leen lines[0..2] como siempre.
        val startIndex = if (activeIndex >= 0) activeIndex else 0
        val lines = (startIndex until startIndex + WidgetPrefs.MAX_LYRICS_CONTEXT_LINES)
            .mapNotNull { currentParsedLyrics.lines.getOrNull(it)?.text }

        WidgetPrefs.saveLyricsLines(this, mediaId, lines)
        MusicFlameWidgetProvider.refreshAllWidgets(this)
    }

    /** Arranca el tick de 400ms SOLO si de verdad hace falta (barato de llamar seguido). */
    private fun startLyricsTickingIfNeeded() {
        if (lyricsTickingActive) return
        if (!isScreenOn) return
        if (!player.isPlaying) return
        if (!currentParsedLyrics.isSynced || currentParsedLyrics.lines.isEmpty()) return
        if (!lyricsSettingsRepo.isLyricsInWidgetEnabled()) return
        if (!MusicFlameWidgetProvider.hasWidgets(this)) return

        lyricsTickingActive = true
        lyricsTickHandler.postDelayed(lyricsTickRunnable, LYRICS_TICK_INTERVAL_MS)
    }

    private fun stopLyricsTicking() {
        if (!lyricsTickingActive) return
        lyricsTickingActive = false
        lyricsTickHandler.removeCallbacks(lyricsTickRunnable)
    }

    private fun checkIfCurrentSongIsFavorite() {
        val currentMediaId = player.currentMediaItem?.mediaId ?: run {
            isCurrentSongFavorite = false
            return
        }
        val songId = currentMediaId.toLongOrNull()

        // FavoritesRepository.awaitLoaded() puede esperar hasta 3 s durante su migración inicial.
        // Consultarlo en IO evita trabar el inicio audible del crossfade.
        favoriteCheckJob?.cancel()
        favoriteCheckJob = serviceScope.launch {
            val isFavorite = withContext(Dispatchers.IO) {
                songId != null && favoritesRepo.isFavorite(songId)
            }
            if (player.currentMediaItem?.mediaId != currentMediaId) return@launch
            isCurrentSongFavorite = isFavorite
            mediaSession?.setCustomLayout(getCustomLayout())
        }
    }

    // --- LÓGICA DE LA NOTIFICACIÓN Y BOTONES EN 2DO PLANO ---
    private inner class CustomMediaSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val connectionResult = super.onConnect(session, controller)

            // El servicio está exportado, así que cualquier app puede conectarse. Los controladores de
            // confianza (esta app y sus widgets, la notificación, el sistema, Android Auto) tienen todo;
            // el resto solo puede reproducir/pausar/saltar/buscar y leer el estado: sin cambiar la cola
            // ni lanzar nuestros comandos personalizados.
            // OJO: ControllerInfo.isTrusted en Media3 solo es true con MEDIA_CONTENT_CONTROL o un
            // listener de notificaciones habilitado; la PROPIA app NO cuenta, así que su
            // MediaController quedaba como "no confiable" y perdía SET_MEDIA_ITEM/CHANGE_MEDIA_ITEMS:
            // setMediaItems() se ignoraba en silencio y tocar una canción no hacía nada. El uid lo
            // fija el sistema (Binder) y no se puede falsificar, a diferencia del nombre de paquete.
            val isOwnApp = controller.uid == android.os.Process.myUid()
            val trusted = isOwnApp || controller.isTrusted ||
                session.isMediaNotificationController(controller) ||
                session.isAutomotiveController(controller) ||
                session.isAutoCompanionController(controller)
            if (!trusted) {
                val limited = connectionResult.availablePlayerCommands.buildUpon()
                    .removeAll(
                        Player.COMMAND_SET_MEDIA_ITEM,
                        Player.COMMAND_CHANGE_MEDIA_ITEMS,
                        Player.COMMAND_SET_SHUFFLE_MODE,
                        Player.COMMAND_SET_REPEAT_MODE,
                        Player.COMMAND_SET_SPEED_AND_PITCH,
                        Player.COMMAND_SET_VOLUME,
                        Player.COMMAND_SET_PLAYLIST_METADATA,
                        Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS,
                        Player.COMMAND_RELEASE
                    )
                    .build()
                return MediaSession.ConnectionResult.accept(SessionCommands.EMPTY, limited)
            }

            // Declaramos nuestros comandos personalizados actualizados
            val sessionCommands = connectionResult.availableSessionCommands.buildUpon()
                .add(SessionCommand(CUSTOM_COMMAND_FAVORITE, Bundle.EMPTY))
                .add(SessionCommand(CUSTOM_COMMAND_CYCLE_MODE, Bundle.EMPTY))
                .add(SessionCommand(CUSTOM_COMMAND_GET_AUDIO_SESSION_ID, Bundle.EMPTY))
                .add(SessionCommand(CUSTOM_COMMAND_SLEEP_TIMER, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.accept(
                sessionCommands,
                connectionResult.availablePlayerCommands
            )
        }

        override fun onPostConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ) {
            session.setCustomLayout(controller, getCustomLayout())
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            // NUEVO: el visualizador de audio en la UI necesita el audioSessionId real de
            // ExoPlayer para engancharse con android.media.audiofx.Visualizer. El MediaController
            // no expone esta propiedad (no es parte de la interfaz Player genérica), así que se
            // la mandamos como un comando de sesión aparte, con return inmediato.
            if (customCommand.customAction == CUSTOM_COMMAND_GET_AUDIO_SESSION_ID) {
                val resultBundle = Bundle().apply {
                    putInt(KEY_AUDIO_SESSION_ID, player.audioSessionId)
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS, resultBundle))
            }

            if (customCommand.customAction == CUSTOM_COMMAND_SLEEP_TIMER) {
                when (args.getString(KEY_SLEEP_ACTION)) {
                    SLEEP_ACTION_START -> startSleepTimer(args.getInt(KEY_SLEEP_MINUTES, 0))
                    SLEEP_ACTION_END_OF_SONG -> startSleepTimerEndOfSong()
                    SLEEP_ACTION_CANCEL -> cancelSleepTimer()
                    // SLEEP_ACTION_GET: solo devuelve el estado actual.
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS, sleepStateBundle()))
            }

            var layoutNeedsUpdate = false

            when (customCommand.customAction) {
                CUSTOM_COMMAND_FAVORITE -> {
                    val currentMediaId = player.currentMediaItem?.mediaId
                    // Los favoritos se guardan por id numérico de MediaStore; un mediaId que no lo sea
                    // (ej. algo que no viene de la biblioteca) no se puede marcar.
                    val songId = currentMediaId?.toLongOrNull()
                    if (currentMediaId != null && songId != null) {
                        isCurrentSongFavorite = !isCurrentSongFavorite

                        if (isCurrentSongFavorite) {
                            favoritesRepo.addFavorite(songId)
                        } else {
                            favoritesRepo.removeFavorite(songId)
                        }

                        val intent = Intent("com.music.musicflame.FAVORITES_CHANGED")
                        intent.setPackage(packageName)
                        intent.putExtra("mediaId", currentMediaId)
                        intent.putExtra("isFavorite", isCurrentSongFavorite)
                        sendBroadcast(intent)

                        layoutNeedsUpdate = true
                    }
                }
                CUSTOM_COMMAND_CYCLE_MODE -> {
                    // 1. Averiguamos en qué estado estamos actualmente
                    val currentCycleState = PlaybackCycle.stateOf(player)

                    // 2. Pasamos al siguiente estado. "Repetir todo" y "Mezclar y repetir todo"
                    //    solo existen si lo que suena viene de una lista (Playlist/Álbum/
                    //    Artista/Género); si no, el ciclo los salta (ver PlaybackCycle).
                    val nextState = PlaybackCycle.next(
                        currentCycleState,
                        PlaybackContextTracker.isListContext(this@MusicPlaybackService)
                    )

                    // 3. Aplicamos la orden al reproductor
                    PlaybackCycle.apply(player, nextState)
                    layoutNeedsUpdate = true
                }
            }

            if (layoutNeedsUpdate) {
                // Antes esto se llamaba dos veces seguidas (una por controller y otra global),
                // lo que disparaba dos actualizaciones de notificación casi simultáneas y
                // provocaba que el sistema "pisara" un render con el otro, dejando botones
                // trabados o superpuestos. Con una sola llamada global es suficiente: se
                // propaga a todos los controllers conectados (incluida la notificación).
                session.setCustomLayout(getCustomLayout())
            }

            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private fun getCustomLayout(): ImmutableList<CommandButton> {
        // NOTA: el orden final y los índices de vista compacta ya NO se deciden acá.
        // Esta lista solo declara QUÉ botones personalizados existen (Favorito y
        // Cíclico); el ORDEN real en el que aparecen en la notificación (Cíclico -
        // Anterior - Play/Pausa - Siguiente - Favorito) lo arma
        // OrderedMediaNotificationProvider.getMediaButtons() al final de este archivo,
        // que es el que de verdad decide cómo se intercalan con los controles nativos.

        // 1. Botón Favorito (Corazón)
        val favoriteIcon = if (isCurrentSongFavorite) com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_favorite_on) else com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_favorite_off)
        val favoriteButton = CommandButton.Builder()
            .setDisplayName("Favorito")
            .setSessionCommand(SessionCommand(CUSTOM_COMMAND_FAVORITE, Bundle.EMPTY))
            .setIconResId(favoriteIcon)
            .build()

        // 2. Botón Cíclico Único (Calculamos el estado actual)
        val cycleState = PlaybackCycle.stateOf(player)

        // Le damos icono y texto en base al orden: Normal -> Aleatorio -> Repetir Todo -> Repetir Una
        val (cycleIcon, cycleTitle) = when (cycleState) {
            0 -> Pair(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_straight_arrow), getString(R.string.pb_cycle_normal))
            1 -> Pair(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_shuffle), getString(R.string.pb_cycle_shuffle))
            2 -> Pair(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_autorenew), getString(R.string.pb_cycle_repeat_all))
            3 -> Pair(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_autoplay), getString(R.string.pb_cycle_repeat_one))
            4 -> Pair(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_autorenew_shuffle), getString(R.string.pb_cycle_shuffle_repeat_all))
            else -> Pair(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_straight_arrow), getString(R.string.pb_cycle_normal))
        }

        val cycleButton = CommandButton.Builder()
            .setDisplayName(cycleTitle)
            .setSessionCommand(SessionCommand(CUSTOM_COMMAND_CYCLE_MODE, Bundle.EMPTY))
            .setIconResId(cycleIcon)
            .build()

        // El reproductor nativo añade automáticamente Anterior, Play/Pausa y Siguiente
        return ImmutableList.of(cycleButton, favoriteButton)
    }

    // --- LÓGICA DE AUDIO EFECTOS ---
    private fun initAudioEffects(audioSessionId: Int) {
        equalizer?.release()
        bassBoost?.release()
        virtualizer?.release()
        loudnessEnhancer?.release()
        presetReverb?.release()
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        presetReverb = null

        // Cada efecto se crea por separado: algunos celulares no soportan alguno (en el Honor
        // falla PresetReverb, error -38). Antes esa excepción cortaba todo el bloque, así que
        // nunca se guardaba el sessionId ni se aplicaban los ajustes, y se reintentaba (release +
        // crear 5 efectos) en CADA cambio de canción. Ahora un efecto que falla queda en null y
        // los demás funcionan.
        equalizer = tryCreateEffect { Equalizer(1000, audioSessionId) }
        bassBoost = tryCreateEffect { BassBoost(1000, audioSessionId) }
        virtualizer = tryCreateEffect { Virtualizer(1000, audioSessionId) }
        loudnessEnhancer = tryCreateEffect { LoudnessEnhancer(audioSessionId) }
        presetReverb = createReverbOrNull(audioSessionId)

        currentAudioSessionId = audioSessionId
        try {
            applyAudioSettings()
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            e.printStackTrace()
        }
    }

    private fun createReverbOrNull(sessionId: Int): PresetReverb? {
        if (reverbUnsupported) return null
        // El fallo también se recuerda entre procesos (el sistema mata y revive la app seguido).
        // La clave incluye firmware y versión: tras actualizar cualquiera de los dos se vuelve a probar.
        val prefs = getSharedPreferences("audio_fx_state", MODE_PRIVATE)
        val stamp = "${android.os.Build.FINGERPRINT}|${packageManager.getPackageInfo(packageName, 0).versionName}"
        if (prefs.getString("reverb_unsupported", null) == stamp) {
            reverbUnsupported = true
            return null
        }
        // Fallo esperado en algunos equipos (Honor): no se manda a Logs como error.
        val r = try {
            PresetReverb(1000, sessionId)
        } catch (e: Exception) {
            android.util.Log.w("MusicPlaybackService", "PresetReverb no disponible", e)
            null
        }
        if (r == null) {
            reverbUnsupported = true
            prefs.edit().putString("reverb_unsupported", stamp).apply()
        }
        return r
    }

    private inline fun <T> tryCreateEffect(create: () -> T): T? =
        try {
            create()
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            null
        }

    /**
     * ARREGLO GRATIS: antes BassBoost + la banda de graves del EQ + LoudnessEnhancer
     * podían subirse los tres al máximo al mismo tiempo sin ningún límite combinado,
     * lo que causa clipping/distorsión real (probablemente la razón #1 de "no suena
     * bien" en valores altos). Esto no toca lo que el usuario ve en los sliders —
     * siguen en su rango de siempre — solo calcula cuánto hay que recortar,
     * proporcionalmente, lo que de verdad se manda al hardware cuando la suma de
     * ganancias activas (boosts, no recortes) pasa cierto umbral.
     */
    private fun computeSafeGainScale(): Float {
        val bassNorm = (currentBass / 100f).coerceIn(0f, 1f)
        val eqPositiveSum = currentBands.filter { it > 0f }.sum().coerceAtLeast(0f)
        val loudnessNorm = currentLoudness.coerceAtLeast(0f)

        val totalBoost = bassNorm + eqPositiveSum + loudnessNorm
        val threshold = 1.6f

        return if (totalBoost > threshold) threshold / totalBoost else 1f
    }

    /** Aplica los ajustes actuales a los efectos del principal y, si hay fundido, a los de la cola. */
    private fun applyAudioSettings() {
        applyEffectSet(equalizer, bassBoost, virtualizer, loudnessEnhancer, presetReverb)
        tailEffects?.let { applyEffectSet(it.equalizer, it.bassBoost, it.virtualizer, it.loudness, it.reverb) }
    }

    /**
     * Efectos nativos PROPIOS de la cola del crossfade. La cola vive en su propia sesión de audio
     * (así, cuando el principal recrea su salida de audio al saltar de canción, la cadena de efectos
     * de la cola no se reconfigura ni se oye la traba), por lo que necesita su copia de los efectos
     * con los mismos ajustes que el principal.
     */
    private inner class TailEffects(sessionId: Int) : AutoCloseable {
        val equalizer: Equalizer? = try { Equalizer(1000, sessionId) } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); null }
        val bassBoost: BassBoost? = try { BassBoost(1000, sessionId) } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); null }
        val virtualizer: Virtualizer? = try { Virtualizer(1000, sessionId) } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); null }
        val loudness: LoudnessEnhancer? = try { LoudnessEnhancer(sessionId) } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); null }
        val reverb: PresetReverb? = createReverbOrNull(sessionId)

        override fun close() {
            if (tailEffects === this) tailEffects = null
            try { equalizer?.release() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
            try { bassBoost?.release() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
            try { virtualizer?.release() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
            try { loudness?.release() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
            try { reverb?.release() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        }
    }

    private var tailEffects: TailEffects? = null

    /** Lo llama el CrossfadeController al crear la cola: crea sus efectos con los ajustes actuales. */
    private fun createTailEffects(sessionId: Int): AutoCloseable {
        tailEffects?.close()
        val fx = TailEffects(sessionId)
        tailEffects = fx
        applyEffectSet(fx.equalizer, fx.bassBoost, fx.virtualizer, fx.loudness, fx.reverb)
        // Para el diagnóstico de Ajustes: qué efectos de la cola se pudieron crear en este celular.
        fun ok(x: Any?) = if (x != null) "sí" else "NO"
        try {
            sharedPrefs.edit().putString(
                "crossfade_tail_fx",
                "efectos de la cola: ecualizador ${ok(fx.equalizer)}, graves ${ok(fx.bassBoost)}, " +
                        "virtualizer ${ok(fx.virtualizer)}, loudness ${ok(fx.loudness)}, reverb ${ok(fx.reverb)}"
            ).apply()
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
        }
        return fx
    }

    private fun applyEffectSet(
        equalizer: Equalizer?,
        bassBoost: BassBoost?,
        virtualizer: Virtualizer?,
        loudnessEnhancer: LoudnessEnhancer?,
        presetReverb: PresetReverb?
    ) {
        try {
            val gainScale = computeSafeGainScale()

            // Un efecto nativo ENCENDIDO corre DSP en audioserver todo el tiempo aunque no se note (en las
            // mediciones de batería era el mayor consumo con la pantalla apagada). Por eso cada efecto solo se
            // enciende si su ajuste no es neutro; en 0 se apaga del todo.
            bassBoost?.let { boost ->
                if (boost.strengthSupported) {
                    val on = currentBass > 0f
                    boost.enabled = on
                    if (on) boost.setStrength((currentBass * gainScale * 10).toInt().toShort())
                }
            }

            virtualizer?.let { virt ->
                if (virt.strengthSupported) {
                    val on = currentVirtualizer > 0f
                    virt.enabled = on
                    if (on) virt.setStrength((currentVirtualizer * 10).toInt().toShort())
                }
            }

            loudnessEnhancer?.let { loud ->
                val on = currentLoudness != 0f
                loud.enabled = on
                if (on) {
                    val scaledLoudness = if (currentLoudness > 0f) currentLoudness * gainScale else currentLoudness
                    loud.setTargetGain((scaledLoudness * 20).toInt())
                }
            }

            presetReverb?.let { reverb ->
                reverb.enabled = currentReverb != 0
                val presetValue = when (currentReverb) {
                    0 -> PresetReverb.PRESET_NONE
                    1 -> PresetReverb.PRESET_SMALLROOM
                    2 -> PresetReverb.PRESET_MEDIUMROOM
                    3 -> PresetReverb.PRESET_LARGEROOM
                    4 -> PresetReverb.PRESET_MEDIUMHALL
                    5 -> PresetReverb.PRESET_LARGEHALL
                    6 -> PresetReverb.PRESET_PLATE
                    else -> PresetReverb.PRESET_NONE
                }
                reverb.preset = presetValue
            }

            equalizer?.let { eq ->
                // EQ PRO — modo exclusivo: si el usuario tiene Pro desbloqueado y dejó el
                // modo exclusivo activado (default), el nativo de 5 bandas se apaga por
                // completo y solo queda sonando el motor Pro de 10 bandas (ver
                // isProExclusiveModeActive). Si no, se comporta exactamente como siempre.
                // Además, con todas las bandas en 0 (plano) se apaga: un EQ plano no cambia el sonido pero gasta CPU.
                eq.enabled = !isProExclusiveModeActive() && currentBands.any { it != 0f }
                // ARREGLO GRATIS: antes este for iba hasta eq.numberOfBands sin límite,
                // pero currentBands solo tiene 5 casillas. En celulares (ej. algunos
                // Samsung/Xiaomi con DSP propio) que reportan MÁS de 5 bandas reales,
                // esto tronaba con ArrayIndexOutOfBoundsException. Ahora nunca se lee
                // más allá de lo que currentBands realmente tiene.
                val bandCount = minOf(eq.numberOfBands.toInt(), currentBands.size)
                for (i in 0 until bandCount) {
                    val level = currentBands[i]
                    val scaledLevel = if (level > 0f) level * gainScale else level
                    val minMilliBels = eq.bandLevelRange[0]
                    val maxMilliBels = eq.bandLevelRange[1]

                    val calculatedMilliBels = if (scaledLevel >= 0) {
                        (scaledLevel * maxMilliBels).toInt().toShort()
                    } else {
                        (kotlin.math.abs(scaledLevel) * minMilliBels).toInt().toShort()
                    }
                    eq.setBandLevel(i.toShort(), calculatedMilliBels)
                }
            }
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            e.printStackTrace()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    // NUEVO: controla explícitamente qué pasa cuando el usuario cierra la app desde "recientes".
    // Si tiene activado "Reproducir en segundo plano", no hacemos nada: el foreground service
    // sigue vivo y ExoPlayer sigue sonando. Si lo tiene desactivado, cortamos todo aquí mismo
    // en vez de depender del comportamiento por defecto de MediaSessionService.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val playInBackground = sharedPrefs.getBoolean("play_in_background", true)
        if (!playInBackground) {
            player.pause()
            player.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        stopLyricsTicking()
        MusicFlameVinylWidgetProvider.stopRotation()
        unregisterReceiver(eqUpdateReceiver)
        unregisterReceiver(noisyReceiver)
        unregisterReceiver(screenStateReceiver)
        FavoritesRepository.removeOnChangeListener(favoritesChangeListener)
        equalizer?.release()
        bassBoost?.release()
        virtualizer?.release()
        loudnessEnhancer?.release()
        presetReverb?.release()
        // ETAPA 2: cancela cualquier análisis de normalización de volumen que siga corriendo
        // en segundo plano — si no, quedaría una coroutine viva intentando decodificar un
        // archivo aunque el servicio (y el player) ya no existan.
        cancelSleepTimer()
        serviceScope.cancel()
        AutomixAnalyzer.release()
        // Antes de liberar el player: el controlador toca su volumen y libera su reproductor "cola".
        crossfadeController?.release()
        crossfadeController = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    /**
     * Proveedor de notificación personalizado. Controla el ORDEN EXACTO de los botones
     * y arregla el bug de los botones "trabados"/reordenados al azar (visto en las
     * capturas: Favorito, Anterior, Pausa, Cíclico... y Siguiente directamente
     * desaparecido).
     *
     * Por defecto, Media3 arma la notificación así: primero SIEMPRE Anterior /
     * Play-Pausa / Siguiente (en ese orden fijo, sin forma de moverlos), y DESPUÉS
     * pega los botones personalizados (Cíclico, Favorito) al final. Por eso nunca se
     * podía dejar el Cíclico primero solo reordenando getCustomLayout().
     *
     * Además, antes solo se marcaba el índice de vista compacta en el botón de
     * Favorito (índice 0) y en ningún otro. Eso desactivaba por completo la selección
     * automática que hace Media3 para Anterior/Play-Pausa/Siguiente (que solo se
     * activa si NINGÚN botón declara un índice explícito), dejando el resultado en
     * manos de cómo cada fabricante arma su propio widget de notificación/pantalla de
     * bloqueo — lo que se veía como orden inestable y el botón de Siguiente
     * "comido".
     *
     * Ahora se arma la lista completa a mano, en el orden pedido:
     *   [Cíclico] - [Anterior] - [Play/Pausa] - [Siguiente] - [Favorito]
     * y se fija el índice de vista compacta EXPLÍCITO en los 3 controles nativos
     * (0, 1 y 2), para que siempre viajen juntos y en orden en la vista compacta,
     * dejando Cíclico y Favorito solo para la vista expandida/completa.
     */
    private inner class OrderedMediaNotificationProvider(context: Context) :
        DefaultMediaNotificationProvider(context) {

        override fun getMediaButtons(
            session: MediaSession,
            playerCommands: Player.Commands,
            customLayout: ImmutableList<CommandButton>,
            showPauseButton: Boolean
        ): ImmutableList<CommandButton> {
            val cycleButton = customLayout.firstOrNull {
                it.sessionCommand?.customAction == CUSTOM_COMMAND_CYCLE_MODE
            }
            val favoriteButton = customLayout.firstOrNull {
                it.sessionCommand?.customAction == CUSTOM_COMMAND_FAVORITE
            }

            val buttons = ImmutableList.Builder<CommandButton>()

            // 1. Cíclico (mezclar / repetir todo / repetir una), primero de todos.
            cycleButton?.let { buttons.add(it) }

            // 2. Anterior — índice de vista compacta fijo en 0.
            if (playerCommands.containsAny(
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                )
            ) {
                val extras = Bundle().apply { putInt(COMMAND_KEY_COMPACT_VIEW_INDEX, 0) }
                buttons.add(
                    CommandButton.Builder()
                        .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .setIconResId(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_widget_skip_previous))
                        .setDisplayName("Anterior")
                        .setExtras(extras)
                        .build()
                )
            }

            // 3. Play/Pausa — índice de vista compacta fijo en 1.
            if (playerCommands.contains(Player.COMMAND_PLAY_PAUSE)) {
                val extras = Bundle().apply { putInt(COMMAND_KEY_COMPACT_VIEW_INDEX, 1) }
                buttons.add(
                    CommandButton.Builder()
                        .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                        .setIconResId(if (showPauseButton) com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_widget_pause) else com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_widget_play))
                        .setDisplayName(this@MusicPlaybackService.getString(if (showPauseButton) R.string.fp_pause else R.string.fp_play))
                        .setExtras(extras)
                        .build()
                )
            }

            // 4. Siguiente — índice de vista compacta fijo en 2. Este es justo el botón
            // que se estaba perdiendo en tus capturas: al darle un índice explícito
            // (igual que Anterior y Play/Pausa) queda garantizado que viaje siempre
            // junto a ellos en la vista compacta, sin depender del criterio del
            // fabricante del teléfono.
            if (playerCommands.containsAny(
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                )
            ) {
                val extras = Bundle().apply { putInt(COMMAND_KEY_COMPACT_VIEW_INDEX, 2) }
                buttons.add(
                    CommandButton.Builder()
                        .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .setIconResId(com.music.musicflame.ui.icons.styledRes(this@MusicPlaybackService, R.drawable.ic_widget_skip_next))
                        .setDisplayName("Siguiente")
                        .setExtras(extras)
                        .build()
                )
            }

            // 5. Favorito, al final de todos, tal como se pidió.
            favoriteButton?.let { buttons.add(it) }

            return buttons.build()
        }
    }
}

/**
 * Envuelve al ExoPlayer SOLO de cara a la MediaSession para que Anterior y Siguiente
 * estén SIEMPRE disponibles. La tarjeta de reproducción del sistema (panel / pantalla
 * de bloqueo) arma sus 5 casillas a partir del PlaybackState: si "Siguiente" deja de
 * estar disponible un instante (última canción, canción suelta, transición), el sistema
 * mete un botón personalizado en esa casilla y todo se reacomoda. Con navegación
 * siempre disponible las casillas quedan fijas: [Cíclico][Anterior][Play][Siguiente][Favorito].
 */
@UnstableApi
private class AlwaysNavigablePlayer(wrapped: Player) : ForwardingPlayer(wrapped) {

    private val navCommands = intArrayOf(
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
    )

    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        if (mediaItemCount == 0) return base
        val builder = base.buildUpon()
        navCommands.forEach { builder.add(it) }
        return builder.build()
    }

    override fun isCommandAvailable(command: Int): Boolean =
        getAvailableCommands().contains(command)

    // Si no hay siguiente, da la vuelta a la cola en vez de quedarse sin botón
    override fun seekToNext() {
        if (hasNextMediaItem()) super.seekToNext()
        else if (mediaItemCount > 0) seekTo(0, C.TIME_UNSET)
    }

    override fun seekToNextMediaItem() {
        if (hasNextMediaItem()) super.seekToNextMediaItem()
        else if (mediaItemCount > 0) seekTo(0, C.TIME_UNSET)
    }
}
