package com.music.musicflame.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.JarvisTool
import com.music.musicflame.voice.FieldKind
import com.music.musicflame.voice.JarvisAccessibilityService
import com.music.musicflame.voice.PhraseCatalog
import com.music.musicflame.voice.PhraseEntry
import com.music.musicflame.voice.PhraseMatcher
import com.music.musicflame.voice.VoiceSettings
import java.util.UUID

/** Ajustes > IA: control de pantalla de Jarvis (Accesibilidad) y panel de frases (lista blanca / negra). */
internal fun LazyListScope.settingsJarvisControlSection(style: SettingsStyle) {
    item {
        val context = LocalContext.current
        val voice = remember { VoiceSettings(context) }
        var on by remember { mutableStateOf(voice.isA11yEnabled()) }
        var connected by remember { mutableStateOf(JarvisAccessibilityService.isConnected()) }
        val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) connected = JarvisAccessibilityService.isConnected()
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_a11y_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = style.highEmphasis)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.settings_a11y_desc), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.settings_a11y_not), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_a11y_switch), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
                            Text(stringResource(R.string.settings_a11y_switch_sub), fontSize = 12.sp, color = style.mediumEmphasis)
                        }
                        Switch(checked = on, onCheckedChange = { v ->
                            on = v; voice.setA11yEnabled(v)
                            if (v && !JarvisAccessibilityService.isConnected()) {
                                try { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
                            }
                            if (!v) { try { JarvisAccessibilityService.instance?.disableSelf() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}; connected = false }
                        })
                    }
                    if (on) {
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(if (connected) R.string.settings_a11y_status_on else R.string.settings_a11y_status_off), fontSize = 12.sp,
                            color = if (connected) style.highEmphasis else MaterialTheme.colorScheme.error)
                        if (!connected) TextButton(onClick = {
                            try { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
                        }) { Text(stringResource(R.string.settings_a11y_open)) }
                    }
                }
            }
        }
    }

    item {
        val composeResources = androidx.compose.ui.platform.LocalResources.current
        val context = LocalContext.current
        val voice = remember { VoiceSettings(context) }
        val white = remember { mutableStateListOf<PhraseEntry>().also { it.addAll(voice.getPhraseRules().whitelist) } }
        val black = remember { mutableStateListOf<String>().also { it.addAll(voice.getPhraseRules().blacklist) } }
        var editWhite by remember { mutableStateOf<PhraseEntry?>(null) }
        var newWhite by remember { mutableStateOf(false) }
        var editBlack by remember { mutableStateOf<Int?>(null) }
        var newBlack by remember { mutableStateOf(false) }
        var deleteWhite by remember { mutableStateOf<PhraseEntry?>(null) }
        var deleteBlack by remember { mutableStateOf<Int?>(null) }

        ExperimentalSectionHeader(stringResource(R.string.settings_phrases_title))
        Column(Modifier.padding(horizontal = 16.dp)) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_phrases_desc), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.settings_phrases_sensitive_note), fontSize = 12.sp, color = style.mediumEmphasis)

                    // ---- Lista blanca
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.settings_phrases_white_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                    if (white.isEmpty()) Text(stringResource(R.string.settings_phrases_white_empty), fontSize = 12.sp, color = style.mediumEmphasis)
                    white.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("«${e.phrase}»", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
                                Text(e.calls.joinToString(" + ") { c -> toolLabel(context, c.tool) }, fontSize = 12.sp, color = style.mediumEmphasis)
                            }
                            TextButton(onClick = { editWhite = e }) { Text(stringResource(R.string.settings_phrases_edit)) }
                            TextButton(onClick = { deleteWhite = e }) { Text(stringResource(R.string.settings_phrases_delete)) }
                        }
                    }
                    val whiteFull = white.size >= PhraseMatcher.MAX_WHITE
                    TextButton(onClick = {
                        if (whiteFull) android.widget.Toast.makeText(context, composeResources.getString(R.string.settings_phrases_limit, PhraseMatcher.MAX_WHITE), android.widget.Toast.LENGTH_SHORT).show()
                        else newWhite = true
                    }) { Text(stringResource(R.string.settings_phrases_add)) }

                    // ---- Lista negra
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.settings_phrases_black_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                    if (black.isEmpty()) Text(stringResource(R.string.settings_phrases_black_empty), fontSize = 12.sp, color = style.mediumEmphasis)
                    black.forEachIndexed { i, p ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("«$p»", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
                            TextButton(onClick = { editBlack = i }) { Text(stringResource(R.string.settings_phrases_edit)) }
                            TextButton(onClick = { deleteBlack = i }) { Text(stringResource(R.string.settings_phrases_delete)) }
                        }
                    }
                    TextButton(onClick = {
                        if (black.size >= PhraseMatcher.MAX_BLACK) android.widget.Toast.makeText(context, composeResources.getString(R.string.settings_phrases_limit, PhraseMatcher.MAX_BLACK), android.widget.Toast.LENGTH_SHORT).show()
                        else newBlack = true
                    }) { Text(stringResource(R.string.settings_phrases_add)) }
                }
            }
        }

        if (newWhite || editWhite != null) {
            val editing = editWhite
            WhitePhraseDialog(
                initial = editing,
                taken = white.filter { it !== editing }.map { PhraseMatcher.fold(it.phrase) }.toSet(),
                onDismiss = { newWhite = false; editWhite = null },
                onSave = { entry ->
                    val i = white.indexOfFirst { it.id == entry.id }
                    if (i >= 0) white[i] = entry else white.add(entry)
                    voice.setWhitelist(white.toList()); newWhite = false; editWhite = null
                }
            )
        }
        if (newBlack || editBlack != null) {
            val idx = editBlack
            BlackPhraseDialog(
                initial = idx?.let { black.getOrNull(it) }.orEmpty(),
                taken = black.filterIndexed { i, _ -> i != idx }.map { PhraseMatcher.fold(it) }.toSet(),
                onDismiss = { newBlack = false; editBlack = null },
                onSave = { p ->
                    if (idx != null && idx in black.indices) black[idx] = p else black.add(p)
                    voice.setBlacklist(black.toList()); newBlack = false; editBlack = null
                }
            )
        }
        deleteWhite?.let { e ->
            AlertDialog(onDismissRequest = { deleteWhite = null },
                title = { Text(stringResource(R.string.settings_phrases_delete_title)) }, text = { Text("«${e.phrase}»") },
                confirmButton = { TextButton(onClick = { white.remove(e); voice.setWhitelist(white.toList()); deleteWhite = null }) { Text(stringResource(R.string.settings_phrases_delete)) } },
                dismissButton = { TextButton(onClick = { deleteWhite = null }) { Text(stringResource(R.string.action_cancel)) } })
        }
        deleteBlack?.let { i ->
            AlertDialog(onDismissRequest = { deleteBlack = null },
                title = { Text(stringResource(R.string.settings_phrases_delete_title)) }, text = { Text("«${black.getOrNull(i).orEmpty()}»") },
                confirmButton = { TextButton(onClick = { if (i in black.indices) black.removeAt(i); voice.setBlacklist(black.toList()); deleteBlack = null }) { Text(stringResource(R.string.settings_phrases_delete)) } },
                dismissButton = { TextButton(onClick = { deleteBlack = null }) { Text(stringResource(R.string.action_cancel)) } })
        }
    }
}

