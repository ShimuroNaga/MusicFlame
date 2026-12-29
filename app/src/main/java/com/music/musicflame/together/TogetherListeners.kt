package com.music.musicflame.together

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import com.music.musicflame.R
import com.music.musicflame.together.TogetherManager.Companion.CHAT_LIMIT
import com.music.musicflame.together.TogetherManager.Companion.KEY_IS_HOST
import com.music.musicflame.together.TogetherManager.Companion.KEY_ROOM
import com.music.musicflame.together.TogetherManager.Companion.MAX_MEMBERS
import com.music.musicflame.together.TogetherManager.Companion.TAG
import com.music.musicflame.together.TogetherManager.Status
import com.music.musicflame.together.TogetherManager.Member
import com.music.musicflame.together.TogetherManager.Owner
import com.music.musicflame.together.TogetherManager.QueueItem
import com.music.musicflame.together.TogetherManager.ChatMessage

internal fun TogetherManager.attach(code: String, uid: String) {
    detach()
    roomCode = code
    isHost = hostUid == uid
    lastHostPlaying = null

    // 1) Presencia.
    //
    // CORRECCIÓN (Problema 1 — race condition):
    // Antes los listeners de members/state/queue/chat se adjuntaban de forma inmediata
    // en attach(), incluso ANTES de que registerPresence() terminara de escribir
    // members/$uid en la BD. Si el primer intento de slot fallaba (slot ocupado) y el
    // cliente reintentaba con slot+1, el nodo members/$uid no existía aún y Firebase
    // denegaba la lectura con "Permission denied" → onCancelled → Toast falso de error.
    //
    // SOLUCIÓN: los listeners que necesitan members/$uid para leer (members, state, queue,
    // chat, owners, skipVotes, chatMuted) se adjuntan dentro del callback onRegistered que
    // registerPresence invoca solo cuando updateChildren tuvo éxito, es decir, cuando
    // members/$uid ya existe. El listener de meta se adjunta antes porque su .read solo
    // exige auth != null (no depende de members/$uid).
    //
    // Al caerse la conexión Firebase marca mi nodo offline (y quita "missing");
    // el nodo NO se borra porque las reglas exigen existir en members para leer la sala
    // (si se borrara, al reconectar Firebase perdería el permiso de lectura).
    // Los miembros offline NO se muestran (ver listener de miembros), así no quedan fantasmas.
    val myRef = db.getReference("rooms/$code/members/$uid")
    myPresenceRef = myRef
    reportedMissing = null

    // 2) Meta: se adjunta ANTES del registerPresence porque su .read solo exige auth != null.
    // Si la sala desaparece, el anfitrión la cerró. También trae quién es el anfitrión
    // actual (puede cambiar por traspaso o ascenso) y quién tiene el control de la música.
    metaRef = db.getReference("rooms/$code/meta").also { ref ->
        metaListener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (!s.exists()) {
                    if (status == Status.CONNECTED) {
                        scope.launch {
                            toast(appContext.getString(R.string.tgm_host_closed))
                            leaveInternal(removeRemote = false)
                        }
                    }
                    return
                }
                val me = auth.currentUser?.uid
                val newHost = s.child("hostUid").getValue(String::class.java)
                if (newHost != null && newHost != hostUid) {
                    hostUid = newHost
                    val nowHost = newHost == me
                    val wasHost = isHost
                    persistRoom(code, nowHost)
                    val remapped = members.map { it.copy(isHost = it.uid == newHost) }
                        .sortedWith(compareByDescending<Member> { it.isHost }.thenBy { it.name.lowercase() })
                    members.clear(); members.addAll(remapped)
                    if (nowHost && !wasHost) toast(appContext.getString(R.string.tgq_you_are_host_now))
                }
                val oldCtrl = controllerUid
                val newCtrl = s.child("controllerUid").getValue(String::class.java)
                controllerUid = newCtrl
                if (newCtrl == me && oldCtrl != me && !claiming && !iHaveTrack) {
                    // Me pasaron el control (o lo tomé por relevo): toca mi canción de la cola.
                    scope.launch { delay(300); takeTurn() }
                }
                if (newCtrl != me && oldCtrl == me) iHaveTrack = false
                evaluateIdle(); evaluateTakeover(); evaluatePromotion()
                evaluateMissing(); recomputeVotes()
            }
            override fun onCancelled(e: DatabaseError) {}
        }
        ref.addValueEventListener(requireNotNull(metaListener) { "metaListener es null" })
    }

    // Función local que adjunta todos los listeners que requieren members/$uid.
    // Se llama desde registerPresence (éxito del primer updateChildren) y también
    // desde el listener de .info/connected cuando Firebase reconecta.
    // La bandera listenersAttached evita adjuntar duplicados si Firebase reconecta
    // mientras ya estaban activos (p. ej. reconexión rápida sin llegar a detach).
    var listenersAttached = false
    fun attachMemberDependentListeners() {
        if (listenersAttached) return
        listenersAttached = true

        // 3) Miembros.
        membersRef = db.getReference("rooms/$code/members").also { ref ->
            membersListener = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) {
                    val list = s.children.mapNotNull { c ->
                        val id = c.key ?: return@mapNotNull null
                        val online = c.child("online").getValue(Boolean::class.java) ?: false
                        // Los nodos viejos con online=false son fantasmas de versiones anteriores: se ignoran.
                        if (!online) return@mapNotNull null
                        Member(
                            uid = id,
                            name = c.child("name").getValue(String::class.java) ?: appContext.getString(R.string.tgm_guest),
                            online = true,
                            isHost = id == hostUid,
                            missing = c.child("missing").getValue(String::class.java),
                            avatar = c.child("avatar").getValue(String::class.java),
                            look = c.child("look").getValue(String::class.java),
                            joinedAt = (c.child("joinedAt").value as? Number)?.toLong() ?: 0L
                        )
                    }.sortedWith(compareByDescending<Member> { it.isHost }.thenBy { it.name.lowercase() })
                    members.clear(); members.addAll(list)
                    list.forEach { m -> m.avatar?.let { a -> chatAvatars[m.uid] = a } }
                    // Tope de MAX_MEMBERS conectados: sobran los que entraron al final (el anfitrión nunca).
                    val over = TogetherQueueLogic.overflowUids(
                        list.map { TogetherQueueLogic.OnlineEntry(it.uid, it.joinedAt, it.isHost) }, MAX_MEMBERS
                    )
                    if (over.isNotEmpty()) {
                        if (uid in over) {
                            scope.launch {
                                toast(appContext.getString(R.string.tgm_room_full, MAX_MEMBERS))
                                leaveInternal(removeRemote = true)
                            }
                            return
                        }
                        // Respaldo: quien cumple las reglas se sale solo (arriba). Si pasado un margen sigue
                        // sobrando alguien (cliente modificado), el anfitrión lo saca y lo bloquea.
                        if (isHost) scheduleOverflowEnforcement(code)
                    }
                    if (status == Status.CONNECTING) {
                        status = Status.CONNECTED; statusDetail = ""
                    }
                    evaluateMissing()
                    evaluateIdle(); evaluateTakeover(); evaluatePromotion(); recomputeVotes()
                }
                override fun onCancelled(e: DatabaseError) {
                    scope.launch { handleMembersCancelled(code, uid, e) }
                }
            }
            ref.addValueEventListener(requireNotNull(membersListener) { "membersListener es null" })
        }

        // 4) Propietarios.
        ownersRef = db.getReference("rooms/$code/owners").also { ref ->
            ownersListener = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) {
                    val list = s.children.mapNotNull { c ->
                        val id = c.key ?: return@mapNotNull null
                        Owner(
                            uid = id,
                            name = c.child("name").getValue(String::class.java) ?: appContext.getString(R.string.tgm_guest),
                            since = (c.child("since").value as? Number)?.toLong() ?: 0L
                        )
                    }.sortedWith(compareBy<Owner>({ it.since }, { it.uid }))
                    owners.clear(); owners.addAll(list)
                    // Salas creadas con la versión anterior: el anfitrión aún no figura como propietario.
                    if (hostUid == uid && list.none { it.uid == uid }) {
                        db.getReference("rooms/$code/owners/$uid")
                            .setValue(mapOf("name" to displayName(), "since" to ServerValue.TIMESTAMP))
                    }
                    evaluateIdle(); evaluateTakeover(); evaluatePromotion(); recomputeVotes()
                }
                override fun onCancelled(e: DatabaseError) {}
            }
            ref.addValueEventListener(requireNotNull(ownersListener) { "ownersListener es null" })
        }

        // 5) Lista de espera.
        queueRef = db.getReference("rooms/$code/queue").also { ref ->
            queueListener = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) {
                    val list = s.children.mapNotNull { c ->
                        val id = c.key ?: return@mapNotNull null
                        val title = c.child("title").getValue(String::class.java) ?: return@mapNotNull null
                        QueueItem(
                            id = id,
                            title = title,
                            artist = c.child("artist").getValue(String::class.java) ?: "",
                            duration = (c.child("duration").value as? Number)?.toLong() ?: 0L,
                            addedBy = c.child("addedBy").getValue(String::class.java) ?: return@mapNotNull null,
                            addedByName = c.child("addedByName").getValue(String::class.java) ?: "",
                            pos = (c.child("pos").value as? Number)?.toDouble() ?: 0.0
                        )
                    }.sortedWith(compareBy<QueueItem>({ it.pos }, { it.id }))
                    queue.clear(); queue.addAll(list)
                    myQueuedSongs.keys.retainAll(list.map { it.id }.toSet())
                    evaluateIdle()
                }
                override fun onCancelled(e: DatabaseError) {}
            }
            ref.addValueEventListener(requireNotNull(queueListener) { "queueListener es null" })
        }

        // 6) Votos para saltar.
        votesRef = db.getReference("rooms/$code/skipVotes").also { ref ->
            votesListener = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) {
                    voteMap.clear()
                    s.children.forEach { c ->
                        val id = c.key ?: return@forEach
                        c.getValue(String::class.java)?.let { voteMap[id] = it }
                    }
                    recomputeVotes()
                }
                override fun onCancelled(e: DatabaseError) {}
            }
            ref.addValueEventListener(requireNotNull(votesListener) { "votesListener es null" })
        }

        // 6b) Chat de la sala: últimos CHAT_LIMIT mensajes + lista de expulsados del chat.
        chatBaselineDone = false
        chatQuery = db.getReference("rooms/$code/chat").limitToLast(CHAT_LIMIT).also { q ->
            chatListener = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) {
                    val me = myUid()
                    val list = s.children.mapNotNull { c ->
                        val id = c.key ?: return@mapNotNull null
                        val sender = c.child("uid").getValue(String::class.java) ?: return@mapNotNull null
                        val text = c.child("text").getValue(String::class.java) ?: return@mapNotNull null
                        ChatMessage(
                            id = id,
                            uid = sender,
                            name = c.child("name").getValue(String::class.java) ?: "",
                            text = text,
                            at = (c.child("at").value as? Number)?.toLong() ?: serverNow(),
                            isSystem = c.child("type").getValue(String::class.java) == "sys",
                            event = c.child("event").getValue(String::class.java),
                            replyId = c.child("replyId").getValue(String::class.java),
                            replyUid = c.child("replyUid").getValue(String::class.java),
                            replyName = c.child("replyName").getValue(String::class.java),
                            replyText = c.child("replyText").getValue(String::class.java)
                        )
                    }
                    val known = chat.map { it.id }.toHashSet()
                    // El primer snapshot es el historial: no cuenta como "nuevo".
                    val fresh = if (chatBaselineDone) list.filter { it.id !in known && !it.isSystem && it.uid != me } else emptyList()
                    chat.clear(); chat.addAll(list)
                    chatBaselineDone = true
                    if (fresh.isNotEmpty() && !chatVisible) onChatArrived(fresh)
                }
                override fun onCancelled(e: DatabaseError) {
                    Log.w(TAG, "chat cancelled: ${e.message}")
                }
            }
            q.addValueEventListener(requireNotNull(chatListener) { "chatListener es null" })
        }
        chatMutedRef = db.getReference("rooms/$code/chatMuted").also { ref ->
            chatMutedListener = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) {
                    val wasMuted = iAmChatMuted
                    val ids = s.children.mapNotNull { it.key }
                    chatMutedUids.clear(); chatMutedUids.addAll(ids)
                    if (!wasMuted && iAmChatMuted) toast(appContext.getString(R.string.tgc_you_muted))
                }
                override fun onCancelled(e: DatabaseError) {}
            }
            ref.addValueEventListener(requireNotNull(chatMutedListener) { "chatMutedListener es null" })
        }

        // 7) Estado de reproducción. Todos lo escuchan; solo el controlador lo publica.
        stateRef = db.getReference("rooms/$code/state")
        stateListener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (isController) return // soy yo quien publica; no me sigo a mí mismo
                val st = parseState(s)
                if (st == null) {
                    // Sala libre: nadie está reproduciendo.
                    latestHostState = null
                    nowPlayingText = null; nowAddedByName = null; missingSongText = null
                    reportMissing(null)
                    recomputeVotes()
                    return
                }
                latestHostState = st
                nowAddedByName = st.addedByName
                recomputeVotes()
                scope.launch { applyHostState(st) }
            }
            override fun onCancelled(e: DatabaseError) {
                Log.w(TAG, "state cancelled: ${e.message}")
            }
        }
        requireNotNull(stateRef) { "stateRef es null" }.addValueEventListener(requireNotNull(stateListener) { "stateListener es null" })

        startPublishing()
    }

    // Registra presencia y adjunta los listeners dependientes solo cuando members/$uid
    // se haya escrito con éxito (callback onRegistered).
    registerPresence(myRef, onRegistered = { attachMemberDependentListeners() })

    // Listener de reconexión: cuando Firebase vuelve a conectar después de una caída,
    // se re-registra presencia (el nodo de onDisconnect ya se ejecutó y online=false).
    // Si los listeners ya están activos, NO se adjuntan de nuevo (la bandera lo evita);
    // si se habían caído por un detach intermedio, attachMemberDependentListeners() los recrea.
    connectedRef = db.getReference(".info/connected").also { ref ->
        connectedListener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (s.getValue(Boolean::class.java) != true) return
                // Tras reconectar hay que volver a avisar si me falta la canción.
                reportedMissing = null
                // Re-registra presencia; el callback adjunta listeners solo si aún no están.
                registerPresence(myRef, onRegistered = { attachMemberDependentListeners() })
            }
            override fun onCancelled(e: DatabaseError) {}
        }
        ref.addValueEventListener(requireNotNull(connectedListener) { "connectedListener es null" })
    }
}

