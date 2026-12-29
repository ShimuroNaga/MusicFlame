package com.music.musicflame.ui.screens.onboarding

import com.music.musicflame.ui.icons.Icon
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.music.musicflame.AlbumArtShapeType
import com.music.musicflame.R
import com.music.musicflame.data.AppIconManager
import com.music.musicflame.data.CoverDesign
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.ui.components.AlbumArtShapePreview
import com.music.musicflame.ui.components.CoverDesignEditorDialog
import com.music.musicflame.ui.theme.LocalAppTextColor
import com.music.musicflame.ui.theme.parseCustomTextColor

// Mismos iconos, mismas claves y mismos labels que appIconOptions en SettingsScreen.kt
private val appIconOptions = listOf(
    Triple("default", "MusicFlame", R.mipmap.ic_launcher_musicflameupgrade),
    Triple("classic", "Original (versión anterior)", R.mipmap.ic_launcher),
    Triple("cookies", "Cookies N Cream", R.mipmap.ic_launcher_cookies),
    Triple("remix", "RemixFlame", R.mipmap.ic_launcher_remixflame),
    Triple("musicpika", "MusicPika", R.mipmap.ic_launcher_musicpika),
    Triple("musicbear", "BearFlame", R.mipmap.ic_launcher_musicbear),
    Triple("stoneflame", "StoneFlame", R.mipmap.ic_launcher_stoneflame)
)

// Mismos labels que muestra el diálogo de forma de carátula en SettingsScreen.kt
@Composable
private fun shapeLabel(shape: AlbumArtShapeType) = when (shape) {
    AlbumArtShapeType.SQUARE -> stringResource(R.string.settings_cuadrado)
    AlbumArtShapeType.CIRCLE -> stringResource(R.string.settings_circulo)
    AlbumArtShapeType.HEXAGON -> stringResource(R.string.settings_hexagono)
    AlbumArtShapeType.VINYL -> stringResource(R.string.settings_vinilo)
    AlbumArtShapeType.SQUIRCLE -> stringResource(R.string.settings_squircle)
    AlbumArtShapeType.CUSTOM -> stringResource(R.string.option_custom)
}

// Las claves de tema se guardan en español; esto traduce el texto visible.
@Composable
private fun themeLabel(theme: String) = when (theme) {
    "Siguiendo al sistema" -> stringResource(R.string.settings_siguiendo_al_sistema)
    "Fondo blanco" -> stringResource(R.string.settings_fondo_blanco)
    "Fondo oscuro" -> stringResource(R.string.settings_fondo_oscuro)
    else -> theme
}

// Los nombres de ícono se guardan por clave; esto traduce los que llevan texto en español.
@Composable
private fun iconLabel(key: String, fallback: String) = when (key) {
    "classic" -> stringResource(R.string.settings_original_version_anterior)
    else -> fallback
}

// Mismos textos exactos que usa MusicFlameTheme para leer/guardar "app_theme"
private val themeOptions = listOf("Siguiendo al sistema", "Fondo blanco", "Fondo oscuro")

// Misma paleta exacta que el diálogo "Color de texto" de SettingsScreen.kt
private val presetTextColors = listOf(
    "#FFFFFF", "#000000", "#F44336", "#E91E63", "#9C27B0",
    "#673AB7", "#3F51B5", "#2196F3", "#03A9F4", "#00BCD4",
    "#009688", "#4CAF50", "#8BC34A", "#CDDC39", "#FFEB3B",
    "#FFC107", "#FF9800", "#FF5722", "#795548", "#9E9E9E"
)

