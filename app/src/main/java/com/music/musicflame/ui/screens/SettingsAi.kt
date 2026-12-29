package com.music.musicflame.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.music.musicflame.R
import com.music.musicflame.data.AiChatSettings
import com.music.musicflame.data.AiModel
import com.music.musicflame.data.LocalLlm
import com.music.musicflame.data.OnlineAiStore
import com.music.musicflame.data.OnlineErrorKind
import com.music.musicflame.data.OnlineLlm
import com.music.musicflame.data.OnlineModel
import com.music.musicflame.voice.VoiceAssistantActivity
import com.music.musicflame.voice.VoiceMemory
import com.music.musicflame.voice.VoiceMode
import com.music.musicflame.voice.VoiceSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.music.musicflame.ui.theme.parseCustomTextColor
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.music.musicflame.voice.VoiceTts

/**
 * Sección "IA" de Ajustes: API key, nombre de la IA, color de las burbujas del chat
 * (Adaptativo / Personalizado / Arcoíris lento) del chat. El chat se entera solo (ver AiChatScreen).
 */
internal fun LazyListScope.settingsAiSection(style: SettingsStyle) {
    settingsAiSectionParte1(style)
    settingsAiSectionParte2(style)
    settingsAiSectionParte3(style)
    settingsAiSectionParte4(style)
}

private fun LazyListScope.settingsAiSectionParte1(style: SettingsStyle) {

    // ---------- ¿Qué IA usar? Offline (modelo descargado) u Online (Groq con la key del usuario) ----------
    item {
        val composeResources = androidx.compose.ui.platform.LocalResources.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val ai = remember { AiChatSettings(context) }
        val store = remember { OnlineAiStore(context) }
        var online by remember { mutableStateOf(ai.isOnlineMode()) }
        var model by remember { mutableStateOf(ai.getOnlineModel()) }
        var hasKey by remember { mutableStateOf(false) }
        var keyInput by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var showConsent by remember { mutableStateOf(false) }
        var showOnlineTerms by remember { mutableStateOf(false) }
        var showKeyHelp by remember { mutableStateOf(false) }

        // La key vive cifrada: consultarla abre el Keystore, así que se hace en IO y no al componer.
        LaunchedEffect(Unit) { hasKey = withContext(Dispatchers.IO) { store.hasApiKey() } }

        if (showConsent) AiOnlineTermsDialog(
            onAccept = { ai.saveOnlineTermsAccepted(true); ai.saveOnlineMode(true); online = true; showConsent = false },
            onDismiss = { showConsent = false }
        )
        if (showOnlineTerms) AiOnlineTermsDialog(onAccept = null, onDismiss = { showOnlineTerms = false })
        if (showKeyHelp) AiOnlineKeyHelpDialog(onDismiss = { showKeyHelp = false })

        SettingsSectionHeader(style, stringResource(R.string.settings_ai_mode_title))
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.settings_ai_mode_hint), fontSize = 12.sp, color = style.mediumEmphasis)
            Spacer(Modifier.height(6.dp))
            AiModeRow(
                selected = !online, style = style,
                title = stringResource(R.string.settings_ai_mode_offline),
                subtitle = stringResource(R.string.settings_ai_mode_offline_sub)
            ) { online = false; ai.saveOnlineMode(false) }
            AiModeRow(
                selected = online, style = style,
                title = stringResource(R.string.settings_ai_mode_online),
                subtitle = stringResource(R.string.settings_ai_mode_online_sub)
            ) {
                // Antes de mandar nada a internet, el usuario acepta el aviso de privacidad (una sola vez).
                if (ai.isOnlineTermsAccepted()) { online = true; ai.saveOnlineMode(true) } else showConsent = true
            }

            if (online) {
                Spacer(Modifier.height(12.dp))
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.settings_ai_online_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = style.highEmphasis)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(if (hasKey) R.string.settings_ai_key_saved else R.string.settings_ai_key_missing),
                            fontSize = 13.sp,
                            color = if (hasKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it.filter { c -> !c.isWhitespace() } },   // pegar con salto de línea/espacios no la rompe
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(),
                            label = { Text(stringResource(R.string.settings_ai_key_label)) },
                            supportingText = { Text(stringResource(R.string.settings_ai_key_hint)) }
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = keyInput.isNotBlank() && !busy,
                                onClick = {
                                    val k = keyInput
                                    busy = true
                                    scope.launch {
                                        val saved = withContext(Dispatchers.IO) { store.saveApiKey(k) }
                                        if (!saved) {
                                            Toast.makeText(context, composeResources.getString(R.string.settings_ai_key_save_fail), Toast.LENGTH_LONG).show()
                                            busy = false
                                            return@launch
                                        }
                                        hasKey = true; keyInput = ""
                                        // Comprueba la key al instante (no gasta tokens). Si Groq dice que no sirve, no se queda guardada.
                                        val problem = OnlineLlm.verifyKey(k)
                                        if (problem == OnlineErrorKind.INVALID_KEY) {
                                            withContext(Dispatchers.IO) { store.clearApiKey() }
                                            hasKey = false
                                        }
                                        Toast.makeText(
                                            context,
                                            composeResources.getString(when (problem) {
                                                null -> R.string.settings_ai_key_ok
                                                OnlineErrorKind.INVALID_KEY -> R.string.settings_ai_key_invalid
                                                else -> R.string.settings_ai_key_saved_no_check
                                            }),
                                            Toast.LENGTH_LONG
                                        ).show()
                                        busy = false
                                    }
                                }
                            ) { Text(stringResource(R.string.settings_ai_key_save), fontWeight = FontWeight.Bold) }
                            if (hasKey) OutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { store.clearApiKey() }
                                        hasKey = false
                                    }
                                }
                            ) { Text(stringResource(R.string.settings_ai_key_remove)) }
                        }
                        TextButton(onClick = { showKeyHelp = true }) { Text(stringResource(R.string.settings_ai_key_howto)) }

                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.settings_ai_online_model_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                        OnlineModel.values().forEach { m ->
                            AiModeRow(
                                selected = model == m, style = style, title = m.displayName,
                                subtitle = stringResource(
                                    if (m == OnlineModel.GPT_OSS_120B) R.string.settings_ai_online_model_120b else R.string.settings_ai_online_model_20b
                                )
                            ) { model = m; ai.saveOnlineModel(m) }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.settings_ai_online_usage_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                        Spacer(Modifier.height(6.dp))
                        AiUsageBar(model = model)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.settings_ai_online_fallback), fontSize = 12.sp, color = style.mediumEmphasis)
                        TextButton(onClick = { showOnlineTerms = true }) { Text(stringResource(R.string.settings_ai_online_terms_button)) }
                    }
                }
            }
        }
    }

}