private fun toolRes(key: String): Int? = when (key) {
    "pause" -> R.string.jarvis_tool_pause
    "resume" -> R.string.jarvis_tool_resume
    "next" -> R.string.jarvis_tool_next
    "previous" -> R.string.jarvis_tool_previous
    "volume" -> R.string.jarvis_tool_volume
    "play_playlist" -> R.string.jarvis_tool_play_playlist
    "play_artist" -> R.string.jarvis_tool_play_artist
    "play_song" -> R.string.jarvis_tool_play_song
    "play_any" -> R.string.jarvis_tool_play_any
    "shuffle_mode" -> R.string.jarvis_tool_shuffle_mode
    "repeat" -> R.string.jarvis_tool_repeat
    "sleep_timer" -> R.string.jarvis_tool_sleep_timer
    "eq_preset" -> R.string.jarvis_tool_eq_preset
    "open_app" -> R.string.jarvis_tool_open_app
    "flashlight" -> R.string.jarvis_tool_flashlight
    "set_alarm" -> R.string.jarvis_tool_set_alarm
    "set_timer" -> R.string.jarvis_tool_set_timer
    "call" -> R.string.jarvis_tool_call
    "send_sms" -> R.string.jarvis_tool_send_sms
    "open_settings" -> R.string.jarvis_tool_open_settings
    "brightness" -> R.string.jarvis_tool_brightness
    "screen_timeout" -> R.string.jarvis_tool_screen_timeout
    "dnd" -> R.string.jarvis_tool_dnd
    "back" -> R.string.jarvis_tool_back
    "home" -> R.string.jarvis_tool_home
    "recents" -> R.string.jarvis_tool_recents
    "notifications" -> R.string.jarvis_tool_notifications
    "quick_settings" -> R.string.jarvis_tool_quick_settings
    "scroll" -> R.string.jarvis_tool_scroll
    "screenshot" -> R.string.jarvis_tool_screenshot
    else -> null
}