@Composable
fun OnboardingAppearanceStep(settingsRepo: SettingsRepository) {
    val context = LocalContext.current
    val listItemColors = onboardingListItemColors()
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val highEmphasis = LocalAppTextColor.current
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    val trailingColor = MaterialTheme.colorScheme.primary

    val selectedIconState = remember { mutableStateOf<String>(settingsRepo.getSelectedAppIcon()) }
    var selectedIcon by selectedIconState
    val selectedThemeState = remember { mutableStateOf<String>(settingsRepo.getAppTheme()) }
    var selectedTheme by selectedThemeState
    var selectedShape by remember { mutableStateOf(settingsRepo.getAlbumArtShape()) }
    // Diseños propios (editor de carátulas): se muestran junto a las formas fijas.
    var coverDesigns by remember { mutableStateOf(settingsRepo.getCoverDesigns()) }
    var selectedDesignId by remember { mutableStateOf(settingsRepo.getActiveCoverDesignId()) }
    val showCoverEditorState = remember { mutableStateOf<Boolean>(false) }
    var showCoverEditor by showCoverEditorState
    // "Negro" y "Blanco" se fusionaron en una sola opción "Adaptativo": MusicFlameTheme
    // siempre auto-corrige el color de texto contra la luminancia real del fondo (ver
    // Theme.kt), así que mantenerlos como dos presets separados era engañoso — daba a
    // entender que el usuario fijaba un color fijo cuando en realidad ambos terminaban
    // resolviéndose al mismo blanco/negro automático. Si lo guardado es un preset legado
    // ("Negro"/"Blanco" de instalaciones previas), se muestra como "Adaptativo"; solo
    // "Personalizado" se respeta tal cual.
    var selectedTextColor by remember {
        mutableStateOf(
            settingsRepo.getAppTextColor().let { stored ->
                if (stored == "Personalizado") stored else "Adaptativo"
            }
        )
    }
    val customTextColorHexState = remember { mutableStateOf<String>(settingsRepo.getCustomTextColorHex()) }
    var customTextColorHex by customTextColorHexState

    if (showCoverEditor) {
        CoverDesignEditorDialog(
            initial = null,
            previewSong = null,
            onDismiss = { showCoverEditor = false },
            onSave = { saved ->
                // En el onboarding cada opción se aplica al tocarla, así que el diseño
                // recién creado queda elegido de una vez.
                val updated = coverDesigns + saved
                settingsRepo.saveCoverDesigns(updated)
                settingsRepo.saveActiveCoverDesignId(saved.id)
                settingsRepo.saveAlbumArtShape(AlbumArtShapeType.CUSTOM)
                coverDesigns = updated
                selectedDesignId = saved.id
                selectedShape = AlbumArtShapeType.CUSTOM
                showCoverEditor = false
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
    ) {
        item {
            OnboardingAppearanceStepSeccion3()
        }

        item { onboardingSectionHeader(stringResource(R.string.ob_ap_icon)) }
        item {
            OnboardingAppearanceStepSeccion4(selectedIconState, settingsRepo)
        }

        item { onboardingSectionHeader(stringResource(R.string.ob_ap_theme)) }
        item {
            OnboardingAppearanceStepSeccion6(selectedThemeState, settingsRepo)
        }

        item { onboardingSectionHeader(stringResource(R.string.ob_ap_text_color)) }
        item {
            Column {
                listOf("Adaptativo", "Personalizado").forEach { colorOption ->
                    ListItem(
                        headlineContent = { Text(colorOption) },
                        leadingContent = {
                            RadioButton(
                                selected = selectedTextColor == colorOption,
                                onClick = {
                                    selectedTextColor = colorOption
                                    settingsRepo.saveAppTextColor(colorOption)
                                }
                            )
                        },
                        colors = listItemColors,
                        modifier = Modifier.clickable {
                            selectedTextColor = colorOption
                            settingsRepo.saveAppTextColor(colorOption)
                        }
                    )
                }

                if (selectedTextColor == "Personalizado") {
                    OnboardingAppearanceStepSeccion5(customTextColorHexState, settingsRepo)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customTextColorHex,
                        onValueChange = {
                            customTextColorHex = it
                            settingsRepo.saveCustomTextColorHex(it)
                        },
                        label = { Text(stringResource(R.string.ob_ap_hex)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                }

                if (selectedTextColor == "Adaptativo") {
                    OnboardingAppearanceStepSeccion2()
                }
            }
            HorizontalDivider(color = dividerColor)
        }

        item { onboardingSectionHeader(stringResource(R.string.ob_ap_shape)) }
        item {
            // Reusa la Shape real (HexagonShape, SquircleShape, VinylOverlay, etc.)
            // de AlbumArt.kt — la misma que usa el reproductor de verdad, no una
            // aproximación visual hecha aparte para el onboarding.
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(AlbumArtShapeType.entries.filter { it != AlbumArtShapeType.CUSTOM }) { shape ->
                    val isSelected = selectedShape == shape
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            selectedShape = shape
                            settingsRepo.saveAlbumArtShape(shape)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .background(
                                    if (isSelected) trailingColor.copy(alpha = 0.15f) else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(8.dp)
                        ) {
                            AlbumArtShapePreview(shape = shape, size = 44.dp, color = trailingColor)
                        }
                        Text(
                            shapeLabel(shape),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) trailingColor else mediumEmphasis
                        )
                    }
                }

                // Diseños propios ya creados
                items(coverDesigns, key = { it.id }) { design ->
                    val isSelected = selectedShape == AlbumArtShapeType.CUSTOM && selectedDesignId == design.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            selectedShape = AlbumArtShapeType.CUSTOM
                            selectedDesignId = design.id
                            settingsRepo.saveAlbumArtShape(AlbumArtShapeType.CUSTOM)
                            settingsRepo.saveActiveCoverDesignId(design.id)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .background(
                                    if (isSelected) trailingColor.copy(alpha = 0.15f) else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(8.dp)
                        ) {
                            AlbumArtShapePreview(
                                shape = AlbumArtShapeType.CUSTOM,
                                size = 44.dp,
                                color = trailingColor,
                                customDesign = design
                            )
                        }
                        Text(
                            design.name,
                            fontSize = 12.sp,
                            maxLines = 1,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) trailingColor else mediumEmphasis,
                            modifier = Modifier.widthIn(max = 72.dp)
                        )
                    }
                }

                // "+ Crear diseño": abre el editor
                item {
                    OnboardingAppearanceStepSeccion7(showCoverEditorState)
                }
            }
            HorizontalDivider(color = dividerColor)
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun OnboardingAppearanceStepSeccion7(
    showCoverEditorState: androidx.compose.runtime.MutableState<Boolean>,
) {
    var showCoverEditor by showCoverEditorState
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { showCoverEditor = true }
    ) {
        OnboardingAppearanceStepSeccion1()
        Text(stringResource(R.string.ob_ap_create_design), fontSize = 12.sp, color = mediumEmphasis)
    }
}

@Composable
private fun OnboardingAppearanceStepSeccion6(
    selectedThemeState: androidx.compose.runtime.MutableState<String>,
    settingsRepo: SettingsRepository,
) {
    var selectedTheme by selectedThemeState
    val listItemColors = onboardingListItemColors()
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    Column {
        themeOptions.forEach { theme ->
            ListItem(
                headlineContent = { Text(themeLabel(theme)) },
                leadingContent = {
                    RadioButton(
                        selected = selectedTheme == theme,
                        onClick = {
                            selectedTheme = theme
                            settingsRepo.saveAppTheme(theme)
                        }
                    )
                },
                colors = listItemColors,
                modifier = Modifier.clickable {
                    selectedTheme = theme
                    settingsRepo.saveAppTheme(theme)
                }
            )
        }
    }
    HorizontalDivider(color = dividerColor)
}

@Composable
private fun OnboardingAppearanceStepSeccion5(
    customTextColorHexState: androidx.compose.runtime.MutableState<String>,
    settingsRepo: SettingsRepository,
) {
    var customTextColorHex by customTextColorHexState
    val trailingColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        presetTextColors.forEach { hex ->
            val isSelected = customTextColorHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(parseCustomTextColor(hex))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) trailingColor else Color.Gray,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        customTextColorHex = hex
                        settingsRepo.saveCustomTextColorHex(hex)
                    }
            )
        }
    }
}