private fun LazyListScope.settingsAiSectionParte2(style: SettingsStyle) {

    // ---------- ¿Qué IA usar? Offline (modelo descargado) u Online (Groq con la key del usuario) ----------
    // ---------- Asistente de voz (Whisper + voz del sistema; se abre con botón power, tile o "Probar") ----------
    item {
        val composeResources = androidx.compose.ui.platform.LocalResources.current
        val context = LocalContext.current
        val voice = remember { VoiceSettings(context) }
        var enabled by remember { mutableStateOf(voice.isEnabled()) }
        var speak by remember { mutableStateOf(voice.speaksReplies()) }
        var hasKey by remember { mutableStateOf(false) }
        var isAssistant by remember { mutableStateOf(false) }
        var voiceName by remember { mutableStateOf(voice.getCustomName().ifBlank { voice.defaultName() }) }
        var voiceMode by remember { mutableStateOf(voice.getMode()) }
        val voicePromptState = remember { mutableStateOf<String>(voice.getCustomPrompt()) }
        var voicePrompt by voicePromptState
        var ttsVoice by remember { mutableStateOf(voice.getTtsVoice()) }
        var ttsRate by remember { mutableStateOf(voice.getTtsRate()) }
        var ttsPitch by remember { mutableStateOf(voice.getTtsPitch()) }
        var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
        var ttsVoices by remember { mutableStateOf<List<Voice>>(emptyList()) }
        var ttsReady by remember { mutableStateOf(false) }
        var ttsMenu by remember { mutableStateOf(false) }
        val ttsLang = remember { com.music.musicflame.data.JarvisLang.fromContext(context) }
        val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current

        // Se re-consulta al volver de los ajustes del sistema (ON_RESUME).
        DisposableEffect(lifecycleOwner) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    isAssistant = try {
                        android.provider.Settings.Secure.getString(context.contentResolver, "assistant")
                            ?.startsWith(context.packageName + "/") == true
                    } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); false }
                }
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }
        LaunchedEffect(Unit) { hasKey = withContext(Dispatchers.IO) { OnlineAiStore(context).hasApiKey() } }
        // Motor de voz del sistema solo para listar voces y probarlas desde Ajustes.
        DisposableEffect(Unit) {
            var engine: TextToSpeech? = null
            engine = TextToSpeech(context.applicationContext) { st ->
                val e = engine
                if (st == TextToSpeech.SUCCESS && e != null) { ttsEngine = e; ttsVoices = VoiceTts.voicesFor(e, ttsLang) }
                ttsReady = true
            }
            onDispose { try { engine?.stop(); engine?.shutdown() } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}; ttsEngine = null }
        }

        ExperimentalSectionHeader(stringResource(R.string.settings_voice_title))
        Column(Modifier.padding(horizontal = 16.dp)) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_voice_card_title), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = style.highEmphasis)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.settings_voice_desc), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_voice_enable), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
                            Text(stringResource(R.string.settings_voice_enable_sub), fontSize = 12.sp, color = style.mediumEmphasis)
                        }
                        Switch(checked = enabled, onCheckedChange = { enabled = it; voice.setEnabled(it) })
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_voice_speak), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
                            Text(stringResource(R.string.settings_voice_speak_sub), fontSize = 12.sp, color = style.mediumEmphasis)
                        }
                        Switch(checked = speak, onCheckedChange = { speak = it; voice.setSpeaksReplies(it) })
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = voiceName, onValueChange = { voiceName = it.take(24); voice.setCustomName(voiceName) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.settings_voice_name_label)) }
                    )

                    // ---- Personalidad: actitud, sonidos y prompt personalizado (solo afectan a la voz) ----
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.settings_voice_mode_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                    Text(stringResource(R.string.settings_voice_mode_sub), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceMode.values().forEach { m ->
                            FilterChip(
                                selected = voiceMode == m,
                                onClick = { voiceMode = m; voice.setMode(m) },
                                label = { Text(stringResource(voiceModeLabel(m)), fontSize = 13.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(voiceModeDesc(voiceMode)), fontSize = 12.sp, color = style.mediumEmphasis)


                    Spacer(Modifier.height(10.dp))
                    settingsAiSectionParte2Seccion3(voicePromptState, voice)
                    Text(stringResource(R.string.settings_voice_prompt_hint), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(6.dp))
                    val examples = listOf(
                        stringResource(R.string.voice_prompt_ex1_label) to stringResource(R.string.voice_prompt_ex1),
                        stringResource(R.string.voice_prompt_ex2_label) to stringResource(R.string.voice_prompt_ex2),
                        stringResource(R.string.voice_prompt_ex3_label) to stringResource(R.string.voice_prompt_ex3),
                        stringResource(R.string.voice_prompt_ex4_label) to stringResource(R.string.voice_prompt_ex4)
                    )
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        examples.forEach { (label, text) ->
                            AssistChip(
                                onClick = { voicePrompt = text.take(VoiceSettings.MAX_PROMPT); voice.setCustomPrompt(voicePrompt) },
                                label = { Text(label, fontSize = 13.sp) }
                            )
                        }
                    }
                    // ---- Voz del sistema: selector, velocidad y tono ----
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.settings_voice_tts_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                    Text(stringResource(R.string.settings_voice_tts_sub), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(6.dp))
                    val ttsLabel = { i: Int, v: Voice ->
                        val region = v.locale.displayCountry.ifBlank { v.locale.displayLanguage }
                        composeResources.getString(R.string.voice_tts_voice_item, region, i + 1) +
                            if (v.isNetworkConnectionRequired) " · " + composeResources.getString(R.string.voice_tts_network) else ""
                    }
                    val ttsCurrent = ttsVoices.indexOfFirst { it.name == ttsVoice }.let { i ->
                        if (i >= 0) ttsLabel(i, ttsVoices[i]) else stringResource(R.string.voice_tts_auto)
                    }
                    Box {
                        OutlinedButton(onClick = { ttsMenu = true }, enabled = ttsVoices.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                            Text(ttsCurrent, maxLines = 1)
                        }
                        DropdownMenu(expanded = ttsMenu, onDismissRequest = { ttsMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.voice_tts_auto)) },
                                onClick = { ttsVoice = ""; voice.setTtsVoice(""); ttsMenu = false }
                            )
                            ttsVoices.forEachIndexed { i, v ->
                                DropdownMenuItem(
                                    text = { Text(ttsLabel(i, v)) },
                                    onClick = { ttsVoice = v.name; voice.setTtsVoice(v.name); ttsMenu = false }
                                )
                            }
                        }
                    }
                    if (ttsReady && ttsVoices.isEmpty()) {
                        Text(stringResource(R.string.settings_voice_tts_empty), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                    Text(stringResource(R.string.settings_voice_tts_rate, Math.round(ttsRate * 100)), fontSize = 12.sp, color = style.mediumEmphasis)
                    Slider(
                        value = ttsRate, onValueChange = { ttsRate = it },
                        onValueChangeFinished = { voice.setTtsRate(ttsRate) },
                        valueRange = VoiceSettings.MIN_TTS_MULT..VoiceSettings.MAX_TTS_MULT
                    )
                    Text(stringResource(R.string.settings_voice_tts_pitch, Math.round(ttsPitch * 100)), fontSize = 12.sp, color = style.mediumEmphasis)
                    Slider(
                        value = ttsPitch, onValueChange = { ttsPitch = it },
                        onValueChangeFinished = { voice.setTtsPitch(ttsPitch) },
                        valueRange = VoiceSettings.MIN_TTS_MULT..VoiceSettings.MAX_TTS_MULT
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = ttsEngine != null,
                            onClick = {
                                ttsEngine?.let { e ->
                                    VoiceTts.apply(e, voice, ttsLang)
                                    e.speak(composeResources.getString(R.string.voice_tts_sample, AiChatSettings(context).getName()), TextToSpeech.QUEUE_FLUSH, null, "voice_tts_test")
                                }
                            }
                        ) { Text(stringResource(R.string.settings_voice_tts_test)) }
                        TextButton(onClick = {
                            ttsVoice = ""; ttsRate = 1f; ttsPitch = 1f
                            voice.setTtsVoice(""); voice.setTtsRate(1f); voice.setTtsPitch(1f)
                        }) { Text(stringResource(R.string.settings_voice_tts_reset)) }
                    }
                    TextButton(onClick = {
                        VoiceMemory.clear(context)
                        Toast.makeText(context, composeResources.getString(R.string.settings_voice_memory_cleared), Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.settings_voice_memory_clear)) }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(if (hasKey) R.string.settings_voice_whisper_ok else R.string.settings_voice_whisper_nokey),
                        fontSize = 12.sp, color = if (hasKey) MaterialTheme.colorScheme.primary else style.mediumEmphasis
                    )

                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.settings_voice_power_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                    Text(stringResource(R.string.settings_voice_power_body), fontSize = 12.sp, color = style.mediumEmphasis)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(if (isAssistant) R.string.settings_voice_power_status_on else R.string.settings_voice_power_status_off),
                        fontSize = 12.sp, color = if (isAssistant) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    settingsAiSectionParte2Seccion1()
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.settings_voice_tile_title), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = style.highEmphasis)
                    Text(stringResource(R.string.settings_voice_tile_body), fontSize = 12.sp, color = style.mediumEmphasis)

                    Spacer(Modifier.height(12.dp))
                    settingsAiSectionParte2Seccion2(enabled)
                }
            }
        }
    }

}

