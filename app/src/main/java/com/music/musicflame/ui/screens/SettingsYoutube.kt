package com.music.musicflame.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.music.musicflame.R
import com.music.musicflame.data.YoutubeSettings

/** Ajustes > YouTube: una sola tarjeta con todo lo de las descargas MP3 de la pestaña YouTube. */
internal fun LazyListScope.settingsYoutubeSection(style: SettingsStyle) {
    item {
        val context = LocalContext.current
        val cfg = remember { YoutubeSettings.get(context) }

        val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); }
                cfg.updateTreeUri(uri.toString())
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = style.groupColor)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {

                // ---- Destino ----
                Text(stringResource(R.string.set_yt_destination), fontWeight = FontWeight.SemiBold, color = style.highEmphasis)
                OutlinedTextField(
                    value = cfg.folderName,
                    onValueChange = { cfg.updateFolderName(it) },
                    label = { Text(stringResource(R.string.set_yt_folder_name)) },
                    prefix = { Text("Music/") },
                    singleLine = true,
                    enabled = cfg.treeUri == null,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickFolder.launch(null) }) { Text(stringResource(R.string.set_yt_folder_pick)) }
                    if (cfg.treeUri != null) {
                        TextButton(onClick = { cfg.updateTreeUri(null) }) { Text(stringResource(R.string.set_yt_folder_clear)) }
                    }
                }
                if (cfg.treeUri != null) {
                    Text(stringResource(R.string.set_yt_folder_custom_hint), fontSize = 12.sp, color = style.mediumEmphasis)
                }

                HorizontalDivider(color = style.dividerColor)

                // ---- Filtros (qué excluir) ----
                Text(stringResource(R.string.set_yt_filters), fontWeight = FontWeight.SemiBold, color = style.highEmphasis)
                OutlinedTextField(
                    value = cfg.excludeWords,
                    onValueChange = { cfg.updateExcludeWords(it) },
                    label = { Text(stringResource(R.string.set_yt_exclude)) },
                    placeholder = { Text("live, karaoke, reaction") },
                    modifier = Modifier.fillMaxWidth()
                )
                var maxText by remember { mutableStateOf(cfg.maxMinutes.toString()) }
                OutlinedTextField(
                    value = maxText,
                    onValueChange = { v ->
                        val digits = v.filter { it.isDigit() }.take(3)
                        maxText = digits
                        cfg.updateMaxMinutes(digits.toIntOrNull() ?: 0)
                    },
                    label = { Text(stringResource(R.string.set_yt_max_minutes)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = style.dividerColor)

                Text(stringResource(R.string.set_yt_format), fontWeight = FontWeight.SemiBold, color = style.highEmphasis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "MP3", true to "M4A").forEach { (m4a, label) ->
                        FilterChip(selected = cfg.saveM4a == m4a, onClick = { cfg.updateSaveM4a(m4a) },
                            label = { Text(label, color = if (cfg.saveM4a == m4a) Color.Unspecified else style.highEmphasis) })
                    }
                }
                Text(stringResource(R.string.set_yt_format_note), fontSize = 12.sp, color = style.mediumEmphasis)

                // ---- Qué incluir en el archivo ----
                Text(stringResource(R.string.set_yt_include), fontWeight = FontWeight.SemiBold, color = style.highEmphasis)
                YtSwitchRow(stringResource(R.string.set_yt_cover_hd), cfg.coverHd, style) { cfg.updateCoverHd(it) }
                YtSwitchRow(stringResource(R.string.set_yt_cover_square), cfg.coverSquare, style, enabled = cfg.coverHd) { cfg.updateCoverSquare(it) }
                YtSwitchRow(stringResource(R.string.set_yt_tag_title), cfg.tagTitle, style) { cfg.updateTagTitle(it) }
                YtSwitchRow(stringResource(R.string.set_yt_tag_artist), cfg.tagArtist, style) { cfg.updateTagArtist(it) }
                YtSwitchRow(stringResource(R.string.set_yt_tag_album), cfg.tagAlbum, style) { cfg.updateTagAlbum(it) }
                OutlinedTextField(
                    value = cfg.defaultAlbum,
                    onValueChange = { cfg.updateDefaultAlbum(it) },
                    label = { Text(stringResource(R.string.set_yt_default_album)) },
                    placeholder = { Text("YouTube") },
                    singleLine = true,
                    enabled = cfg.tagAlbum,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(stringResource(R.string.set_yt_note), fontSize = 12.sp, color = style.mediumEmphasis)
            }
        }
    }
}

@Composable
private fun YtSwitchRow(label: String, checked: Boolean, style: SettingsStyle, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = if (enabled) style.highEmphasis else style.mediumEmphasis)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
