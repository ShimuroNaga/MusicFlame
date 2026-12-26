package com.music.musicflame.overlay

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.music.musicflame.AlbumArtShapeType
import com.music.musicflame.R
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.ui.components.AlbumArt
import com.music.musicflame.data.ProStatusHolder
import com.music.musicflame.ui.components.EqualizerCanvas
import com.music.musicflame.ui.components.EqualizerLevelsState
import com.music.musicflame.ui.components.EqualizerStyle
import com.music.musicflame.ui.components.MirroredBarsEqualizerCanvas
import com.music.musicflame.ui.components.MirroredWaveEqualizerCanvas
import com.music.musicflame.ui.components.rememberAudioSpectrum
import com.music.musicflame.ui.components.rememberFakeEqualizerLevels
import com.music.musicflame.ui.screens.EqualizerRainbowColor
import com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Cuadro flotante de música que se dibuja ENCIMA de otras apps (permiso "Mostrar sobre otras apps").
 * Opcional: se activa en Ajustes > Apariencia > Cuadro flotante.
 *
 *  - Solo se ve cuando MusicFlame está en segundo plano y hay una canción cargada.
 *  - Carátula de fondo, barras de ecualizador reales (Visualizer) y título.
 *  - Tocar = pausar / reanudar. Mantener pulsado = abrir MusicFlame. Arrastrar = mover. X = cerrar y desactivar.
 */
class FloatingPlayerService : Service() {

    private var windowManager: WindowManager? = null
    private var frame: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var owner: OverlayOwner? = null
    private var player: MusicPlayerManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            SettingsRepository(this).setFloatingPlayerEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (frame == null) {
            try { showOverlay() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); stopSelf(); return START_NOT_STICKY }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try { frame?.let { windowManager?.removeView(it) } } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        frame = null
        owner?.destroy()
        owner = null
        try { player?.release() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        player = null
        super.onDestroy()
    }

    // ───────────── notificación obligatoria del servicio en primer plano ─────────────

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.floating_notif_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0,
            packageManager.getLaunchIntentForPackage(packageName) ?: Intent(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, FloatingPlayerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.music.musicflame.ui.icons.styledRes(this@FloatingPlayerService, R.drawable.ic_tile_voice))
            .setContentTitle(getString(R.string.floating_notif_title))
            .setContentText(getString(R.string.floating_notif_text))
            .setContentIntent(open)
            .addAction(0, getString(R.string.floating_notif_close), stop)
            .setOngoing(true)
            .setSilent(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    // ───────────── ventana flotante ─────────────

    private fun showOverlay() {
        val wm = getSystemService(WindowManager::class.java)
        windowManager = wm
        val settings = SettingsRepository(this)
        val density = resources.displayMetrics.density
        val sizePx = (BOX_DP * density).roundToInt()
        val closePx = (CLOSE_HIT_DP * density).roundToInt()
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val savedX = settings.getFloatingPlayerX()
            val savedY = settings.getFloatingPlayerY()
            x = if (savedX >= 0) savedX else screenW - sizePx - (12 * density).roundToInt()
            y = if (savedY >= 0) savedY else (screenH * 0.55f).roundToInt()
        }
        params = lp

        val manager = MusicPlayerManager(applicationContext)
        player = manager

        val lifecycleOwner = OverlayOwner().also { owner = it; it.create() }

        val compose = ComposeView(this).apply {
            setContent { FloatingPlayerContent(manager) }
        }
        // Contenedor que intercepta todos los toques: así arrastrar, tocar y mantener funcionan
        // con coordenadas de pantalla (rawX/rawY) sin que la ventana "tiemble" al moverse.
        val container = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true
        }.apply {
            addView(compose)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            compose.setViewTreeLifecycleOwner(lifecycleOwner)
            compose.setViewTreeViewModelStoreOwner(lifecycleOwner)
            compose.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        }

        val slop = ViewConfiguration.get(this).scaledTouchSlop
        val handler = Handler(Looper.getMainLooper())
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        var longPressed = false
        var onClose = false
        val longPress = Runnable {
            longPressed = true
            val intent = packageManager.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            try { if (intent != null) startActivity(intent) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        }

        container.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = e.rawX; downRawY = e.rawY
                    startX = lp.x; startY = lp.y
                    moved = false; longPressed = false
                    onClose = e.x > v.width - closePx && e.y < closePx
                    if (!onClose) handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downRawX
                    val dy = e.rawY - downRawY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) {
                        moved = true
                        handler.removeCallbacks(longPress)
                    }
                    if (moved && !onClose) {
                        lp.x = (startX + dx).roundToInt().coerceIn(0, (screenW - v.width).coerceAtLeast(0))
                        lp.y = (startY + dy).roundToInt().coerceIn(0, (screenH - v.height).coerceAtLeast(0))
                        try { wm.updateViewLayout(v, lp) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
                    }
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPress)
                    if (moved && !onClose) {
                        settings.saveFloatingPlayerPosition(lp.x, lp.y)
                    } else if (!moved && !longPressed) {
                        if (onClose) {
                            settings.setFloatingPlayerEnabled(false)
                            stopSelf()
                        } else {
                            manager.togglePlayPause()
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(longPress)
            }
            true
        }