@Composable
private fun settingsAiSectionParte2Seccion3(
    voicePromptState: androidx.compose.runtime.MutableState<String>,
    voice: VoiceSettings,
) {
    var voicePrompt by voicePromptState
    OutlinedTextField(
        value = voicePrompt,
        onValueChange = { voicePrompt = it.take(VoiceSettings.MAX_PROMPT); voice.setCustomPrompt(voicePrompt) },
        modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
        label = { Text(stringResource(R.string.settings_voice_prompt_label)) },
        supportingText = { Text("${voicePrompt.length}/${VoiceSettings.MAX_PROMPT}") }
    )
}

@Composable
private fun settingsAiSectionParte2Seccion2(
    enabled: Boolean,
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    Button(onClick = {
        if (!enabled) {
            Toast.makeText(context, composeResources.getString(R.string.settings_voice_enable_first), Toast.LENGTH_SHORT).show()
        } else {
            context.startActivity(android.content.Intent(context, VoiceAssistantActivity::class.java))
        }
    }) { Text(stringResource(R.string.settings_voice_test), fontWeight = FontWeight.Bold) }
}

@Composable
private fun settingsAiSectionParte2Seccion1(
) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        try {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);
            try { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err);}
        }
    }) { Text(stringResource(R.string.settings_voice_power_button)) }

}