private fun fieldRes(key: String): Int? = when (key) {
    "name" -> R.string.jarvis_field_name
    "value" -> R.string.jarvis_field_value
    "direction" -> R.string.jarvis_field_direction
    "state" -> R.string.jarvis_field_state
    "hour" -> R.string.jarvis_field_hour
    "minute" -> R.string.jarvis_field_minute
    "seconds" -> R.string.jarvis_field_seconds
    "label" -> R.string.jarvis_field_label
    "contact" -> R.string.jarvis_field_contact
    "number" -> R.string.jarvis_field_number
    "text" -> R.string.jarvis_field_text
    "page" -> R.string.jarvis_field_page
    else -> null
}

private fun choiceRes(key: String): Int? = when (key) {
    "on" -> R.string.jarvis_choice_on
    "off" -> R.string.jarvis_choice_off
    "toggle" -> R.string.jarvis_choice_toggle
    "up" -> R.string.jarvis_choice_up
    "down" -> R.string.jarvis_choice_down
    "all" -> R.string.jarvis_choice_all
    "one" -> R.string.jarvis_choice_one
    "wifi" -> R.string.jarvis_choice_wifi
    "bluetooth" -> R.string.jarvis_choice_bluetooth
    "display" -> R.string.jarvis_choice_display
    "sound" -> R.string.jarvis_choice_sound
    "battery" -> R.string.jarvis_choice_battery
    "apps" -> R.string.jarvis_choice_apps
    "accessibility" -> R.string.jarvis_choice_accessibility
    "notifications" -> R.string.jarvis_choice_notifications
    else -> null
}

private fun toolLabel(context: android.content.Context, tool: JarvisTool): String =
    toolRes(tool.id)?.let { context.getString(it) } ?: tool.id

private fun fieldLabel(context: android.content.Context, key: String): String =
    fieldRes(key)?.let { context.getString(it) } ?: key

private fun choiceLabel(context: android.content.Context, key: String): String =
    choiceRes(key)?.let { context.getString(it) } ?: key

