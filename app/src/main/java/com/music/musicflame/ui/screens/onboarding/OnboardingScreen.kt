package com.music.musicflame.ui.screens.onboarding

import com.music.musicflame.ui.icons.Icon
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.musicflame.R
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.data.SettingsStore
import com.music.musicflame.ui.theme.LocalAppTextColor

/**
 * Orden del asistente. [mascotStep] es el número que entiende WizardMascot
 * (1..6 son los pasos originales; 7 y 8 son los nuevos).
 */
private enum class WizardStep(val mascotStep: Int) {
    WELCOME(7),
    BACKUP(8),
    NAME(9),
    PERMISSIONS(1),
    APPEARANCE(2),
    SONGS(3),
    ACCOUNT(4),
    LYRICS(5),
    FINISH(6)
}

private const val PREF_STEP = "onboarding_step"

/**
 * Wizard de primer uso: se muestra UNA sola vez (controlado por
 * SettingsRepository.isOnboardingCompleted()). Copia — no reemplaza — los
 * ajustes reales de la app, organizados en pasos, usando los mismos colores y
 * componentes que SettingsScreen.kt.
 *
 * Novedades: bienvenida con idioma, pregunta de copia de seguridad, indicador
 * de pasos, transición direccional, botón atrás del sistema, resumen final y
 * el paso actual se guarda (si Android recrea la Activity al cambiar de idioma
 * o el usuario cierra la app, retoma donde iba).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    isUserSignedIn: Boolean,
    userName: String?,
    onSignInClick: () -> Unit,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val settingsRepo = remember { SettingsRepository(context) }
    val store = remember { SettingsStore.get(context) }
    val highEmphasis = LocalAppTextColor.current
    val steps = remember { WizardStep.entries }

    var currentIndex by remember {
        mutableIntStateOf(store.getInt(PREF_STEP, 0).coerceIn(0, steps.lastIndex))
    }
    var restoredCount by rememberSaveable { mutableStateOf<Int?>(null) }
    val step = steps[currentIndex]

    LaunchedEffect(currentIndex) { store.edit().putInt(PREF_STEP, currentIndex).apply() }
    BackHandler(enabled = currentIndex > 0) { currentIndex-- }

    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    // Si el tema trae un fondo translúcido (p. ej. con imagen de fondo), usa una superficie opaca.
    val solidBg = if (bg.alpha > 0.99f) bg else MaterialTheme.colorScheme.surface.copy(alpha = 1f)

    Scaffold(
        containerColor = Color.Transparent,
        // Primero un fondo 100% OPACO (si no, se ve la app de atrás) y encima el degradado suave.
        // También se consumen los toques para que nada llegue a la pantalla de atrás.
        modifier = Modifier
            .background(solidBg)
            .background(Brush.verticalGradient(listOf(primary.copy(alpha = 0.14f), solidBg, solidBg)))
            .pointerInput(Unit) { detectTapGestures { } },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.ob_sc_title), color = highEmphasis) },
                    navigationIcon = {
                        if (currentIndex > 0) {
                            IconButton(onClick = { currentIndex-- }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.main_back),
                                    tint = highEmphasis
                                )
                            }
                        }
                    },
                    actions = {
                        Text(
                            stringResource(R.string.ob2_step_counter, currentIndex + 1, steps.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = highEmphasis.copy(alpha = 0.7f),
                            modifier = Modifier.padding(end = 16.dp)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
                // Indicador segmentado: una cápsula por paso.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    steps.forEachIndexed { i, _ ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i <= currentIndex) primary else MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                }
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WizardMascot(
                        step = step.mascotStep,
                        forceCelebrate = step == WizardStep.ACCOUNT && isUserSignedIn
                    )
                    if (step == WizardStep.ACCOUNT) {
                        TextButton(onClick = { currentIndex++ }) { Text(stringResource(R.string.ob_sc_skip)) }
                    }
                    if (step == WizardStep.NAME) {
                        TextButton(onClick = {
                            settingsRepo.saveUserDisplayName("")
                            currentIndex++
                        }) { Text(stringResource(R.string.ob_sc_skip)) }
                    }
                }

                Button(
                    onClick = {
                        if (currentIndex < steps.lastIndex) {
                            currentIndex++
                        } else {
                            store.edit().remove(PREF_STEP).apply()
                            settingsRepo.setOnboardingCompleted(true)
                            // Together ya pudo crearse antes de que escribiera su nombre: que lo tome.
                            com.music.musicflame.together.TogetherManager.current?.refreshDefaultName()
                            onFinished()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        if (step == WizardStep.FINISH) stringResource(R.string.ob_sc_start)
                        else stringResource(R.string.fp_next)
                    )
                }
            }
        }
    ) { padding ->
        CompositionLocalProvider(LocalContentColor provides highEmphasis) {
            AnimatedContent(
                targetState = currentIndex,
                modifier = Modifier.padding(padding).fillMaxSize(),
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(260)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(200)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(150)))
                },
                label = "onboarding_step"
            ) { index ->
                when (steps[index]) {
                    WizardStep.WELCOME -> OnboardingWelcomeStep()
                    WizardStep.BACKUP -> OnboardingBackupStep(
                        restoredCount = restoredCount,
                        onRestored = { restoredCount = it },
                        onReset = { restoredCount = null }
                    )
                    WizardStep.NAME -> OnboardingNameStep(settingsRepo = settingsRepo)
                    WizardStep.PERMISSIONS -> OnboardingPermissionsStep()
                    WizardStep.APPEARANCE -> OnboardingAppearanceStep(settingsRepo = settingsRepo)
                    WizardStep.SONGS -> OnboardingSongsStep(settingsRepo = settingsRepo)
                    WizardStep.ACCOUNT -> OnboardingAccountStep(
                        isUserSignedIn = isUserSignedIn,
                        userName = userName,
                        onSignInClick = onSignInClick
                    )
                    WizardStep.LYRICS -> OnboardingLyricsStep(settingsRepo = settingsRepo)
                    WizardStep.FINISH -> OnboardingCommunityStep(
                        settingsRepo = settingsRepo,
                        isUserSignedIn = isUserSignedIn,
                        restoredCount = restoredCount
                    )
                }
            }
        }
    }
}