@Composable
private fun OnboardingAppearanceStepSeccion4(
    selectedIconState: androidx.compose.runtime.MutableState<String>,
    settingsRepo: SettingsRepository,
) {
    var selectedIcon by selectedIconState
    val context = LocalContext.current
    val trailingColor = MaterialTheme.colorScheme.primary
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(appIconOptions) { (key, rawLabel, previewRes) ->
            val label = iconLabel(key, rawLabel)
            val isSelected = selectedIcon == key
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable {
                    selectedIcon = key
                    settingsRepo.saveSelectedAppIcon(key)
                    AppIconManager.setIcon(context, key)
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) trailingColor.copy(alpha = 0.15f)
                            else Color.Transparent
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = previewRes,
                        contentDescription = label,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) trailingColor else mediumEmphasis
                )
            }
        }
    }
    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun OnboardingAppearanceStepSeccion3(
) {
    val highEmphasis = LocalAppTextColor.current
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    Text(
        stringResource(R.string.ob_ap_title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = highEmphasis
    )
    Text(
        stringResource(R.string.ob_ap_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = mediumEmphasis,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun OnboardingAppearanceStepSeccion2(
) {
    val trailingColor = MaterialTheme.colorScheme.primary
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Info,
            contentDescription = null,
            tint = trailingColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.ob_ap_adaptive),
            color = mediumEmphasis,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun OnboardingAppearanceStepSeccion1(
) {
    val trailingColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .padding(4.dp)
            .padding(8.dp)
            .size(44.dp)
            .border(1.5.dp, trailingColor, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text("+", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = trailingColor)
    }
}