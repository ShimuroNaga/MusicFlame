package com.music.musicflame.friends

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.music.musicflame.data.AppLog
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Manda a los amigos lo que quedó esperando internet: el cambio En línea / Desactivado y lo que sonaba.
 * WorkManager solo lo ejecuta cuando hay conexión, así que esperar no gasta batería.
 */
class FriendsFlushWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            FriendsRepository.flush(applicationContext)
            Result.success()
        } catch (e: IOException) {
            AppLog.caught(e)
            val retry = PresenceLogic.isRetryable((e as? FriendsException)?.code) && runAttemptCount < MAX_ATTEMPTS
            if (retry) {
                Result.retry()
            } else {
                AppLog.error(com.music.musicflame.data.LogText.of("tag_friends"), com.music.musicflame.data.LogText.of("e_presence_quit", runAttemptCount + 1), e)
                Result.failure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.caught(e)
            if (runAttemptCount < MAX_ATTEMPTS) {
                Result.retry()
            } else {
                AppLog.error(com.music.musicflame.data.LogText.of("tag_friends"), com.music.musicflame.data.LogText.of("e_presence_quit", runAttemptCount + 1), e)
                Result.failure()
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
