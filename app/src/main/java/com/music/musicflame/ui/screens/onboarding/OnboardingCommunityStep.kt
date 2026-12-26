package com.music.musicflame.ui.screens.onboarding

import com.music.musicflame.ui.icons.Icon
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build.VERSION.SDK_INT
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.music.musicflame.R
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.ui.theme.LocalAppTextColor

/** Último paso: resumen de lo configurado + enlaces de la comunidad. */
@Composable
fun OnboardingCommunityStep(
    settingsRepo: SettingsRepository,
    isUserSignedIn: Boolean,
    restoredCount: Int?
) {
    val context = LocalContext.current
    val highEmphasis = LocalAppTextColor.current
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)

    val audioPermission = if (SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val audioGranted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Celebration,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        val displayName = settingsRepo.getUserDisplayName()
        Text(
            if (displayName.isNotBlank()) stringResource(R.string.ob2_done_named, displayName)
            else stringResource(R.string.ob_cm_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = highEmphasis
        )
        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.ob2_sum_title), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            SummaryRow(
                done = audioGranted,
                text = stringResource(if (audioGranted) R.string.ob2_sum_music_on else R.string.ob2_sum_music_off)
            )
            SummaryRow(done = true, text = stringResource(R.string.ob2_sum_theme, settingsRepo.getAppTheme()))
            SummaryRow(
                done = restoredCount != null,
                text = stringResource(if (restoredCount != null) R.string.ob2_sum_backup_on else R.string.ob2_sum_backup_off)
            )
            SummaryRow(
                done = isUserSignedIn,
                text = stringResource(if (isUserSignedIn) R.string.ob2_sum_account_on else R.string.ob2_sum_account_off)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            stringResource(R.string.ob_cm_hint),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = mediumEmphasis
        )
        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ShimuroNaga/MusicFlame")))
        }) { Text(stringResource(R.string.ob_cm_github)) }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = {
            // Mismo enlace que ya usas en la sección "Comunidad" de SettingsScreen.kt
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/gGZ4zCZvab")))
        }) { Text(stringResource(R.string.ob_cm_discord)) }
    }
}

@Composable
private fun SummaryRow(done: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) MaterialTheme.colorScheme.primary else LocalAppTextColor.current.copy(alpha = 0.4f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(text, color = LocalAppTextColor.current, style = MaterialTheme.typography.bodyMedium)
    }
}