internal fun TogetherManager.detach() {
    overflowJob?.cancel(); overflowJob = null
    publishJobs.forEach { it.cancel() }; publishJobs.clear()
    metaListener?.let { metaRef?.removeEventListener(it) }
    membersListener?.let { membersRef?.removeEventListener(it) }
    stateListener?.let { stateRef?.removeEventListener(it) }
    connectedListener?.let { connectedRef?.removeEventListener(it) }
    ownersListener?.let { ownersRef?.removeEventListener(it) }
    queueListener?.let { queueRef?.removeEventListener(it) }
    votesListener?.let { votesRef?.removeEventListener(it) }
    chatListener?.let { chatQuery?.removeEventListener(it) }
    chatMutedListener?.let { chatMutedRef?.removeEventListener(it) }
    chatListener = null; chatQuery = null; chatMutedListener = null; chatMutedRef = null
    chatBaselineDone = false
    chat.clear(); chatMutedUids.clear(); chatAvatars.clear()
    chatUnread = 0; chatUnreadLines.clear()
    TogetherNotifications.cancelChat(appContext)
    metaListener = null; membersListener = null; stateListener = null; connectedListener = null
    ownersListener = null; queueListener = null; votesListener = null
    metaRef = null; membersRef = null; stateRef = null; connectedRef = null
    ownersRef = null; queueRef = null; votesRef = null
    idleJob?.cancel(); takeoverJob?.cancel(); promotionJob?.cancel()
    idleJob = null; takeoverJob = null; promotionJob = null
    latestHostState = null; downloadingKey = null
}

