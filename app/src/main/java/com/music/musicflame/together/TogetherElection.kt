package com.music.musicflame.together

import android.util.Log
import androidx.compose.runtime.setValue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import com.music.musicflame.together.TogetherManager.Companion.PROMOTION_GRACE_MS
import com.music.musicflame.together.TogetherManager.Companion.TAG
import com.music.musicflame.together.TogetherManager.Companion.TAKEOVER_GRACE_MS
import com.music.musicflame.together.TogetherManager.Companion.songKey
import com.music.musicflame.together.TogetherManager.Status
import com.music.musicflame.together.TogetherManager.UploadPrompt
import com.music.musicflame.together.TogetherManager.Claim

/** Sala libre y la primera de la cola es MÍA (y su autor está conectado): tomo el control. */
internal fun TogetherManager.evaluateIdle() {
    if (status != Status.CONNECTED || controllerUid != null || claiming) return
    val me = myUid() ?: return
    if (!isOwner || queue.isEmpty()) return
    val idx = TogetherQueueLogic.firstPlayableIndex(queue.map { it.addedBy }, onlineUids())
    if (idx < 0 || queue[idx].addedBy != me) return
    if (idleJob?.isActive == true) return
    idleJob = scope.launch {
        delay(600)
        if (controllerUid != null || claiming) return@launch
        val code = roomCode ?: return@launch
        claiming = true
        try {
            if (claimTransaction(code, me) == Claim.WON) {
                controllerUid = me; iHaveTrack = false
                advanceQueue()
            }
        } finally {
            claiming = false
        }
    }
}

/** El controlador se cayó: el propietario conectado más antiguo toma el control tras una espera. */
internal fun TogetherManager.evaluateTakeover() {
    if (status != Status.CONNECTED) return
    val ctrl = controllerUid
    if (ctrl == null || ctrl in onlineUids()) { takeoverJob?.cancel(); takeoverJob = null; return }
    val me = myUid() ?: return
    val winner = TogetherQueueLogic.oldestOnlineOwner(owners.associate { it.uid to it.since }, onlineUids(), exclude = ctrl)
    if (winner != me || takeoverJob?.isActive == true) return
    takeoverJob = scope.launch {
        delay(TAKEOVER_GRACE_MS)
        if (controllerUid != ctrl || ctrl in onlineUids()) return@launch
        val code = roomCode ?: return@launch
        claiming = true
        try {
            if (swapValue("rooms/$code/meta/controllerUid", ctrl, me)) {
                controllerUid = me; iHaveTrack = false
                try { db.getReference("rooms/$code/state").removeValue() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
                advanceQueue()
            }
        } finally {
            claiming = false
        }
    }
}

/** El anfitrión se cayó: el propietario conectado más antiguo asciende a anfitrión (la sala sigue). */
internal fun TogetherManager.evaluatePromotion() {
    if (status != Status.CONNECTED) return
    val host = hostUid
    if (host == null || host in onlineUids()) { promotionJob?.cancel(); promotionJob = null; return }
    val me = myUid() ?: return
    val winner = TogetherQueueLogic.oldestOnlineOwner(owners.associate { it.uid to it.since }, onlineUids(), exclude = host)
    if (winner != me || promotionJob?.isActive == true) return
    promotionJob = scope.launch {
        delay(PROMOTION_GRACE_MS)
        if (hostUid != host || host in onlineUids()) return@launch
        val code = roomCode ?: return@launch
        if (swapValue("rooms/$code/meta/hostUid", host, me)) {
            try { db.getReference("rooms/$code/meta/hostName").setValue(displayName()) } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
        }
    }
}

// ================= Compartir canciones (Supabase) =================

/** Invitado: avisa en mi nodo qué canción me falta (o la quita cuando ya la tengo). */
internal fun TogetherManager.reportMissing(key: String?) {
    if (reportedMissing == key) return
    reportedMissing = key
    val code = roomCode ?: return
    val uid = auth.currentUser?.uid ?: return
    try {
        val ref = db.getReference("rooms/$code/members/$uid/missing")
        if (key == null) ref.removeValue() else ref.setValue(key)
    } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
        Log.w(TAG, "No se pudo avisar la canción faltante", t)
    }
}

/** Controlador: ¿a alguien le falta lo que suena? Si sí, prepara la pregunta de subir el archivo. */
internal fun TogetherManager.evaluateMissing() {
    if (!isController || !iHaveTrack || status != Status.CONNECTED) { return }
    val song = playerManager.currentSong.value
    if (song == null) { uploadPrompt = null; return }
    val key = songKey(song.title, song.artist)
    val me = myUid()
    val who = members.filter { it.uid != me && it.online && it.missing == key }
    if (who.isEmpty()) { uploadPrompt = null; return }
    if (uploading || key in declinedKeys || uploadedPaths.containsKey(key)) return
    val file = File(song.path)
    if (!file.isFile) { uploadPrompt = null; return } // p. ej. una canción de YouTube: no hay archivo que subir
    val size = file.length()
    val current = uploadPrompt
    if (current != null && current.key == key && current.who == who.map { it.name } && current.sizeBytes == size) return
    uploadPrompt = UploadPrompt(
        key = key, title = song.title, artist = song.artist,
        who = who.map { it.name }, sizeBytes = size, tooBig = size > SupabaseSalas.MAX_BYTES
    )
}
