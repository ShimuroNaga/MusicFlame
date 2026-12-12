package com.music.musicflame.together

import com.music.musicflame.R
import com.music.musicflame.data.Song
import kotlinx.coroutines.launch
import java.io.File
import com.music.musicflame.together.TogetherManager.Claim

/** Lo que se le ofrece al usuario al tocar una canción de una lista (álbum, artista o género) con la sala conectada. */
data class TogetherBatchOffer(val song: Song, val list: List<Song>)

/** Reglas puras del lote (sin Firebase): la SUMA de los archivos elegidos no puede pasar del presupuesto. */
object TogetherBatchLogic {
    /** Presupuesto total del lote: 25 MB sumando todas las canciones elegidas. */
    const val BUDGET_BYTES = 25L * 1024L * 1024L

    /** ¿Cabe una canción de [size] bytes si ya hay [used] bytes elegidos? */
    fun fits(used: Long, size: Long, budget: Long = BUDGET_BYTES): Boolean = used + size <= budget

    /** Orden de envío: la que se tocó va primero (si sigue elegida) y el resto en el orden de la lista. */
    fun orderFor(tapped: Song, list: List<Song>, chosen: Set<Long>): List<Song> {
        val picked = list.filter { it.id in chosen }
        val first = picked.firstOrNull { it.id == tapped.id } ?: return picked
        return listOf(first) + picked.filter { it.id != tapped.id }
    }
}

/** Tamaño del archivo si se puede compartir por la sala (existe y tiene una extensión permitida). */
internal fun shareableSize(song: Song): Long? {
    val f = File(song.path)
    if (!f.isFile) return null
    if (f.extension.lowercase() !in SupabaseSalas.EXTENSIONS) return null
    return f.length().takeIf { it > 0L }
}

/**
 * ¿Hay que ofrecer elegir canciones? Solo con la sala conectada, siendo propietario, si la tocada se puede
 * compartir y la lista tiene más canciones. Devuelve null si no (entonces se reproduce normal).
 */
fun TogetherManager.batchOfferFor(song: Song, list: List<Song>): TogetherBatchOffer? {
    if (roomCode == null || status != TogetherManager.Status.CONNECTED || !isOwner) return null
    if (list.size < 2 || shareableSize(song) == null) return null
    return TogetherBatchOffer(song, list)
}

/** Reproduce (o toma el control con) la primera y manda el resto a la lista de espera, en orden. */
fun TogetherManager.playBatch(songs: List<Song>) {
    val first = songs.firstOrNull() ?: return
    if (roomCode == null || status != TogetherManager.Status.CONNECTED) {
        playerManager.playSong(first, songs); return
    }
    if (!isOwner) { toast(appContext.getString(R.string.tgq_only_owners)); return }
    scope.launch {
        val code = roomCode ?: return@launch
        val me = myUid() ?: return@launch
        if (isController) {
            playAsController(first)
        } else {
            claiming = true
            try {
                when (claimTransaction(code, me)) {
                    Claim.WON -> { controllerUid = me; playAsController(first) }
                    Claim.LOST -> enqueue(first, silent = true)
                    Claim.ERROR -> {
                        toast(appContext.getString(R.string.tgq_rules_hint))
                        playLocal(first)
                        return@launch
                    }
                }
            } finally {
                claiming = false
            }
        }
        var count = 1
        for (s in songs.drop(1)) {
            if (!enqueue(s, silent = true)) break
            count++
        }
        toast(appContext.getString(R.string.tgq_batch_done, count))
    }
}
