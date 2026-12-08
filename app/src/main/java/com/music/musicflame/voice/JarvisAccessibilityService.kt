package com.music.musicflame.voice

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Servicio de Accesibilidad de Jarvis (nivel 3). Hace SOLO lo que Jarvis le pide por voz, una acción a la vez:
 * atrás, inicio, recientes, notificaciones, ajustes rápidos, captura, desplazar y tocar.
 *
 * Privacidad: [onAccessibilityEvent] no hace nada (el servicio ni siquiera se suscribe a eventos en su config),
 * no se lee ni se guarda el contenido de la pantalla. La única vez que se mira la pantalla es [tapText], para
 * encontrar el botón con el texto que el usuario dijo; el resultado no se guarda ni se envía a ningún sitio.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* a propósito vacío: no se observa la pantalla */ }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** true si el sistema aceptó la acción global (no significa que la pantalla ya cambió, solo que se pidió). */
    fun global(name: String): Boolean = when (name) {
        "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
        "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
        "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        "notifications" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        "quick_settings" -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        "screenshot" -> performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)   // Android 9+; la app exige 12+
        else -> false
    }

    private suspend fun gesture(path: Path, durationMs: Long): Boolean = suspendCancellableCoroutine { cont ->
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, durationMs)).build()
        val accepted = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(true) }
            override fun onCancelled(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(false) }
        }, null)
        if (!accepted && cont.isActive) cont.resume(false)
    }

    suspend fun tapAt(x: Int, y: Int): Boolean {
        val m = resources.displayMetrics
        if (x !in 0..m.widthPixels || y !in 0..m.heightPixels) return false
        return gesture(Path().apply { moveTo(x.toFloat(), y.toFloat()) }, 60)
    }

    /** "down" = ver más contenido hacia abajo (el dedo sube). */
    suspend fun scroll(direction: String): Boolean {
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        val top = m.heightPixels * 0.30f
        val bottom = m.heightPixels * 0.70f
        val path = Path().apply {
            if (direction == "down") { moveTo(x, bottom); lineTo(x, top) } else { moveTo(x, top); lineTo(x, bottom) }
        }
        return gesture(path, 350)
    }

    /** Busca un elemento visible con ese texto y lo pulsa. false si no hay ninguno o no se pudo pulsar. */
    fun tapText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByText(text)
        for (n in nodes) {
            if (!n.isVisibleToUser) continue
            var cur: AccessibilityNodeInfo? = n
            var hops = 0
            while (cur != null && hops < 6) {
                if (cur.isClickable && cur.isEnabled) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                cur = cur.parent; hops++
            }
        }
        return false
    }

    companion object {
        @Volatile var instance: JarvisAccessibilityService? = null
            private set
        fun isConnected(): Boolean = instance != null
    }
}
