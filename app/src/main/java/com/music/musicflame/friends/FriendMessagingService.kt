package com.music.musicflame.friends

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.music.musicflame.R
import com.music.musicflame.data.LanguageManager

class FriendMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (!FriendsRepository.isEnrolled(this)) return
        when (message.data["type"]) {
            "now" -> FriendsRepository.applyPush(this, message.data)
            "refresh" -> FriendsRepository.syncInBackground(this)
            "request" -> {
                FriendsRepository.syncInBackground(this)
                notifyRequest(message.data["name"].orEmpty())
            }
        }
    }

    /** Avisa de una solicitud nueva sin tener que abrir la app (solo si el permiso de notificaciones está dado). */
    private fun notifyRequest(name: String) {
        val allowed = android.os.Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val c = LanguageManager.wrap(applicationContext)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(REQUEST_CHANNEL, c.getString(R.string.friends_title), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(this, 1, Intent(this, FriendsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            REQUEST_NOTIFICATION_ID,
            Notification.Builder(this, REQUEST_CHANNEL)
                .setSmallIcon(com.music.musicflame.ui.icons.styledRes(this@FriendMessagingService, R.drawable.ic_tile_play_pause))
                .setContentTitle(c.getString(R.string.friends_title))
                .setContentText(c.getString(R.string.friends_request_received, name.ifBlank { "MusicFlame" }))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        )
    }

    private companion object {
        const val REQUEST_CHANNEL = "friend_requests"
        const val REQUEST_NOTIFICATION_ID = 7302
    }

    override fun onNewToken(token: String) = FriendsRepository.syncInBackground(this)
}