private fun LazyListScope.settingsAiSectionParte3(style: SettingsStyle) {

    // ---------- ¿Qué IA usar? Offline (modelo descargado) u Online (Groq con la key del usuario) ----------
    // ---------- Escuchar siempre ("oye <nombre>") ----------
    settingsWakeSection(style)

    // ---------- Control de pantalla (Accesibilidad) + panel de frases (lista blanca / negra) ----------
    settingsJarvisControlSection(style)

    // ---------- Motor de IA + modelo local (solo UNO descargado a la vez) ----------
    item {
        val composeResources = androidx.compose.ui.platform.LocalResources.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var installed by remember { mutableStateOf(LocalLlm.installed(context)) }
        var downloading by remember { mutableStateOf<AiModel?>(null) }   // null = sin descarga en curso
        var progress by remember { mutableStateOf(0f) }
        var job by remember { mutableStateOf<Job?>(null) }
        var showTerms by remember { mutableStateOf(false) }
        var confirmDelete by remember { mutableStateOf(false) }

        if (showTerms) AiTermsDialog(onAccept = null, onDismiss = { showTerms = false })
        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.settings_ai_local_delete_title)) },
            text = { Text(stringResource(R.string.settings_ai_local_delete_body)) },
            confirmButton = { TextButton(onClick = { LocalLlm.deleteModel(context); installed = null; confirmDelete = false }) { Text(stringResource(R.string.settings_ai_key_remove)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } }
        )

        SettingsSectionHeader(style, stringResource(R.string.settings_ai_engine_title))
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.settings_ai_models_hint), fontSize = 12.sp, color = style.mediumEmphasis)
            Spacer(Modifier.height(8.dp))
            AiModel.values().forEach { m ->
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(m.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = style.highEmphasis)
                        Text(stringResource(R.string.settings_ai_model_meta, m.sizeLabel, m.licenseName), fontSize = 12.sp, color = style.mediumEmphasis)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(m.descRes), fontSize = 12.sp, color = style.mediumEmphasis)
                        Spacer(Modifier.height(10.dp))
                        when {
                            downloading == m -> {
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(4.dp))
                                Text("${(progress * 100).toInt()}%", fontSize = 12.sp, color = style.mediumEmphasis)
                                OutlinedButton(onClick = { job?.cancel(); downloading = null }) { Text(stringResource(R.string.action_cancel)) }
                            }
                            installed == m -> {
                                Text(stringResource(R.string.settings_ai_local_ready, LocalLlm.sizeOnDiskMb(context).toString()), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                                OutlinedButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.settings_ai_local_delete)) }
                            }
                            installed != null || downloading != null -> {
                                // Ya hay otro modelo (o una descarga en curso): este queda bloqueado hasta borrar el actual.
                                Text(stringResource(R.string.settings_ai_model_locked), fontSize = 12.sp, color = style.mediumEmphasis)
                            }
                            else -> {
                                Text(stringResource(R.string.settings_ai_local_wifi), fontSize = 12.sp, color = style.mediumEmphasis)
                                Spacer(Modifier.height(6.dp))
                                Button(onClick = {
                                    progress = 0f
                                    downloading = m
                                    job = scope.launch {
                                        try {
                                            LocalLlm.download(context, m) { progress = it }
                                            installed = LocalLlm.installed(context)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                                            Toast.makeText(context, composeResources.getString(R.string.settings_ai_local_fail, e.message ?: ""), Toast.LENGTH_LONG).show()
                                        } finally { downloading = null }
                                    }
                                }) { Text(stringResource(R.string.settings_ai_local_download), fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            TextButton(onClick = { showTerms = true }) { Text(stringResource(R.string.settings_ai_terms_button)) }
        }
    }

    // ---------- Nombre ----------
    item {
        val context = LocalContext.current
        val ai = remember { AiChatSettings(context) }
        var name by remember { mutableStateOf(ai.getName()) }
        SettingsSectionHeader(style, stringResource(R.string.settings_ai_name_title))
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(24); ai.saveName(name) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_ai_name_label)) }
            )
        }
    }

    // ---------- Color de burbujas ----------
}

