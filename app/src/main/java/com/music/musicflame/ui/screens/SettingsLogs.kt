package com.music.musicflame.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.AppLog
import com.music.musicflame.data.LogEntry
import com.music.musicflame.data.LogKind
import com.music.musicflame.data.LogTextRes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Correo del desarrollador (el mismo de la sección de contacto del README). */
private const val LOGS_SUPPORT_EMAIL = "oomo87284@gmail.com"
private const val LOGS_EMAIL_SUBJECT = "error musicflame"

/** Tope del texto que viaja en el correo (los intents grandes fallan en Android). */
private const val LOGS_EMAIL_MAX_CHARS = 40_000
private const val LOGS_COPY_MAX_CHARS = 200_000

/**
 * Sección "Logs" de Ajustes: muestra en vivo cada error que registra AppLog (incluso los ocultos),
 * con los repetidos en la misma línea (contador ×N). Se puede enviar por correo, copiar o borrar.
 */
internal fun LazyListScope.settingsLogsSection(style: SettingsStyle) {
    item { SettingsSectionHeader(style, stringResource(R.string.section_logs)) }
    item { LogsActionsCard(style) }
    item { LogsListCard(style) }
}

@Composable
private fun LogsActionsCard(style: SettingsStyle) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val entries by AppLog.entries.collectAsState()
    val hasEntries = entries.isNotEmpty()
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = style.groupColor
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (hasEntries) {
                    stringResource(R.string.logs_summary, entries.size, entries.sumOf { it.count })
                } else {
                    stringResource(R.string.logs_empty)
                },
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = style.highEmphasis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.logs_hint),
                fontSize = 12.sp,
                color = style.mediumEmphasis
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { sendLogsByEmail(context) },
                enabled = hasEntries,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.logs_send)) }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { copyLogs(context) },
                    enabled = hasEntries,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.logs_copy)) }
                OutlinedButton(
                    onClick = {
                        AppLog.clear()
                        Toast.makeText(context, composeResources.getString(R.string.logs_cleared), Toast.LENGTH_SHORT).show()
                    },
                    enabled = hasEntries,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.logs_clear)) }
            }
        }
    }
}

@Composable
private fun LogsListCard(style: SettingsStyle) {
    val entries by AppLog.entries.collectAsState()
    var expandedKey by remember { mutableStateOf<String?>(null) }
    if (entries.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = style.groupColor
    ) {
        Column {
            entries.forEachIndexed { index, entry ->
                if (index > 0) SettingsDivider(style)
                LogRow(
                    entry = entry,
                    expanded = expandedKey == entry.key,
                    style = style,
                    onClick = { expandedKey = if (expandedKey == entry.key) null else entry.key }
                )
            }
        }
    }
}

@Composable
private fun LogRow(entry: LogEntry, expanded: Boolean, style: SettingsStyle, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val accent = when (entry.kind) {
        LogKind.CRASH, LogKind.ERROR -> scheme.error
        LogKind.CAUGHT -> style.mediumEmphasis
        LogKind.FREEZE, LogKind.BATTERY -> scheme.tertiary
        LogKind.SYSTEM -> scheme.secondary
    }
    val time = remember(entry.lastTs) {
        SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(entry.lastTs))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(kindLabelRes(entry.kind)),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = accent
            )
            Spacer(Modifier.width(8.dp))
            Text(text = time, fontSize = 12.sp, color = style.mediumEmphasis)
            if (entry.count > 1) {
                Spacer(Modifier.width(8.dp))
                Text(text = "×${entry.count}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent)
            }
        }
        Text(
            text = LogTextRes.render(context, entry.message),
            fontSize = 13.sp,
            color = style.highEmphasis,
            // 2 líneas contraído: la 1.ª dice qué pasó y la 2.ª (CPU, bloqueos) en qué pantalla / hilos.
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = LogTextRes.render(context, entry.tag),
            fontSize = 11.sp,
            color = style.mediumEmphasis,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (expanded && entry.stack.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = entry.stack,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontFamily = FontFamily.Monospace,
                color = style.mediumEmphasis
            )
        }
    }
}

private fun kindLabelRes(kind: LogKind): Int = when (kind) {
    LogKind.CRASH -> R.string.logs_kind_crash
    LogKind.ERROR -> R.string.logs_kind_error
    LogKind.CAUGHT -> R.string.logs_kind_caught
    LogKind.FREEZE -> R.string.logs_kind_freeze
    LogKind.BATTERY -> R.string.logs_kind_battery
    LogKind.SYSTEM -> R.string.logs_kind_system
}

/** Abre la app de correo con asunto "error musicflame" y el reporte completo. Solo sale si el usuario confirma allí. */
private fun sendLogsByEmail(context: Context) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:")
        putExtra(Intent.EXTRA_EMAIL, arrayOf(LOGS_SUPPORT_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, LOGS_EMAIL_SUBJECT)
        putExtra(Intent.EXTRA_TEXT, AppLog.buildReport(context, LOGS_EMAIL_MAX_CHARS, Locale("es")))
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.logs_no_mail_app), Toast.LENGTH_LONG).show()
    }
}

private fun copyLogs(context: Context) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("MusicFlame logs", AppLog.buildReport(context, LOGS_COPY_MAX_CHARS)))
    Toast.makeText(context, context.getString(R.string.logs_copied), Toast.LENGTH_SHORT).show()
}
