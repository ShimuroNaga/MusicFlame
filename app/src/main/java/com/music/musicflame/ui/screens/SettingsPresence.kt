package com.music.musicflame.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.musicflame.R
import com.music.musicflame.friends.FriendsRepository

/**
 * Ajustes > Cuenta: estado En línea / Desactivado para Amigos.
 *
 * El cambio es local e instantáneo (no necesita internet): FriendsRepository.setOnline lo guarda, lo manda si hay red
 * y, si no, WorkManager lo manda al volver la conexión. Solo se muestra si ya usas Amigos (cuenta registrada).
 */
@Composable
internal fun PresenceRow(style: SettingsStyle) {
    val context = LocalContext.current
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val stop = FriendsRepository.observe(context) { changes++ }
        onDispose { stop() }
    }
    // Leerlo hace que la fila se repinte cuando cambia el estado o llega la confirmación del servidor.
    @Suppress("UNUSED_VARIABLE") val observed = changes
    if (!FriendsRepository.isEnrolled(context)) return

    val online = FriendsRepository.online(context)
    val pending = FriendsRepository.presencePending(context)
    val summary = stringResource(if (online) R.string.presence_on else R.string.presence_off) +
        if (pending) "\n" + stringResource(R.string.presence_pending) else ""

    Spacer(Modifier.height(4.dp))
    SettingsRow(style, SettingsRowPos.Only) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.presence_title)) },
            supportingContent = { Text(summary) },
            leadingContent = {
                Icon(
                    imageVector = if (online) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    contentDescription = null,
                    tint = if (online) style.trailingColor else style.mediumEmphasis
                )
            },
            trailingContent = {
                Switch(checked = online, onCheckedChange = { FriendsRepository.setOnline(context, it) })
            },
            colors = style.listItemColors,
            modifier = Modifier.clickable { FriendsRepository.setOnline(context, !online) }
        )
    }
}
