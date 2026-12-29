package com.music.musicflame.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.music.musicflame.R
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.overlay.FloatingPlayerService

/**
 * Ajustes > Apariencia > "Cuadro flotante": interruptor (apagado por defecto) del cuadro de música
 * que se dibuja sobre otras apps. Pide el permiso "Mostrar sobre otras apps" si falta.
 */
internal fun LazyListScope.settingsFloatingPlayerSection(style: SettingsStyle, settingsRepo: SettingsRepository) {
    item {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        var enabled by remember { mutableStateOf(settingsRepo.isFloatingPlayerEnabled() && Settings.canDrawOverlays(context)) }
        var showPermDialog by remember { mutableStateOf(false) }
        val composeResources = androidx.compose.ui.platform.LocalResources.current
        var waitingPermission by remember { mutableStateOf(false) }
        var micOk by remember {
            mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        }
        val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micOk = it }

        fun turnOn() {
            if (FloatingPlayerService.start(context)) {
                settingsRepo.setFloatingPlayerEnabled(true)
                enabled = true
                if (!micOk) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                settingsRepo.setFloatingPlayerEnabled(false)
                enabled = false
                Toast.makeText(context, composeResources.getString(R.string.floating_start_failed), Toast.LENGTH_LONG).show()
            }
        }

        // Al volver de los ajustes del sistema, si ya se concedió el permiso se enciende solo.
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    micOk = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (waitingPermission) {
                        waitingPermission = false
                        if (Settings.canDrawOverlays(context)) turnOn()
                    }
                    // El botón "Apagar" de la notificación también apaga el interruptor.
                    enabled = settingsRepo.isFloatingPlayerEnabled() && Settings.canDrawOverlays(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        if (showPermDialog) AlertDialog(
            onDismissRequest = { showPermDialog = false },
            title = { Text(stringResource(R.string.floating_perm_title)) },
            text = { Text(stringResource(R.string.floating_perm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showPermDialog = false
                    waitingPermission = true
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); waitingPermission = false }
                }) { Text(stringResource(R.string.floating_perm_open)) }
            },
            dismissButton = {
                TextButton(onClick = { showPermDialog = false }) { Text(stringResource(R.string.floating_perm_cancel)) }
            }
        )

        Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.floating_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = style.highEmphasis)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.floating_desc), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.floating_enable), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
                            Text(stringResource(R.string.floating_enable_sub), fontSize = 12.sp, color = style.mediumEmphasis)
                        }
                        Switch(checked = enabled, onCheckedChange = { on ->
                            if (on) {
                                if (Settings.canDrawOverlays(context)) turnOn() else showPermDialog = true
                            } else {
                                settingsRepo.setFloatingPlayerEnabled(false)
                                FloatingPlayerService.stop(context)
                                enabled = false
                            }
                        })
                    }
                    if (enabled && !micOk) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.floating_mic_hint), fontSize = 12.sp, color = style.mediumEmphasis)
                    }
                }
            }
        }
    }
}
