package com.music.musicflame.friends

/**
 * Reglas puras (sin Android) del estado En línea / Desactivado de Amigos.
 *
 * En línea  = tus amigos ven lo que escuchas. Desactivado = no ven nada y la app no envía nada (ahorra batería).
 * Tú ves a un amigo solo si ESE amigo está en línea, esté como esté tu estado; los días de amistad se cargan siempre.
 */
object PresenceLogic {

    /** Pasadas estas horas sin sincronizar, el widget vuelve a bajar la lista aunque todo esté desactivado. */
    const val IDLE_RESYNC_MS = 12 * 60 * 60_000L

    /** Errores del servidor que no se arreglan reintentando: se abandona el envío pendiente. */
    private val permanentCodes = setOf(
        "not_configured", "invalid_token", "not_registered", "bad_request", "forbidden", "not_found", "limit"
    )

    /** true si el envío pendiente merece otro intento cuando haya internet. */
    fun isRetryable(errorCode: String?): Boolean = errorCode == null || errorCode !in permanentCodes

    /**
     * El widget no necesita gastar red en su sincronización periódica cuando: yo estoy desactivado, no hay nada
     * pendiente, ya tengo la lista de amigos, ninguno está en línea (nadie muestra canción) y sincronicé hace poco.
     * Los avisos push siguen llegando solos si un amigo se pone en línea o llega una solicitud.
     */
    fun skipIdleSync(
        online: Boolean,
        pending: Boolean,
        acceptedFriends: Int,
        anyFriendVisible: Boolean,
        lastSyncAt: Long,
        now: Long
    ): Boolean {
        if (online || pending) return false
        if (acceptedFriends == 0 || anyFriendVisible) return false
        return now - lastSyncAt in 0 until IDLE_RESYNC_MS
    }

    /** Posición de la canción al enviar un estado que se quedó esperando internet: si sonaba, ya avanzó. */
    fun adjustedPosition(posMs: Long, playing: Boolean, storedAtMs: Long, nowMs: Long): Long {
        val elapsed = if (playing) (nowMs - storedAtMs).coerceAtLeast(0L) else 0L
        return (posMs.coerceAtLeast(0L) + elapsed).coerceAtMost(36_000_000L)
    }
}
