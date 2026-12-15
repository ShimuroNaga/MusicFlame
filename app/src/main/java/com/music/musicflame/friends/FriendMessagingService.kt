package com.music.musicflame.friends

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class FriendMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (!FriendsRepository.isEnrolled(this)) return
        when (message.data["type"]) {
            "now" -> FriendsRepository.applyPush(this, message.data)
            "refresh" -> FriendsRepository.syncInBackground(this)
        }
    }

    override fun onNewToken(token: String) = FriendsRepository.syncInBackground(this)
}