        wm.addView(container, lp)
        frame = container
        lifecycleOwner.resume()
    }

    companion object {
        const val ACTION_STOP = "com.music.musicflame.overlay.STOP"
        private const val CHANNEL_ID = "floating_player"
        private const val NOTIFICATION_ID = 4801
        internal const val BOX_DP = 116
        private const val CLOSE_HIT_DP = 36

        /** Arranca el cuadro. Devuelve false si falta el permiso o el sistema no deja iniciarlo ahora. */
        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            return try {
                ContextCompat.startForegroundService(context, Intent(context, FloatingPlayerService::class.java))
                true
            } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
                false
            }
        }

        fun stop(context: Context) {
            try { context.stopService(Intent(context, FloatingPlayerService::class.java)) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        }
    }
}

/** Cuenta las actividades visibles de la app para saber si MusicFlame está al frente. */
object FloatingPlayerVisibility {
    private val _appVisible = MutableStateFlow(false)
    val appVisible: StateFlow<Boolean> = _appVisible
    private var started = 0
    private var registered = false

    fun register(app: Application) {
        if (registered) return
        registered = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) { started++; _appVisible.value = true }
            override fun onActivityStopped(activity: android.app.Activity) {
                started = (started - 1).coerceAtLeast(0)
                _appVisible.value = started > 0
            }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
    }
}

/** Dueño de ciclo de vida mínimo: una ComposeView fuera de una Activity lo necesita para recomponer. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val viewModelStore = ViewModelStore()
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun create() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    fun resume() { registry.currentState = Lifecycle.State.RESUMED }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

@Composable
private fun FloatingPlayerContent(player: MusicPlayerManager) {
    val appVisible by FloatingPlayerVisibility.appVisible.collectAsState()
    val song by player.currentSong
    val isPlaying by player.isPlayingState
    val sessionId by player.audioSessionId
    val context = androidx.compose.ui.platform.LocalContext.current
    val hasMic = remember {
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val current = song

    // Mismo estilo y color de ecualizador que eligió el usuario en Ajustes > Apariencia (con los
    // mismos candados de pago que FullScreenPlayer). Se relee cada vez que el cuadro vuelve a
    // mostrarse, así un cambio de estilo hecho en la app se ve sin reiniciar el cuadro.
    val settings = remember { SettingsRepository(context.applicationContext) }
    val unlockedIds = ProStatusHolder.unlockedIds
    val eqStyle = remember(appVisible, unlockedIds) {
        val saved = settings.getEqualizerStyle()
        val catalogId = saved.catalogId // null = gratis
        if (catalogId != null && !unlockedIds.contains(catalogId)) EqualizerStyle.BARS else saved
    }
    val eqColorMode = remember(appVisible, unlockedIds) {
        val saved = settings.getEqualizerColorMode()
        val requiredId = when (saved) {
            "Personalizado" -> "eq_color_custom"
            COLOR_MODE_RAINBOW -> "eq_color_rainbow"
            else -> null // "Adaptativo" es gratis
        }
        if (requiredId != null && !unlockedIds.contains(requiredId)) "" else saved
    }
    val eqCustomHex = remember(appVisible) { settings.getEqualizerCustomColorHex() }

    // Con MusicFlame al frente o sin canción cargada no se dibuja nada (la ventana queda vacía).
    if (appVisible || current == null) return

    val eqLayout = floatingEqLayoutFor(eqStyle)
    // En pausa no se anima: el bucle falso no se crea.
    val spectrum = if (hasMic || !isPlaying) {
        rememberAudioSpectrum(sessionId, isPlaying, hasMic, eqLayout.barCount)
    } else {
        rememberFakeEqualizerLevels(eqLayout.barCount)
    }

    Box(
        modifier = Modifier
            .size(FloatingPlayerService.BOX_DP.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF26262B))
    ) {
        AlbumArt(
            albumArtUri = current.albumArtUri,
            size = FloatingPlayerService.BOX_DP.dp,
            cornerRadius = 0.dp,
            shape = AlbumArtShapeType.SQUARE,
            filePath = current.path,
            isCustomCover = current.hasCustomCover
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))

        if (isPlaying) {
            FloatingEqualizerLayer(
                style = eqStyle,
                layout = eqLayout,
                spectrum = spectrum,
                colorMode = eqColorMode,
                customHex = eqCustomHex
            )
        } else {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center).size(40.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(26.dp)
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = current.title,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee()
            )
        }
    }
}

/**
 * Cómo se acomoda cada estilo de ecualizador dentro del cuadro flotante (116 dp). Todos los estilos
 * se dibujan a partir del tamaño que reciben, así que solo hace falta darles una zona propia:
 * la franja libre va de ~30 dp (debajo del botón de cerrar) a ~86 dp (encima de la franja del título).
 *
 * [sizeDp] != null  -> zona cuadrada centrada (estilos circulares).
 * [sizeDp] == null  -> zona de ancho completo con [heightDp] de alto.
 */
