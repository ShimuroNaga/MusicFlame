package com.music.musicflame.together

import android.util.Log
import androidx.compose.runtime.setValue
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import com.music.musicflame.R
import com.music.musicflame.together.TogetherManager.Companion.MAX_MEMBERS
import com.music.musicflame.together.TogetherManager.Companion.MAX_OWNERS
import com.music.musicflame.together.TogetherManager.Companion.OVERFLOW_GRACE_MS
import com.music.musicflame.together.TogetherManager.Companion.TAG

internal fun TogetherManager.addOwnerImpl(uid: String) {
    val code = roomCode ?: return
    if (!isHost) return
    if (!canAddOwner) { toast(appContext.getString(R.string.tgq_max_owners, MAX_OWNERS)); return }
    val name = members.firstOrNull { it.uid == uid }?.name ?: return
    db.getReference("rooms/$code/owners/$uid")
        .setValue(mapOf("name" to name, "since" to ServerValue.TIMESTAMP))
}

internal fun TogetherManager.removeOwnerImpl(uid: String) {
    val code = roomCode ?: return
    if (!isHost || uid == myUid()) return
    val theirQueue = queue.filter { it.addedBy == uid }.associate { it.id to (null as Any?) }
    db.getReference("rooms/$code/owners/$uid").removeValue()
    if (theirQueue.isNotEmpty()) db.getReference("rooms/$code/queue").updateChildren(theirQueue)
    db.getReference("rooms/$code/skipVotes/$uid").removeValue()
}

/**
 * Expulsar: la persona sale de la sala y ya no puede volver a entrar a ESTA sala
 * (a las demás sí). Solo el anfitrión; las reglas de Firebase también lo exigen.
 */
// ================= Chat =================

internal fun TogetherManager.kickMemberImpl(uid: String) {
    val code = roomCode ?: return
    if (!isHost || uid == myUid()) return
    val name = members.firstOrNull { it.uid == uid }?.name ?: return
    val updates = HashMap<String, Any?>()
    updates["banned/$uid"] = true
    updates["members/$uid"] = null
    updates["owners/$uid"] = null
    queue.filter { it.addedBy == uid }.forEach { updates["queue/${it.id}"] = null }
    if (controllerUid == uid) {
        // Era quien controlaba la música: la sala queda libre y sigue el siguiente de la cola.
        updates["state"] = null
        updates["skipVotes"] = null
        updates["meta/controllerUid"] = null
    } else {
        updates["skipVotes/$uid"] = null
    }
    db.getReference("rooms/$code").updateChildren(updates)
        .addOnSuccessListener { toast(appContext.getString(R.string.tgq_kicked_toast, name)) }
        .addOnFailureListener { fail(it) }
}

/** Espera un margen (para no tocar a quien se está saliendo solo) y expulsa a los que aún sobran. */
internal fun TogetherManager.scheduleOverflowEnforcement(code: String) {
    if (overflowJob?.isActive == true) return
    overflowJob = scope.launch {
        delay(OVERFLOW_GRACE_MS)
        if (roomCode != code || !isHost) return@launch
        val still = TogetherQueueLogic.overflowUids(
            members.map { TogetherQueueLogic.OnlineEntry(it.uid, it.joinedAt, it.isHost) }, MAX_MEMBERS
        )
        if (still.isEmpty()) return@launch
        val updates = HashMap<String, Any?>()
        still.forEach { extra ->
            updates["banned/$extra"] = true
            updates["members/$extra"] = null
            updates["owners/$extra"] = null
            updates["skipVotes/$extra"] = null
        }
        try { db.getReference("rooms/$code").updateChildren(updates).await() } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            Log.w(TAG, "No se pudo aplicar el tope de miembros", t)
        }
    }
}

internal suspend fun TogetherManager.isBanned(code: String, uid: String): Boolean =
    try { db.getReference("rooms/$code/banned/$uid").get().await().exists() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err); false }

/** Al expulsarme pierdo el permiso de lectura: Firebase cancela el listener y aquí lo distingo de un fallo real. */
internal suspend fun TogetherManager.handleMembersCancelled(code: String, uid: String, e: DatabaseError) {
    if (roomCode != code) return
    if (isBanned(code, uid)) {
        toast(appContext.getString(R.string.tgm_kicked_you))
        leaveInternal(removeRemote = false)
    } else {
        fail(e.toException(), appContext.getString(R.string.tgm_no_permission))
    }
}

/** Cambio de anfitrión: el elegido pasa a ser propietario (si no lo era) y anfitrión. */
internal fun TogetherManager.transferHostImpl(uid: String) {
    val code = roomCode ?: return
    if (!isHost || uid == myUid()) return
    val name = members.firstOrNull { it.uid == uid }?.name ?: return
    scope.launch {
        try {
            if (owners.none { it.uid == uid }) {
                if (!canAddOwner) { toast(appContext.getString(R.string.tgq_max_owners, MAX_OWNERS)); return@launch }
                db.getReference("rooms/$code/owners/$uid")
                    .setValue(mapOf("name" to name, "since" to ServerValue.TIMESTAMP)).await()
            }
            db.getReference("rooms/$code/meta/hostName").setValue(name)
            db.getReference("rooms/$code/meta/hostUid").setValue(uid).await()
            toast(appContext.getString(R.string.tgq_host_changed, name))
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            fail(t)
        }
    }
}

// ---------- Relevos automáticos ----------
