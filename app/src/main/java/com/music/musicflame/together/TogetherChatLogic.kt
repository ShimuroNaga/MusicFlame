package com.music.musicflame.together

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.setValue
import com.google.firebase.database.ServerValue
import com.music.musicflame.R
import com.music.musicflame.together.TogetherManager.Companion.CHAT_MAX_CHARS
import com.music.musicflame.together.TogetherManager.Companion.CHAT_MIN_INTERVAL_MS
import com.music.musicflame.together.TogetherManager.Companion.CHAT_REPLY_PREVIEW_CHARS
import com.music.musicflame.together.TogetherManager.Companion.TAG
import com.music.musicflame.together.TogetherManager.Status
import com.music.musicflame.together.TogetherManager.ChatMessage

/** La pantalla del chat avisa si está abierta: al abrirla se borran los no leídos y la notificación. */
internal fun TogetherManager.setChatOpenImpl(visible: Boolean) {
    chatVisible = visible
    if (visible) {
        chatUnread = 0; chatUnreadLines.clear()
        TogetherNotifications.cancelChat(appContext)
    }
}

internal fun TogetherManager.onChatArrived(fresh: List<ChatMessage>) {
    chatUnread += fresh.size
    fresh.forEach { chatUnreadLines.add("${it.name}: ${it.text}") }
    while (chatUnreadLines.size > 5) chatUnreadLines.removeAt(0)
    TogetherNotifications.showChat(appContext, chatUnread, chatUnreadLines.toList())
}

internal fun TogetherManager.chatFailed(t: Throwable) {
    Log.w(TAG, "Chat", t)
    val denied = t.message?.contains("permission denied", true) == true
    toast(appContext.getString(if (denied) R.string.tgm_firebase_denied else R.string.tgm_no_internet))
}

/**
 * Envía [text] al chat de la sala. Si [replyTo] no es null, el mensaje va como respuesta a ese mensaje
 * (se guarda quién lo escribió y una copia recortada de su texto). Devuelve true si se mandó.
 */
internal fun TogetherManager.sendChatImpl(text: String, replyTo: ChatMessage? = null): Boolean {
    val code = roomCode ?: return false
    val me = myUid() ?: return false
    if (status != Status.CONNECTED) return false
    val t = text.trim().take(CHAT_MAX_CHARS)
    if (t.isEmpty()) return false
    if (iAmChatMuted) { toast(appContext.getString(R.string.tgc_you_muted)); return false }
    val now = SystemClock.elapsedRealtime()
    if (now - lastChatSentAt < CHAT_MIN_INTERVAL_MS) return false   // anti-spam
    lastChatSentAt = now
    val msg = HashMap<String, Any>()
    msg["uid"] = me
    msg["name"] = displayName()
    msg["text"] = t
    msg["at"] = ServerValue.TIMESTAMP
    if (replyTo != null && !replyTo.isSystem && replyTo.text.isNotEmpty()) {
        msg["replyId"] = replyTo.id
        msg["replyUid"] = replyTo.uid
        msg["replyName"] = replyTo.name.take(40)
        msg["replyText"] = replyTo.text.take(CHAT_REPLY_PREVIEW_CHARS)
    }
    db.getReference("rooms/$code/chat").push().setValue(msg).addOnFailureListener { chatFailed(it) }
    return true
}

/** Cada quien borra lo suyo; los propietarios pueden borrar cualquier mensaje (no los avisos del sistema). */
internal fun TogetherManager.canDeleteChatImpl(m: ChatMessage): Boolean = !m.isSystem && (m.uid == myUid() || isOwner)

internal fun TogetherManager.deleteChatImpl(m: ChatMessage) {
    val code = roomCode ?: return
    if (!canDeleteChat(m)) return
    db.getReference("rooms/$code/chat/${m.id}").removeValue().addOnFailureListener { chatFailed(it) }
}

/** Un propietario puede expulsar/perdonar del chat a quien no sea propietario ni él mismo. */
internal fun TogetherManager.canModerateChatImpl(m: ChatMessage): Boolean =
    isOwner && !m.isSystem && m.uid != myUid() && m.uid != hostUid && owners.none { it.uid == m.uid }

/** Expulsa (muted = true) o perdona (false) a [m].uid del chat y deja un aviso discreto. */
internal fun TogetherManager.setChatMutedImpl(m: ChatMessage, muted: Boolean) {
    val code = roomCode ?: return
    val me = myUid() ?: return
    if (!canModerateChat(m)) return
    val key = db.getReference("rooms/$code/chat").push().key ?: return
    val updates = HashMap<String, Any?>()
    updates["chatMuted/${m.uid}"] = if (muted) true else null
    updates["chat/$key"] = mapOf(
        "uid" to me,
        "name" to displayName(),
        "type" to "sys",
        "event" to (if (muted) "mute" else "unmute"),
        "text" to m.name.take(40),
        "at" to ServerValue.TIMESTAMP
    )
    db.getReference("rooms/$code").updateChildren(updates).addOnFailureListener { chatFailed(it) }
}
