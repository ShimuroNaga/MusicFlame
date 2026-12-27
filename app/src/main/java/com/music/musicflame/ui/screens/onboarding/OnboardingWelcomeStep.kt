package com.music.musicflame.ui.screens.onboarding

import com.music.musicflame.ui.icons.Icon
import android.app.Activity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.music.musicflame.R
import com.music.musicflame.data.AppLanguage
import com.music.musicflame.data.LanguageManager
import com.music.musicflame.ui.theme.LocalAppTextColor

/**
 * Paso de bienvenida: hero animado, qué ofrece la app y selector de idioma
 * (lo primero que conviene fijar, porque el resto del asistente ya se ve en ese idioma).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWelcomeStep() {
    val context = LocalContext.current
    val highEmphasis = LocalAppTextColor.current
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    val primary = MaterialTheme.colorScheme.primary

    var language by remember { mutableStateOf(LanguageManager.current(context)) }

    com.music.musicflame.data.TrackAnimation("Flama de bienvenida: welcome_flame")
    val pulse = rememberInfiniteTransition(label = "welcome_flame")
    val flameScale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "flame_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .size(132.dp)
                .scale(flameScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(primary.copy(alpha = 0.35f), primary.copy(alpha = 0.05f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                modifier = Modifier.size(76.dp),
                tint = primary
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.ob2_wel_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            color = highEmphasis
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.ob2_wel_hint),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = mediumEmphasis
        )
        Spacer(Modifier.height(24.dp))

        WelcomeFeature(Icons.Filled.LibraryMusic, R.string.ob2_wel_f1_title, R.string.ob2_wel_f1_desc)
        WelcomeFeature(Icons.Filled.Palette, R.string.ob2_wel_f2_title, R.string.ob2_wel_f2_desc)
        WelcomeFeature(Icons.Filled.Backup, R.string.ob2_wel_f3_title, R.string.ob2_wel_f3_desc)

        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.ob2_wel_language),
            modifier = Modifier.align(Alignment.Start),
            fontWeight = FontWeight.Black,
            color = primary
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppLanguage.entries.forEach { option ->
                FilterChip(
                    selected = language == option,
                    onClick = {
                        if (language != option) {
                            language = option
                            // En Android 13+ esto recrea la Activity; el paso actual se
                            // conserva porque OnboardingScreen lo guarda en las prefs.
                            (context as? Activity)?.let { LanguageManager.apply(it, option) }
                        }
                    },
                    label = {
                        Text(
                            when (option) {
                                AppLanguage.SYSTEM -> stringResource(R.string.ob2_lang_system)
                                AppLanguage.SPANISH -> "Español"
                                AppLanguage.ENGLISH -> "English"
                                AppLanguage.PORTUGUESE_BR -> "Português (BR)"
                                AppLanguage.CHINESE -> "简体中文"
                                AppLanguage.HINDI -> "हिन्दी"
                                AppLanguage.ARABIC -> "العربية"
                            }
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WelcomeFeature(icon: ImageVector, titleRes: Int, descRes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(stringResource(titleRes), fontWeight = FontWeight.SemiBold, color = LocalAppTextColor.current)
            Text(
                stringResource(descRes),
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppTextColor.current.copy(alpha = 0.7f)
            )
        }
    }
}
