package com.music.musicflame.together

import android.os.SystemClock
import androidx.compose.runtime.getValue
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.delay
import kotlin.math.abs
import com.music.musicflame.R
import com.music.musicflame.together.TogetherManager.Companion.DRIFT_LIMIT_MS
import com.music.musicflame.together.TogetherManager.Companion.MAX_MEMBERS
import com.music.musicflame.together.TogetherManager.Companion.songKey
import com.music.musicflame.together.TogetherManager.HostState

internal fun TogetherManager.parseState(s: DataSnapshot): HostState? {
    if (!s.exists()) return null
    val title = s.child("title").getValue(String::class.java) ?: return null
    return HostState(
        title = title,
        artist = s.child("artist").getValue(String::class.java) ?: "",
        duration = s.child("duration").getValue(Long::class.java) ?: 0L,
        isPlaying = s.child("isPlaying").getValue(Boolean::class.java) ?: false,
        positionMs = s.child("positionMs").getValue(Long::class.java) ?: 0L,
        updatedAt = s.child("updatedAt").getValue(Long::class.java) ?: serverNow(),
        filePath = s.child("filePath").getValue(String::class.java),
        trackId = s.child("trackId").getValue(String::class.java),
        addedBy = s.child("addedBy").getValue(String::class.java),
        addedByName = s.child("addedByName").getValue(String::class.java)
    )
}

internal fun TogetherManager.expectedPosition(st: HostState): Long {
    val elapsed = if (st.isPlaying) (serverNow() - st.updatedAt).coerceAtLeast(0L) else 0L
    return (st.positionMs + elapsed).coerceAtLeast(0L)
}

internal suspend fun TogetherManager.applyHostState(st: HostState) {
    nowPlayingText = if (st.artist.isBlank()) st.title else "${st.title} – ${st.artist}"
    val local = playerManager.currentSong.value
    val sameSong = local != null && songKey(local.title, local.artist) == st.key

    if (!sameSong) {
        // Evita lanzar playSong() varias veces seguidas mientras el reproductor carga.
        val now = SystemClock.elapsedRealtime()
        if (lastRequestedKey == st.key && now - lastRequestedAt < 4000) return
        val mine = findLocalSong(st) ?: downloadedSongFor(st)
        if (mine == null) {
            missingSongText = nowPlayingText
            reportMissing(st.key)          // el anfitrión verá "¿subirla?"
            if (st.filePath != null) startDownload(st)  // ya la subió: se descarga sola
            return
        }
        missingSongText = null
        reportMissing(null)
        lastRequestedKey = st.key; lastRequestedAt = now
        playLocal(mine)
        delay(900) // damos tiempo a que el reproductor cargue antes de saltar a la posición
        playerManager.seekTo(expectedPosition(st))
        if (!st.isPlaying) playerManager.pause()
        lastHostPlaying = st.isPlaying
        return
    }

    missingSongText = null
    reportMissing(null)
    val playing = playerManager.isPlayingState.value

    // Cambió play/pausa en el anfitrión → alineamos. (Si TÚ pausas a mano, no te forzamos a
    // seguir hasta que el anfitrión cambie play/pausa o la canción.)
    if (st.isPlaying != lastHostPlaying) {
        if (st.isPlaying && !playing) playerManager.togglePlayPause()
        if (!st.isPlaying && playing) playerManager.pause()
    }
    lastHostPlaying = st.isPlaying

    // Corrección de desfase.
    if (st.isPlaying && playerManager.isPlayingState.value) {
        val drift = abs(playerManager.currentPosition - expectedPosition(st))
        if (drift > DRIFT_LIMIT_MS) playerManager.seekTo(expectedPosition(st))
    } else if (!st.isPlaying) {
        if (abs(playerManager.currentPosition - st.positionMs) > DRIFT_LIMIT_MS) playerManager.seekTo(st.positionMs)
    }
}

/** Programa "offline al caerse" y me marca online. Las dos llamadas salen en orden por la misma conexión. */
internal fun TogetherManager.registerPresence(myRef: DatabaseReference) {
    myRef.onDisconnect().updateChildren(mapOf<String, Any?>("online" to false, "missing" to null))
    myRef.updateChildren(
        mapOf(
            "name" to displayName(),
            "online" to true,
            "joinedAt" to ServerValue.TIMESTAMP,
            "avatar" to TogetherAvatar.load(appContext)
        )
    ).addOnFailureListener {
        fail(it, appContext.getString(R.string.tgm_join_failed, MAX_MEMBERS))
    }
}

// ================= Propietarios, lista de espera y votos =================