private fun LazyListScope.settingsAiSectionParte4(style: SettingsStyle) {

    // ---------- ¿Qué IA usar? Offline (modelo descargado) u Online (Groq con la key del usuario) ----------
    item {
        val context = LocalContext.current
        val ai = remember { AiChatSettings(context) }
        var mode by remember { mutableStateOf(ai.getBubbleMode()) }
        var hex by remember { mutableStateOf(ai.getBubbleHex()) }
        SettingsSectionHeader(style, stringResource(R.string.settings_ai_bubbles_title))
        Column(Modifier.padding(horizontal = 16.dp)) {
            listOf(
                AiChatSettings.MODE_ADAPTIVE to R.string.settings_ai_bubbles_adaptive,
                AiChatSettings.MODE_CUSTOM to R.string.settings_ai_bubbles_custom,
                AiChatSettings.MODE_RAINBOW to R.string.settings_ai_bubbles_rainbow
            ).forEach { (value, label) ->
                Row(
                    Modifier.fillMaxWidth().clickable { mode = value; ai.saveBubbleMode(value) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = mode == value, onClick = { mode = value; ai.saveBubbleMode(value) })
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(label), fontSize = 14.sp, color = style.highEmphasis)
                }
            }
            if (mode == AiChatSettings.MODE_CUSTOM) {
                Spacer(Modifier.height(6.dp))
                val presets = listOf(
                    "#F44336", "#E91E63", "#9C27B0", "#673AB7", "#3F51B5", "#2196F3", "#03A9F4", "#00BCD4",
                    "#009688", "#4CAF50", "#8BC34A", "#FFC107", "#FF9800", "#FF5722", "#795548", "#9E9E9E"
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { p ->
                        val selected = hex.equals(p, ignoreCase = true)
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(parseCustomTextColor(p))
                                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Gray, RoundedCornerShape(8.dp))
                                .clickable { hex = p; ai.saveBubbleHex(p) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = hex, onValueChange = { hex = it; ai.saveBubbleHex(it) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.settings_hex_rrggbb_o_rgba_r_g_b_a)) }
                )
            }
            if (mode == AiChatSettings.MODE_RAINBOW) {
                Text(stringResource(R.string.settings_ai_bubbles_rainbow_desc), fontSize = 11.sp, color = style.mediumEmphasis, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/** Fila con radio + título + descripción corta (modo de IA y modelo online). */
@Composable
private fun AiModeRow(selected: Boolean, style: SettingsStyle, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.padding(top = 2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
            Text(subtitle, fontSize = 12.sp, color = style.mediumEmphasis)
        }
    }
}

private fun voiceModeLabel(m: VoiceMode): Int = when (m) {
    VoiceMode.BUTLER -> R.string.voice_mode_butler
    VoiceMode.FRIEND -> R.string.voice_mode_friend
    VoiceMode.HYPE -> R.string.voice_mode_hype
    VoiceMode.ZEN -> R.string.voice_mode_zen
    VoiceMode.SARCASTIC -> R.string.voice_mode_sarcastic
}

private fun voiceModeDesc(m: VoiceMode): Int = when (m) {
    VoiceMode.BUTLER -> R.string.voice_mode_butler_desc
    VoiceMode.FRIEND -> R.string.voice_mode_friend_desc
    VoiceMode.HYPE -> R.string.voice_mode_hype_desc
    VoiceMode.ZEN -> R.string.voice_mode_zen_desc
    VoiceMode.SARCASTIC -> R.string.voice_mode_sarcastic_desc
}
