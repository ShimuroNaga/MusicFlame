package com.music.musicflame.friends

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.format.DateUtils
import android.widget.RemoteViews
import com.music.musicflame.R
import com.music.musicflame.data.LanguageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Widget "Amigo": qué escucha, su frase y los días de amistad. Solo lectura: no reproduce nada. */
class FriendWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
        syncAsync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refresh(context)
            syncAsync(context)
        }
    }

    /**
     * goAsync() mantiene vivo el proceso mientras baja la lista. Antes se lanzaba en un scope suelto
     * y MagicOS/Android congelaban el proceso al terminar el receiver: el widget se quedaba viejo.
     */
    private fun syncAsync(context: Context) {
        val app = context.applicationContext
        if (!FriendsRepository.isEnrolled(app)) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(9_000) { runCatching { FriendsRepository.sync(app) } }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.music.musicflame.friends.REFRESH"
        private const val CHANNEL = "friend_now"
        private const val NOTIFICATION_ID = 7301
        private const val STALE_MS = 15 * 60_000L

        fun friendsSince(context: Context, since: String): String {
            val days = runCatching { ChronoUnit.DAYS.between(LocalDate.parse(since), LocalDate.now()) }
                .getOrNull()?.coerceAtLeast(0)?.toInt() ?: return ""
            return context.resources.getQuantityString(R.plurals.friends_days, days, days)
        }

        fun refresh(context: Context) {
            val c = LanguageManager.wrap(context.applicationContext)
            val friend = FriendsRepository.shownFriend(c)

            val header: String
            val song: String
            if (friend == null) {
                header = c.getString(R.string.friends_title)
                song = c.getString(R.string.friends_widget_empty)
            } else {
                val live = friend.playing && System.currentTimeMillis() - friend.ts < STALE_MS
                header = c.getString(
                    if (live) R.string.friends_listening else R.string.friends_last_heard,
                    friend.name,
                    DateUtils.formatDateTime(c, friend.ts, DateUtils.FORMAT_SHOW_TIME)
                )
                song = if (friend.title.isBlank()) c.getString(R.string.friends_nothing)
                else listOf(friend.title, friend.artist).filter { it.isNotBlank() }.joinToString(" – ")
            }
            val phrase = friend?.phrase.orEmpty().let { if (it.isBlank()) "" else "“$it”" }
            val days = friend?.let { friendsSince(c, it.since) }.orEmpty()

            val open = PendingIntent.getActivity(
                c, 0, Intent(c, FriendsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            val manager = AppWidgetManager.getInstance(c)
            val ids = manager.getAppWidgetIds(ComponentName(c, FriendWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val views = RemoteViews(c.packageName, R.layout.widget_friend).apply {
                    setTextViewText(R.id.friend_header, header)
                    setTextViewText(R.id.friend_song, song)
                    setTextViewText(R.id.friend_phrase, phrase)
                    setTextViewText(R.id.friend_days, days)
                    setOnClickPendingIntent(R.id.friend_root, open)
                    setOnClickPendingIntent(
                        R.id.friend_refresh,
                        PendingIntent.getBroadcast(
                            c, 1,
                            Intent(c, FriendWidgetProvider::class.java).setAction(ACTION_REFRESH),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                    )
                }
                manager.updateAppWidget(ids, views)
            }
            notify(c, friend != null && FriendsRepository.lockNotification(c), header, song, phrase, days, open)
        }

        private fun notify(
            c: Context, show: Boolean, header: String, song: String, phrase: String, days: String, open: PendingIntent
        ) {
            val manager = c.getSystemService(NotificationManager::class.java)
            val allowed = android.os.Build.VERSION.SDK_INT < 33 ||
                c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!show || !allowed) {
                manager.cancel(NOTIFICATION_ID)
                return
            }
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, c.getString(R.string.friends_title), NotificationManager.IMPORTANCE_LOW)
            )
            val extra = listOf(phrase, days).filter { it.isNotBlank() }.joinToString(" · ")
            manager.notify(
                NOTIFICATION_ID,
                Notification.Builder(c, CHANNEL)
                    .setSmallIcon(R.drawable.ic_tile_play_pause)
                    .setContentTitle(header)
                    .setContentText(song)
                    .setStyle(Notification.BigTextStyle().bigText(if (extra.isBlank()) song else "$song\n$extra"))
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(open)
                    .build()
            )
        }
    }
}
