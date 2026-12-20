package com.music.musicflame.data

import android.content.Context
import com.music.musicflame.data.db.AppDatabase
import com.music.musicflame.data.db.PlayEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Registra cada reproducción con su fecha (alimenta el Wrapped). Nunca bloquea ni lanza. */
object PlayEventLogger {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun log(context: Context, songId: Long) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        scope.launch {
            com.music.musicflame.data.runLogged {
                AppDatabase.getInstance(app).playEventDao().insert(PlayEventEntity(songId = songId, playedAt = now))
            }
        }
    }
}