@Composable
private fun BlackPhraseDialog(initial: String, taken: Set<String>, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.isEmpty()) R.string.settings_phrases_black_dialog_new else R.string.settings_phrases_black_dialog_edit)) },
        text = {
            Column {
                OutlinedTextField(value = text, onValueChange = { text = it.take(PhraseMatcher.MAX_PHRASE); error = null }, singleLine = true,
                    label = { Text(stringResource(R.string.settings_phrases_phrase_label)) }, isError = error != null)
                error?.let { Text(stringResource(it, PhraseMatcher.MAX_PHRASE), color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = text.trim()
                when {
                    !PhraseMatcher.isValidPhrase(t) -> error = R.string.settings_phrases_invalid
                    PhraseMatcher.fold(t) in taken -> error = R.string.settings_phrases_duplicate
                    else -> onSave(t)
                }
            }) { Text(stringResource(R.string.settings_phrases_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

private class ActionDraft(val id: Int, tool: JarvisTool, initial: Map<String, String> = emptyMap()) {
    var tool by mutableStateOf(tool)
    val values = mutableStateMapOf<String, String>().also { it.putAll(initial) }
}

@Composable
private fun WhitePhraseDialog(initial: PhraseEntry?, taken: Set<String>, onDismiss: () -> Unit, onSave: (PhraseEntry) -> Unit) {
    val context = LocalContext.current
    var phrase by remember { mutableStateOf(initial?.phrase.orEmpty()) }
    var error by remember { mutableStateOf<Int?>(null) }
    var nextId by remember { mutableStateOf(100) }
    val drafts = remember {
        mutableStateListOf<ActionDraft>().also { l ->
            initial?.calls?.forEachIndexed { i, c -> l += ActionDraft(i, c.tool, PhraseCatalog.valuesOf(c)) }
            if (l.isEmpty()) l += ActionDraft(0, PhraseCatalog.tools.first().tool)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.settings_phrases_white_dialog_new else R.string.settings_phrases_white_dialog_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = phrase, onValueChange = { phrase = it.take(PhraseMatcher.MAX_PHRASE); error = null }, singleLine = true,
                    label = { Text(stringResource(R.string.settings_phrases_phrase_label)) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.settings_phrases_actions), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                drafts.forEach { d ->
                    key(d.id) {
                        Card(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)) {
                            Column(Modifier.padding(12.dp)) {
                                var menu by remember { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(onClick = { menu = true }) { Text(toolLabel(context, d.tool)) }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        PhraseCatalog.tools.forEach { pt ->
                                            DropdownMenuItem(text = { Text(toolLabel(context, pt.tool)) }, onClick = {
                                                if (pt.tool != d.tool) { d.tool = pt.tool; d.values.clear() }
                                                menu = false; error = null
                                            })
                                        }
                                    }
                                }
                                PhraseCatalog.find(d.tool)?.fields?.forEach { f ->
                                    Spacer(Modifier.height(6.dp))
                                    // Ecualizador: Jarvis ofrece los presets que existen; no se escribe el nombre a mano.
                                    val eqPick = d.tool == JarvisTool.EQ_PRESET && f.key == "name"
                                    when (if (eqPick) FieldKind.CHOICE else f.kind) {
                                        FieldKind.CHOICE -> {
                                            Text(fieldLabel(context, f.key), fontSize = 12.sp)
                                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                (if (eqPick) com.music.musicflame.audio.EqVoice.presetNames(context) else f.choices).forEach { ch ->
                                                    val sel = d.values[f.key] == ch
                                                    FilterChip(selected = sel, onClick = { if (sel) d.values.remove(f.key) else d.values[f.key] = ch; error = null },
                                                        label = { Text(if (eqPick) eqPresetLabel(ch) else choiceLabel(context, ch)) })
                                                }
                                            }
                                        }
                                        FieldKind.NUMBER -> OutlinedTextField(
                                            value = d.values[f.key].orEmpty(), singleLine = true, modifier = Modifier.fillMaxWidth(),
                                            onValueChange = { v -> d.values[f.key] = v.filter { it.isDigit() }.take(5); error = null },
                                            label = { Text("${fieldLabel(context, f.key)} (${f.min}-${f.max})") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                        FieldKind.TEXT -> OutlinedTextField(
                                            value = d.values[f.key].orEmpty(), singleLine = true, modifier = Modifier.fillMaxWidth(),
                                            onValueChange = { v -> d.values[f.key] = v.take(if (f.key == "text") 320 else 60); error = null },
                                            label = { Text(fieldLabel(context, f.key)) })
                                    }
                                }
                                if (drafts.size > 1) TextButton(onClick = { drafts.remove(d) }) { Text(stringResource(R.string.settings_phrases_remove_action)) }
                            }
                        }
                    }
                }
                if (drafts.size < PhraseMatcher.MAX_ACTIONS)
                    TextButton(onClick = { drafts += ActionDraft(nextId++, PhraseCatalog.tools.first().tool) }) { Text(stringResource(R.string.settings_phrases_add_action)) }
                error?.let { Text(stringResource(it, PhraseMatcher.MAX_PHRASE), color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = phrase.trim()
                if (!PhraseMatcher.isValidPhrase(t)) { error = R.string.settings_phrases_invalid; return@TextButton }
                if (PhraseMatcher.fold(t) in taken) { error = R.string.settings_phrases_duplicate; return@TextButton }
                val calls = drafts.mapNotNull { d -> PhraseCatalog.buildCall(d.tool, d.values.toMap()) }
                if (calls.size != drafts.size || calls.any { !PhraseCatalog.isComplete(it) }) { error = R.string.settings_phrases_incomplete; return@TextButton }
                onSave(PhraseEntry(initial?.id ?: UUID.randomUUID().toString().take(12), t, calls))
            }) { Text(stringResource(R.string.settings_phrases_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}