private const val FLOATING_MIRROR_GAP = 0.45f

private class FloatingEqLayout(
    val barCount: Int,
    val top: Boolean,
    val edgeDp: Int,
    val hPadDp: Int,
    val heightDp: Int = 0,
    val sizeDp: Int? = null
)

private fun floatingEqLayoutFor(style: EqualizerStyle): FloatingEqLayout = when (style) {
    // Igual que siempre (el estilo por defecto no cambia).
    EqualizerStyle.BARS -> FloatingEqLayout(barCount = 9, top = false, edgeDp = 30, hPadDp = 12, heightDp = 40)
    EqualizerStyle.THIN_BARS -> FloatingEqLayout(barCount = 16, top = false, edgeDp = 30, hPadDp = 10, heightDp = 44)
    EqualizerStyle.WATER_WAVE -> FloatingEqLayout(barCount = 12, top = false, edgeDp = 26, hPadDp = 0, heightDp = 58)
    // Espejados: una fila nace arriba y la otra abajo de la zona, con aire en medio.
    EqualizerStyle.MIRRORED_BARS -> FloatingEqLayout(barCount = 9, top = true, edgeDp = 30, hPadDp = 12, heightDp = 56)
    EqualizerStyle.MIRRORED_WAVE -> FloatingEqLayout(barCount = 12, top = true, edgeDp = 30, hPadDp = 8, heightDp = 56)
    // Circulares: zona cuadrada centrada en la parte libre del cuadro.
    EqualizerStyle.PULSE_CIRCLE -> FloatingEqLayout(barCount = 9, top = true, edgeDp = 18, hPadDp = 0, sizeDp = 66)
    EqualizerStyle.CONCENTRIC_RIPPLES -> FloatingEqLayout(barCount = 9, top = true, edgeDp = 14, hPadDp = 0, sizeDp = 74)
    EqualizerStyle.PARTICLES -> FloatingEqLayout(barCount = 12, top = false, edgeDp = 30, hPadDp = 8, heightDp = 56)
    EqualizerStyle.OSCILLOSCOPE -> FloatingEqLayout(barCount = 16, top = true, edgeDp = 38, hPadDp = 8, heightDp = 40)
    EqualizerStyle.VU_METER_RETRO -> FloatingEqLayout(barCount = 12, top = true, edgeDp = 30, hPadDp = 6, heightDp = 56)
    EqualizerStyle.CONSTELLATION -> FloatingEqLayout(barCount = 12, top = true, edgeDp = 26, hPadDp = 6, heightDp = 60)
    EqualizerStyle.FIGHT -> FloatingEqLayout(barCount = 12, top = false, edgeDp = 28, hPadDp = 4, heightDp = 58)
}

/**
 * Dibuja el ecualizador del estilo elegido. El color (adaptativo / personalizado / arcoíris) se
 * resuelve AQUÍ DENTRO para que el arcoíris, que cambia varias veces por segundo, solo recomponga
 * este bloque y no el cuadro entero (mismo patrón que FullScreenPlayer).
 * "Adaptativo" = blanco, porque el cuadro siempre dibuja sobre la carátula oscurecida.
 */
@Composable
private fun BoxScope.FloatingEqualizerLayer(
    style: EqualizerStyle,
    layout: FloatingEqLayout,
    spectrum: EqualizerLevelsState,
    colorMode: String,
    customHex: String
) {
    val zone = Modifier
        .align(if (layout.top) Alignment.TopCenter else Alignment.BottomCenter)
        .padding(
            top = if (layout.top) layout.edgeDp.dp else 0.dp,
            bottom = if (layout.top) 0.dp else layout.edgeDp.dp,
            start = layout.hPadDp.dp,
            end = layout.hPadDp.dp
        )
        .let { m ->
            val side = layout.sizeDp
            if (side != null) m.size(side.dp) else m.fillMaxWidth().height(layout.heightDp.dp)
        }
    EqualizerRainbowColor(
        mode = colorMode,
        customHex = customHex,
        adaptiveColor = Color.White,
        alpha = 0.92f
    ) { color ->
        when (style) {
            // En el cuadro chico las dos filas se separan bastante más que en pantalla completa
            // para que la de arriba (mira hacia abajo) no se pegue a la de abajo.
            EqualizerStyle.MIRRORED_BARS ->
                MirroredBarsEqualizerCanvas(spectrum, color, zone, gapFraction = FLOATING_MIRROR_GAP)
            EqualizerStyle.MIRRORED_WAVE ->
                MirroredWaveEqualizerCanvas(spectrum, color, zone, gapFraction = FLOATING_MIRROR_GAP)
            else -> EqualizerCanvas(style = style, spectrum = spectrum, color = color, modifier = zone)
        }
    }
}