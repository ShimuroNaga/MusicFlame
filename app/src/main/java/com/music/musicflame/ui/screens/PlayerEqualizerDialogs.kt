package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.musicflame.R
import com.music.musicflame.data.ProStatusHolder

/**
 * Diálogos del 6to botón de la fila (selector de ecualizador, Audio 8D, Studio Pro EQ y EQ PRO).
 * showEqChooserState es el único estado que se comparte con el resto del reproductor
 * (lo activa el botón de ecualizador de la fila de acciones).
 */
@Composable
internal fun PlayerEqualizerDialogs(
    context: Context,
    showEqChooserState: MutableState<Boolean>
) {
    var showEqChooser by showEqChooserState
    // --- ECUALIZADOR (6to botón de la fila) ---
    // No se recrea nada: se reutilizan tal cual los diálogos de Ajustes > Canciones > Ecualizador
    // (Studio Pro EQ de 5 bandas + graves/virtualizer/reverb/presets, y EQ PRO de 10 bandas).
    // Los estados se leen del mismo SettingsRepository que usa SettingsScreen.
    // AUDIO 8D: el switch del selector lo activa/apaga al instante; tocar la fila abre sus ajustes.
    var showAudio8dDialog by remember { mutableStateOf(false) }
    var audio8dOn by remember {
        mutableStateOf(
            com.music.musicflame.data.SettingsStore.get(context)
                .getBoolean("audio8d_enabled", false)
        )
    }
    val showEqualizerDialog = remember { mutableStateOf(false) }
    val showProEqualizerDialog = remember { mutableStateOf(false) }
    val eqSettingsRepo = remember { com.music.musicflame.data.SettingsRepository(context) }
    val eqSharedPrefs = remember { com.music.musicflame.data.SettingsStore.get(context) }
    val eqPresetSelected = remember { mutableStateOf(eqSettingsRepo.getEqPresetSelected()) }
    val eqSliders = remember { List(5) { i -> mutableStateOf(eqSettingsRepo.getEqBand(i)) } }
    val eqBassBoost = remember { mutableStateOf(eqSettingsRepo.getBassBoost()) }
    val eqVirtualizer = remember { mutableStateOf(eqSettingsRepo.getVirtualizer()) }
    val eqVolume = remember { mutableStateOf(eqSettingsRepo.getEqVolume()) }
    if (showEqChooser) {
        val isProEqUnlocked = com.music.musicflame.data.ProStatusHolder.isItemUnlocked("pro_eq_10band")
        AlertDialog(
            onDismissRequest = { showEqChooser = false },
            title = { Text(stringResource(R.string.fp_equalizer)) },
            text = {
                Column {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_studio_pro_eq)) },
                        supportingContent = { Text(stringResource(R.string.fp_eq_studio_desc)) },
                        modifier = Modifier.clickable {
                            showEqChooser = false
                            showEqualizerDialog.value = true
                        }
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_eq_pro_10_bandas)) },
                        supportingContent = { Text(stringResource(R.string.fp_eq_pro_desc)) },
                        trailingContent = {
                            if (!isProEqUnlocked) {
                                Icon(Icons.Filled.Lock, contentDescription = stringResource(R.string.settings_bloqueado), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            }
                        },
                        modifier = Modifier.clickable {
                            showEqChooser = false
                            showProEqualizerDialog.value = true
                        }
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.audio8d_title)) },
                        supportingContent = { Text(stringResource(R.string.audio8d_desc)) },
                        trailingContent = {
                            Switch(
                                checked = audio8dOn,
                                onCheckedChange = { on ->
                                    audio8dOn = on
                                    com.music.musicflame.data.SettingsStore.get(context)
                                        .edit().putBoolean("audio8d_enabled", on).apply()
                                    context.sendBroadcast(
                                        android.content.Intent("com.music.musicflame.UPDATE_EQ")
                                            .setPackage(context.packageName)
                                    )
                                }
                            )
                        },
                        modifier = Modifier.clickable {
                            showEqChooser = false
                            showAudio8dDialog = true
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showEqChooser = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
    if (showAudio8dDialog) {
        Audio8DDialog(onDismiss = {
            showAudio8dDialog = false
            // Por si el usuario lo prendió/apagó dentro del diálogo, se refleja en el selector.
            audio8dOn = com.music.musicflame.data.SettingsStore.get(context)
                .getBoolean("audio8d_enabled", false)
        })
    }
    SettingsEqualizerDialog(
        context = context,
        settingsRepo = eqSettingsRepo,
        sharedPrefs = eqSharedPrefs,
        showEqualizerDialog = showEqualizerDialog,
        eqPresetSelected = eqPresetSelected,
        slidersValues = eqSliders,
        bassBoost = eqBassBoost,
        virtualizer = eqVirtualizer,
        eqVolume = eqVolume
    )
    SettingsProEqualizerDialog(showProEqualizerDialog = showProEqualizerDialog)
}
