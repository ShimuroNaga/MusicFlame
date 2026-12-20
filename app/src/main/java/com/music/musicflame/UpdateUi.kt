package com.music.musicflame

import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.launch
import com.music.musicflame.R

internal fun MainState.checkForUpdates(isManualCheck: Boolean) {
    coroutineScope.launch {
        // UpdateChecker: timeouts, If-None-Match (304 no gasta rate limit), máx. 1 consulta automática cada 12 h
        val latest = UpdateChecker.fetch(context, isManualCheck)
        if (latest == null) {
            if (isManualCheck) {
                Toast.makeText(context, context.getString(R.string.main_update_network_error), Toast.LENGTH_SHORT).show()
            }
            return@launch
        }
        val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        if (UpdateChecker.isNewer(latest.tag, "v$versionName")) {
            if (isManualCheck || ignoredVersion != latest.tag) {
                latestVersionTag = latest.tag
                latestReleaseUrl = latest.downloadUrl
                showUpdateDialog = true
            }
        } else if (isManualCheck) {
            Toast.makeText(context, context.getString(R.string.main_up_to_date), Toast.LENGTH_SHORT).show()
        }
    }
}
@Composable
fun UpdateDialog(
    newVersion: String,
    hasBackgroundImage: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val dialogColor = if (hasBackgroundImage) Color.White else Color.Gray

    AlertDialog(
        onDismissRequest = { onDismiss() },
        containerColor = dialogColor,
        title = { Text(text = stringResource(R.string.main_update_available)) },
        text = {
            Text(text = stringResource(R.string.main_update_message, newVersion))
        },
        confirmButton = {
            Button(onClick = { onConfirm() }) {
                Text(stringResource(R.string.main_update))
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss() }) {
                Text(stringResource(R.string.main_later))
            }
        }
    )
}

fun downloadApk(context: android.content.Context, url: String, fileName: String) {
    try {
        val request = android.app.DownloadManager.Request(android.net.Uri.parse(url))
            .setTitle(context.getString(R.string.main_downloading_update))
            .setDescription(context.getString(R.string.main_downloading_new))
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val downloadManager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
        downloadManager.enqueue(request)
        android.widget.Toast.makeText(context, context.getString(R.string.main_download_started), android.widget.Toast.LENGTH_SHORT).show()
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        android.widget.Toast.makeText(context, context.getString(R.string.main_download_error), android.widget.Toast.LENGTH_SHORT).show()
    }
}
