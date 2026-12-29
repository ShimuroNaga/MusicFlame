package com.music.musicflame.ui.screens.onboarding

import com.music.musicflame.ui.icons.Icon
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.music.musicflame.R
import com.music.musicflame.data.ConfigExportRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pregunta si el usuario ya tiene una copia de seguridad (el .json de
 * Ajustes > Copia de seguridad). Si dice que sí, la restaura con el mismo
 * ConfigExportRepository.importFromJson que usa SettingsScreen.kt; los pasos
 * siguientes leen las prefs al componerse, así que ya muestran lo restaurado.
 */
@Composable
fun OnboardingBackupStep(
    restoredCount: Int?,
    onRestored: (Int) -> Unit,
    onReset: () -> Unit
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val highEmphasis = com.music.musicflame.ui.theme.LocalAppTextColor.current
    val mediumEmphasis = highEmphasis.copy(alpha = 0.7f)

    // 0 = sin responder, 1 = sí tengo copia, 2 = empezar desde cero
    var choice by rememberSaveable { mutableIntStateOf(if (restoredCount != null) 1 else 0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        loading = true
        error = null
        scope.launch {
            try {
                val applied = withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() } ?: ""
                    ConfigExportRepository.importFromJson(context, text)
                }
                onRestored(applied)
            } catch (e: IllegalArgumentException) { com.music.musicflame.data.AppLog.caught(e);
                error = e.message ?: composeResources.getString(R.string.settings_archivo_invalido)
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                error = composeResources.getString(R.string.settings_no_se_pudo_importar_1_s, e.message)
            } finally {
                loading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(
            stringResource(R.string.ob2_bk_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = highEmphasis
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.ob2_bk_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = mediumEmphasis
        )
        Spacer(Modifier.height(20.dp))

        ChoiceCard(
            icon = Icons.Filled.Restore,
            title = stringResource(R.string.ob2_bk_yes_title),
            desc = stringResource(R.string.ob2_bk_yes_desc),
            selected = choice == 1,
            onClick = { choice = 1 }
        )
        Spacer(Modifier.height(10.dp))
        ChoiceCard(
            icon = Icons.Filled.RestartAlt,
            title = stringResource(R.string.ob2_bk_no_title),
            desc = stringResource(R.string.ob2_bk_no_desc),
            selected = choice == 2,
            onClick = { choice = 2; error = null }
        )
        Spacer(Modifier.height(20.dp))

        when (choice) {
            1 -> {
                if (restoredCount != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.ob2_bk_ok, restoredCount),
                            color = highEmphasis,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                        Text(stringResource(R.string.ob2_bk_pick_other))
                    }
                } else {
                    Button(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (loading) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.ob2_bk_loading))
                        } else {
                            Icon(Icons.Filled.FileOpen, null)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.ob2_bk_pick))
                        }
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.ob2_bk_includes),
                    style = MaterialTheme.typography.bodySmall,
                    color = mediumEmphasis
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.ob2_bk_drive),
                    style = MaterialTheme.typography.bodySmall,
                    color = mediumEmphasis
                )
            }
            2 -> Text(
                stringResource(R.string.ob2_bk_no_note),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Start,
                color = mediumEmphasis
            )
        }
        // Si había elegido "sí" y luego cambia a "no", se descarta el estado de restauración mostrado.
        LaunchedEffect(choice) { if (choice == 2 && restoredCount != null) onReset() }
    }
}

@Composable
private fun ChoiceCard(
    icon: ImageVector,
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) primary else MaterialTheme.colorScheme.outlineVariant
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) primary.copy(alpha = 0.10f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = primary, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = com.music.musicflame.ui.theme.LocalAppTextColor.current)
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = com.music.musicflame.ui.theme.LocalAppTextColor.current.copy(alpha = 0.7f)
                )
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}
