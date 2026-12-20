package com.music.musicflame.together

import android.util.Log
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import com.music.musicflame.together.TogetherManager.Companion.TAG
import com.music.musicflame.together.TogetherManager.QueueItem

internal fun TogetherManager.clearSkipVotes() {
    val code = roomCode ?: return
    if (!isController) return
    try { db.getReference("rooms/$code/skipVotes").removeValue() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
}

/** Cuenta los votos válidos (propietarios conectados, para la canción actual) y salta si alcanzan. */
internal fun TogetherManager.recomputeVotes() {
    val trackId = if (isController) currentTrackId else latestHostState?.trackId
    if (trackId == null) { skipVotes = 0; iVotedSkip = false; return }
    val onlineOwners = owners.map { it.uid }.filter { it in onlineUids() }.toSet()
    val valid = voteMap.filter { (uid, t) -> t == trackId && uid in onlineOwners && uid != controllerUid }.keys
    skipVotes = valid.size
    iVotedSkip = myUid()?.let { it in valid } == true
    if (isController && iHaveTrack && TogetherQueueLogic.skipPasses(valid.size, onlineOwners.size)) {
        scope.launch { advanceQueue() }
    }
}

/** Propietario (no controlador): vota para saltar la canción actual, o retira su voto. */
internal fun TogetherManager.toggleSkipVoteImpl() {
    val code = roomCode ?: return
    val me = myUid() ?: return
    if (!isOwner || isController) return
    val trackId = latestHostState?.trackId ?: return
    val ref = db.getReference("rooms/$code/skipVotes/$me")
    if (voteMap[me] == trackId) ref.removeValue() else ref.setValue(trackId)
}

/** Quitar de la cola: cada quien lo suyo; el anfitrión puede quitar cualquiera. */
internal fun TogetherManager.removeFromQueueImpl(item: QueueItem) {
    if (item.addedBy != myUid() && !isHost) return
    removeQueueItem(item.id)
}

internal fun TogetherManager.removeQueueItem(id: String) {
    val code = roomCode ?: return
    queue.removeAll { it.id == id }
    myQueuedSongs.remove(id)
    try { db.getReference("rooms/$code/queue/$id").removeValue() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
}

/** Arrastrar: mueve el elemento [from] al lugar [to] (solo propietarios). */
internal fun TogetherManager.moveQueueItemImpl(from: Int, to: Int) {
    val code = roomCode ?: return
    if (!isOwner) return
    val items = queue.toList()
    if (from !in items.indices || to !in items.indices || from == to) return
    val moved = items[from]
    val positions = items.map { it.pos }
    val rest = positions.filterIndexed { i, _ -> i != from }
    if (TogetherQueueLogic.needsRenumber(rest.getOrNull(to - 1), rest.getOrNull(to))) {
        // Las posiciones quedaron demasiado juntas: se renumera toda la cola de una vez.
        val order = items.toMutableList().also { it.removeAt(from); it.add(to, moved) }
        val nums = TogetherQueueLogic.renumbered(order.size)
        val update = HashMap<String, Any?>()
        order.forEachIndexed { i, q -> update["${q.id}/pos"] = nums[i] }
        db.getReference("rooms/$code/queue").updateChildren(update)
    } else {
        val np = TogetherQueueLogic.newPositionForMove(positions, from, to)
        db.getReference("rooms/$code/queue/${moved.id}/pos").setValue(np)
    }
}

/** Borra de Supabase el archivo que subí para una canción que ya terminó. */
internal suspend fun TogetherManager.cleanupUpload(key: String?) {
    if (key == null) return
    val path = uploadedPaths.remove(key) ?: return
    persistUploadedPaths()
    try { SupabaseSalas.delete(listOf(path)) } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t); Log.w(TAG, "No se pudo borrar el archivo", t) }
}

// ---------- Administración de propietarios (solo anfitrión) ----------