internal suspend fun TogetherManager.leaveInternal(removeRemote: Boolean) {
    val code = roomCode
    val uid = auth.currentUser?.uid
    val wasHost = isHost
    // Si yo tenía el control, lo suelto para que el siguiente de la cola siga la música.
    if (isController) releaseControlNow()
    // Evita que un borrado de presencia pendiente ensucie la sala después de salir.
    try { myPresenceRef?.onDisconnect()?.cancel() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
    myPresenceRef = null
    val myQueueIds = queue.filter { it.addedBy == uid }.map { it.id }
    detach()
    // Limpieza de archivos compartidos: borra lo subido (cualquier propietario puede haber subido) y lo descargado.
    deleteUploadedFiles()
    clearDownloads()
    if (removeRemote && code != null && uid != null) {
        try {
            if (wasHost) {
                db.getReference("rooms/$code").removeValue().await()
            } else {
                // Mis canciones en espera ya no se podrían reproducir (solo yo tengo el archivo).
                if (myQueueIds.isNotEmpty()) {
                    db.getReference("rooms/$code/queue")
                        .updateChildren(myQueueIds.associateWith { null as Any? }).await()
                }
                try { db.getReference("rooms/$code/owners/$uid").removeValue().await() } catch (_err: Throwable) { com.music.musicflame.data.AppLog.caught(_err);}
                db.getReference("rooms/$code/members/$uid").removeValue().await()
            }
        } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t);
            Log.w(TAG, "No se pudo limpiar la sala", t)
        }
    }
    roomCode = null; isHost = false; hostUid = null
    members.clear(); owners.clear(); queue.clear(); voteMap.clear(); myQueuedSongs.clear()
    controllerUid = null; currentTrackId = null; iHaveTrack = false; claiming = false
    skipVotes = 0; iVotedSkip = false; nowAddedByName = null
    nowPlayingText = null; missingSongText = null
    uploadPrompt = null; transferText = null; transferProgress = null
    declinedKeys.clear(); reportedMissing = null
    status = Status.IDLE; statusDetail = ""
    prefs.edit().remove(KEY_ROOM).remove(KEY_IS_HOST).apply()
}

// ================= Controlador: publicar =================
