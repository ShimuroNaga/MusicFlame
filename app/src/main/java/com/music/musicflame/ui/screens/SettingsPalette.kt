package com.music.musicflame.ui.screens

import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import com.music.musicflame.ui.components.ColorWheel
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.ui.palette.ColorMath
import com.music.musicflame.ui.palette.PaletteConfig
import com.music.musicflame.ui.palette.PaletteMode
import com.music.musicflame.ui.palette.PalettePreset
import com.music.musicflame.ui.palette.PalettePresets
import com.music.musicflame.ui.palette.PaletteResolver
import com.music.musicflame.ui.palette.PaletteSlot
import com.music.musicflame.ui.palette.PaletteSlots
import com.music.musicflame.ui.palette.ResolvedPalette
import com.music.musicflame.ui.palette.formatColorHex
import com.music.musicflame.ui.palette.parseColorOrNull
import com.music.musicflame.ui.palette.toColorScheme
import kotlin.math.roundToInt

/**
 * Ajustes > Apariencia > "Colores de la app": selector Material You / Personalizado, presets y editor
 * de colores por elemento con vista previa en vivo.
 *
 * Solo toca la configuración (SettingsRepository.savePaletteConfig). Theme.kt escucha esas claves y
 * reconstruye el esquema, así que el cambio se ve en toda la app al instante.
 */

/**
 * Estado compartido de la sección (mismo patrón que NavBarStyleHolder): cada fila vive en su propio
 * item del LazyColumn y pierde su `remember` al salir de pantalla, así que el valor real se guarda aquí.
 */
internal object PaletteConfigHolder {
    private var holder: MutableState<PaletteConfig>? = null

    fun state(repo: SettingsRepository): MutableState<PaletteConfig> {
        val current = holder
        if (current != null) return current
        return mutableStateOf(repo.getPaletteConfig()).also { holder = it }
    }

    /** Vuelve a leer la configuración cuando se cambió fuera de esta sección. */
    fun refresh(repo: SettingsRepository) {
        holder?.value = repo.getPaletteConfig()
    }
}

private fun applyPalette(repo: SettingsRepository, state: MutableState<PaletteConfig>, config: PaletteConfig) {
    state.value = config
    repo.savePaletteConfig(config)
}

internal fun LazyListScope.settingsPaletteSection(
    style: SettingsStyle,
    settingsRepo: SettingsRepository,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit
) {
    val cfg = PaletteConfigHolder.state(settingsRepo)
    val custom = cfg.value.mode == PaletteMode.CUSTOM

    item { SettingsSectionHeader(style, stringResource(R.string.paleta_grupo_titulo)) }
    item {
        SettingsRow(style, if (custom) SettingsRowPos.First else SettingsRowPos.Only) {
            PaletteModeSelector(style, settingsRepo, cfg)
        }
    }
    if (custom) {
        item {
            SettingsRow(style, SettingsRowPos.Middle) {
                SettingsDivider(style)
                PalettePresetsRow(style, settingsRepo, cfg)
            }
        }
        item {
            SettingsRow(style, SettingsRowPos.Last) {
                SettingsDivider(style)
                PaletteEditor(style, settingsRepo, cfg, unlockedIds, showLockedFeatureToast)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
//  Selector de modo: dos botones
// ---------------------------------------------------------------------------------------------

@Composable
private fun PaletteModeSelector(style: SettingsStyle, repo: SettingsRepository, cfg: MutableState<PaletteConfig>) {
    val current = cfg.value
    Column(Modifier.padding(16.dp)) {
        Text(
            stringResource(R.string.paleta_modo_titulo),
            fontWeight = FontWeight.SemiBold,
            color = style.highEmphasis
        )
        Spacer(Modifier.height(10.dp))
        // minSdk = 31: Material You siempre está disponible, no hace falta botón deshabilitado
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeButton(
                selected = current.mode == PaletteMode.MATERIAL_YOU,
                label = stringResource(R.string.paleta_modo_material_you),
                modifier = Modifier.weight(1f)
            ) { if (current.mode != PaletteMode.MATERIAL_YOU) applyPalette(repo, cfg, current.copy(mode = PaletteMode.MATERIAL_YOU)) }
            ModeButton(
                selected = current.mode == PaletteMode.CUSTOM,
                label = stringResource(R.string.paleta_modo_personalizado),
                modifier = Modifier.weight(1f)
            ) { if (current.mode != PaletteMode.CUSTOM) applyPalette(repo, cfg, current.copy(mode = PaletteMode.CUSTOM)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(
                if (current.mode == PaletteMode.MATERIAL_YOU) R.string.paleta_modo_material_you_desc
                else R.string.paleta_modo_personalizado_desc
            ),
            fontSize = 12.sp,
            color = style.mediumEmphasis
        )
    }
}

@Composable
private fun ModeButton(selected: Boolean, label: String, modifier: Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { Text(label, fontWeight = FontWeight.Bold, maxLines = 1) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label, maxLines = 1) }
    }
}

// ---------------------------------------------------------------------------------------------
//  Presets: tarjetas con círculos de colores
// ---------------------------------------------------------------------------------------------

@Composable
private fun PalettePresetsRow(style: SettingsStyle, repo: SettingsRepository, cfg: MutableState<PaletteConfig>) {
    // Los círculos se muestran en el tema que se está viendo ahora mismo
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Column(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        Text(
            stringResource(R.string.paleta_estilos_titulo),
            modifier = Modifier.padding(horizontal = 16.dp),
            fontWeight = FontWeight.SemiBold,
            color = style.highEmphasis
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // "Custom" va primero y se relee cada vez que cambia la paleta
            val saved = repo.getCustomPalette()
            val custom = saved?.let { PalettePresets.custom(it) }
            val presets = listOfNotNull(custom) + PalettePresets.all
            val current = cfg.value
            items(presets, key = { it.id }) { preset ->
                val selected = current.presetId == preset.id || (preset.id == PalettePresets.CUSTOM_ID &&
                    current.presetId == "" && current.seed == preset.seed && current.slots == preset.slots)
                PresetCard(style, preset, isDark, selected = selected) {
                    applyPalette(repo, cfg, preset.toConfig())
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    style: SettingsStyle,
    preset: PalettePreset,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val pal = remember(preset, isDark) { PaletteResolver.fromSeed(preset.toConfig(), isDark, false) }
    val shape = RoundedCornerShape(18.dp)
    val onBg = Color(pal.onBackground)
    Surface(
        shape = shape,
        color = Color(pal.background),
        border = BorderStroke(
            if (selected) 3.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else style.dividerColor
        ),
        modifier = Modifier.width(152.dp).clip(shape).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ColorDot(pal.primary, 26.dp, onBg)
                ColorDot(pal.primaryContainer, 26.dp, onBg)
                ColorDot(pal.secondary, 26.dp, onBg)
                ColorDot(pal.tertiary, 26.dp, onBg)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ColorDot(pal.surfaceContainerHigh, 26.dp, onBg)
                ColorDot(pal.secondaryContainer, 26.dp, onBg)
                ColorDot(pal.tertiaryContainer, 26.dp, onBg)
                ColorDot(pal.onBackground, 26.dp, onBg)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(preset.nameRes),
                color = onBg,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ColorDot(argb: Int, size: androidx.compose.ui.unit.Dp, outline: Color = Color.Gray) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(argb))
            .border(1.dp, outline.copy(alpha = 0.25f), CircleShape)
    )
}

// ---------------------------------------------------------------------------------------------
//  Editor por elemento + vista previa
// ---------------------------------------------------------------------------------------------

private sealed interface PickTarget {
    data object Seed : PickTarget
    data class Slot(val slot: PaletteSlot) : PickTarget
}

@Composable
private fun PaletteEditor(
    style: SettingsStyle,
    repo: SettingsRepository,
    cfg: MutableState<PaletteConfig>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit
) {
    val appIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // Qué variante se edita (claro u oscuro); arranca en la que se está viendo y sobrevive a la rotación
    var editingDark by rememberSaveable { mutableStateOf(appIsDark) }
    var target by remember { mutableStateOf<PickTarget?>(null) }
    val config = cfg.value
    val amoled = editingDark && repo.isAmoledModeEnabled()
    val palette = remember(config, editingDark, amoled) { PaletteResolver.fromSeed(config, editingDark, amoled) }
    val slots = config.slots.forMode(editingDark)

    Column(Modifier.padding(16.dp)) {
        Text(
            stringResource(R.string.paleta_editor_titulo),
            fontWeight = FontWeight.SemiBold,
            color = style.highEmphasis
        )
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.paleta_editor_desc), fontSize = 12.sp, color = style.mediumEmphasis)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !editingDark,
                onClick = { editingDark = false },
                label = { Text(stringResource(R.string.paleta_editando_claro)) }
            )
            FilterChip(
                selected = editingDark,
                onClick = { editingDark = true },
                label = { Text(stringResource(R.string.paleta_editando_oscuro)) }
            )
        }
        Spacer(Modifier.height(12.dp))
        PalettePreview(palette, style, repo.getWidgetBackgroundOpacity())

        // Aviso si el texto no se va a leer sobre las tarjetas
        if (ColorMath.contrast(ColorMath.opaque(palette.onSurface), ColorMath.opaque(palette.surfaceContainer)) < 3.0) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.paleta_aviso_contraste), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        }
        // Aviso si el texto del widget no se va a leer sobre su fondo
        if (ColorMath.contrast(ColorMath.opaque(palette.widgetText), ColorMath.opaque(palette.widgetBackground)) < 3.0) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.paleta_aviso_contraste_widget), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        }
        // AMOLED manda sobre el fondo y las tarjetas en el tema oscuro (igual que en el resto de la app)
        if (amoled && (slots.containsKey(PaletteSlot.BACKGROUND) || slots.containsKey(PaletteSlot.SURFACE))) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.paleta_aviso_amoled), fontSize = 12.sp, color = style.mediumEmphasis)
        }

        Spacer(Modifier.height(12.dp))
        SlotRow(style, stringResource(R.string.paleta_slot_semilla), config.seed, isAuto = false) {
            target = PickTarget.Seed
        }
        SlotRowFor(style, PaletteSlot.PRIMARY, R.string.paleta_slot_primario, palette.primary, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.SECONDARY, R.string.paleta_slot_secundario, palette.secondary, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.TERTIARY, R.string.paleta_slot_terciario, palette.tertiary, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.BACKGROUND, R.string.paleta_slot_fondo, palette.background, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.SURFACE, R.string.paleta_slot_superficies, palette.surfaceContainer, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.NAV_BAR, R.string.paleta_slot_barra, palette.navBar, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.WIDGET_BG, R.string.paleta_slot_widget_fondo, palette.widgetBackground, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.WIDGET_TEXT, R.string.paleta_slot_widget_texto, palette.widgetText, slots) { target = PickTarget.Slot(it) }
        SlotRowFor(style, PaletteSlot.WIDGET_BUTTON, R.string.paleta_slot_widget_boton, palette.widgetButton, slots) { target = PickTarget.Slot(it) }
        // Mismo candado que "Personalizado" en Apariencia > Color de letra
        SlotRowFor(style, PaletteSlot.LYRICS_TEXT, R.string.paleta_slot_letra, palette.onBackground, slots) {
            if (unlockedIds.contains("lyrics_custom")) target = PickTarget.Slot(it)
            else showLockedFeatureToast("lyrics_custom")
        }

        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = { applyPalette(repo, cfg, PaletteConfig(PaletteMode.CUSTOM, "", PaletteConfig.DEFAULT_SEED, PaletteSlots())) },
            modifier = Modifier.align(Alignment.End)
        ) { Text(stringResource(R.string.paleta_restablecer), fontWeight = FontWeight.Bold, color = style.trailingColor) }
    }

    when (val t = target) {
        null -> Unit
        is PickTarget.Seed -> PaletteColorPickerDialog(
            title = stringResource(R.string.paleta_slot_semilla),
            initial = config.seed,
            allowAlpha = false,
            onAuto = null,
            onConfirm = { c ->
                applyPalette(repo, cfg, config.copy(seed = ColorMath.opaque(c), presetId = ""))
                target = null
            },
            onDismiss = { target = null }
        )
        is PickTarget.Slot -> {
            val title = stringResource(slotLabelRes(t.slot))
            PaletteColorPickerDialog(
                title = title,
                initial = slots[t.slot] ?: resolvedFor(palette, t.slot),
                // Solo las tarjetas y la barra inferior admiten transparencia; el resto se usa siempre opaco
                allowAlpha = t.slot.allowsAlpha(),
                onAuto = {
                    applyPalette(repo, cfg, config.copy(slots = config.slots.with(editingDark, t.slot, null), presetId = ""))
                    target = null
                },
                onConfirm = { c ->
                    val value = if (t.slot.allowsAlpha()) c else ColorMath.opaque(c)
                    applyPalette(repo, cfg, config.copy(slots = config.slots.with(editingDark, t.slot, value), presetId = ""))
                    target = null
                },
                onDismiss = { target = null }
            )
        }
    }
}

private fun slotLabelRes(slot: PaletteSlot): Int = when (slot) {
    PaletteSlot.PRIMARY -> R.string.paleta_slot_primario
    PaletteSlot.SECONDARY -> R.string.paleta_slot_secundario
    PaletteSlot.TERTIARY -> R.string.paleta_slot_terciario
    PaletteSlot.BACKGROUND -> R.string.paleta_slot_fondo
    PaletteSlot.SURFACE -> R.string.paleta_slot_superficies
    PaletteSlot.NAV_BAR -> R.string.paleta_slot_barra
    PaletteSlot.WIDGET_BG -> R.string.paleta_slot_widget_fondo
    PaletteSlot.WIDGET_TEXT -> R.string.paleta_slot_widget_texto
    PaletteSlot.WIDGET_BUTTON -> R.string.paleta_slot_widget_boton
    PaletteSlot.LYRICS_TEXT -> R.string.paleta_slot_letra
}

/** Ranuras que admiten opacidad propia (la barra inferior la multiplica por su difuminado). */
private fun PaletteSlot.allowsAlpha(): Boolean = this == PaletteSlot.SURFACE || this == PaletteSlot.NAV_BAR

private fun resolvedFor(p: ResolvedPalette, slot: PaletteSlot): Int = when (slot) {
    PaletteSlot.PRIMARY -> p.primary
    PaletteSlot.SECONDARY -> p.secondary
    PaletteSlot.TERTIARY -> p.tertiary
    PaletteSlot.BACKGROUND -> p.background
    PaletteSlot.SURFACE -> p.surfaceContainer
    PaletteSlot.NAV_BAR -> p.navBar
    PaletteSlot.WIDGET_BG -> p.widgetBackground
    PaletteSlot.WIDGET_TEXT -> p.widgetText
    PaletteSlot.WIDGET_BUTTON -> p.widgetButton
    PaletteSlot.LYRICS_TEXT -> p.onBackground
}

@Composable
private fun SlotRowFor(
    style: SettingsStyle,
    slot: PaletteSlot,
    labelRes: Int,
    resolved: Int,
    slots: Map<PaletteSlot, Int>,
    onPick: (PaletteSlot) -> Unit
) {
    val own = slots[slot]
    SlotRow(
        style = style,
        label = stringResource(labelRes),
        color = own ?: resolved,
        isAuto = own == null,
        onClick = { onPick(slot) }
    )
}

@Composable
private fun SlotRow(
    style: SettingsStyle,
    label: String,
    color: Int,
    isAuto: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ColorDot(color, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, color = style.highEmphasis)
            Text(
                if (isAuto) stringResource(R.string.paleta_automatico) else formatColorHex(color),
                fontSize = 12.sp,
                color = style.mediumEmphasis
            )
        }
    }
}

/**
 * Vista previa en vivo: se envuelve en un MaterialTheme propio con la paleta que se está editando, así los
 * Card/Button/píldoras son los componentes reales de Material 3 con esos colores. La barra de abajo imita
 * la barra de vidrio: fondo de colores desenfocado + color de la barra al mismo 78% de opacidad que la real.
 */
@Composable
private fun PalettePreview(p: ResolvedPalette, style: SettingsStyle, widgetOpacity: Float) {
    val scheme = remember(p) { p.toColorScheme() }
    val outerTypography = MaterialTheme.typography
    val outerShapes = MaterialTheme.shapes
    Text(
        stringResource(R.string.paleta_preview_titulo),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = style.mediumEmphasis
    )
    Spacer(Modifier.height(6.dp))
    MaterialTheme(colorScheme = scheme, typography = outerTypography, shapes = outerShapes) {
        val shape = RoundedCornerShape(20.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(scheme.background)
                .border(1.dp, scheme.outlineVariant, shape)
        ) {
            Column(Modifier.padding(14.dp)) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.paleta_preview_tarjeta),
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface
                        )
                        Text("MusicFlame", fontSize = 12.sp, color = scheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {}) { Text(stringResource(R.string.paleta_preview_boton)) }
                    FilledTonalButton(onClick = {}) { Text(stringResource(R.string.paleta_preview_boton)) }
                    Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                        Text(
                            stringResource(R.string.paleta_preview_pildora),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            color = scheme.onSecondaryContainer
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.paleta_preview_barra),
                    fontSize = 11.sp,
                    color = scheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clip(RoundedCornerShape(30.dp))
                ) {
                    // Lo que hay "detrás" de la barra, desenfocado
                    Row(
                        Modifier.matchParentSize().blur(14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(p.primary, p.tertiary, p.secondary, p.primary, p.tertiary).forEach {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(it)))
                        }
                    }
                    // Mismo tinte que GlassNavBar / MotionNavBar sin imagen de fondo (alpha 0.78)
                    val tint = Color(p.navBar)
                    Box(Modifier.matchParentSize().background(tint.copy(alpha = tint.alpha * 0.78f)))
                    Row(
                        Modifier.matchParentSize().padding(horizontal = 22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(4) { i ->
                            Box(
                                Modifier
                                    .size(if (i == 0) 34.dp else 22.dp)
                                    .clip(CircleShape)
                                    .background(if (i == 0) scheme.primary else scheme.onSurface.copy(alpha = 0.35f))
                            )
                        }
                    }
                }

                // Widget de inicio: mismo fondo (80% del drawable x opacidad de Ajustes), texto y botones que el real
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.paleta_preview_widget),
                    fontSize = 11.sp,
                    color = scheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(6.dp))
                val widgetText = Color(p.widgetText)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(p.widgetBackground).copy(alpha = (0.8f * widgetOpacity).coerceIn(0f, 1f)))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(widgetText.copy(alpha = 0.25f)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MusicFlame", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = widgetText)
                        Text(stringResource(R.string.widget_select_song), fontSize = 11.sp, color = widgetText.copy(alpha = 0.9f), maxLines = 1)
                    }
                    listOf("\u25B6", "\u23ED").forEach { glyph ->
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Color(p.widgetButton)),
                            contentAlignment = Alignment.Center
                        ) { Text(glyph, fontSize = 14.sp, color = Color(p.widgetOnButton)) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
//  Selector de color tipo Canva: círculo cromático + brillo + opacidad + hex/RGB/HSV
// ---------------------------------------------------------------------------------------------

@Composable
internal fun PaletteColorPickerDialog(
    title: String,
    initial: Int,
    allowAlpha: Boolean,
    onAuto: (() -> Unit)?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val hsv0 = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(hsv0[0]) }
    var sat by remember { mutableFloatStateOf(hsv0[1]) }
    var value by remember { mutableFloatStateOf(hsv0[2]) }
    var alpha by remember { mutableFloatStateOf(ColorMath.alpha(initial) / 255f) }
    var hexText by remember { mutableStateOf(formatColorHex(initial)) }
    var hexError by remember { mutableStateOf(false) }

    fun current(): Int {
        val rgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
        return ColorMath.withAlpha(rgb, if (allowAlpha) (alpha * 255f).roundToInt() else 255)
    }

    fun syncHexFromPicker() {
        hexText = formatColorHex(current())
        hexError = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.paleta_picker_titulo) + ": " + title, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ColorWheel(
                    hue = hue, sat = sat, value = value,
                    onChange = { h, sv -> hue = h; sat = sv; syncHexFromPicker() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.paleta_picker_brillo), fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                GradientBar(
                    fraction = value,
                    colors = listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, 1f)))),
                    onChange = { value = it; syncHexFromPicker() }
                )
                if (allowAlpha) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.paleta_picker_opacidad), fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    val opaqueNow = Color(ColorMath.opaque(current()))
                    GradientBar(
                        fraction = alpha,
                        colors = listOf(opaqueNow.copy(alpha = 0f), opaqueNow),
                        onChange = { alpha = it; syncHexFromPicker() },
                        checker = true
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { text ->
                        hexText = text
                        val parsed = parseColorOrNull(text)
                        if (parsed == null) {
                            hexError = true
                        } else {
                            hexError = false
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(parsed, hsv)
                            hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                            if (allowAlpha) alpha = ColorMath.alpha(parsed) / 255f
                        }
                    },
                    label = { Text(stringResource(R.string.settings_hex_rrggbb_o_rgba_r_g_b_a)) },
                    isError = hexError,
                    supportingText = if (hexError) {
                        { Text(stringResource(R.string.paleta_picker_hex_invalido)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                // Todos los datos del color, editables: RGB y HSV
                val rgbNow = current()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("R" to 16, "G" to 8, "B" to 0).forEach { (name, shift) ->
                        NumberField(name, (rgbNow shr shift) and 0xFF, 255, Modifier.weight(1f)) { n ->
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV((current() and (0xFF shl shift).inv()) or (n shl shift), hsv)
                            hue = hsv[0]; sat = hsv[1]; value = hsv[2]; syncHexFromPicker()
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumberField("H°", hue.roundToInt(), 360, Modifier.weight(1f)) { hue = it.toFloat(); syncHexFromPicker() }
                    NumberField("S%", (sat * 100).roundToInt(), 100, Modifier.weight(1f)) { sat = it / 100f; syncHexFromPicker() }
                    NumberField("V%", (value * 100).roundToInt(), 100, Modifier.weight(1f)) { value = it / 100f; syncHexFromPicker() }
                }
                Spacer(Modifier.height(8.dp))
                // Antes -> después
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ColorDot(initial, 32.dp)
                    Text("→")
                    ColorDot(current(), 32.dp)
                    Spacer(Modifier.weight(1f))
                    if (onAuto != null) {
                        TextButton(onClick = onAuto) { Text(stringResource(R.string.paleta_automatico)) }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(current()) }, enabled = !hexError) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.Bold) }
        }
    )
}

/** Campo numérico que se actualiza solo cuando el color cambia desde el círculo o las barras. */
@Composable
private fun NumberField(label: String, value: Int, max: Int, modifier: Modifier, onValue: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw.filter { it.isDigit() }.take(3)
            text.toIntOrNull()?.let { onValue(it.coerceAtMost(max)) }
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier
    )
}

@Composable
private fun GradientBar(
    fraction: Float,
    colors: List<Color>,
    onChange: (Float) -> Unit,
    checker: Boolean = false
) {
    var barWidth by remember { mutableIntStateOf(0) }
    val latestOnChange by rememberUpdatedState(onChange)
    fun report(x: Float) {
        if (barWidth == 0) return
        latestOnChange((x / barWidth).coerceIn(0f, 1f))
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .onSizeChanged { barWidth = it.width }
            .pointerInput(Unit) { detectTapGestures { report(it.x) } }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    report(change.position.x)
                }
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            if (checker) {
                // Fondo de cuadritos para que se note la transparencia
                val cell = 7.dp.toPx()
                var row = 0
                var y = 0f
                while (y < size.height) {
                    var x = if (row % 2 == 0) 0f else cell
                    while (x < size.width) {
                        drawRect(Color(0xFFBDBDBD), Offset(x, y), androidx.compose.ui.geometry.Size(cell, cell))
                        x += cell * 2
                    }
                    y += cell
                    row++
                }
            }
            drawRect(Brush.horizontalGradient(colors))
            val cx = fraction.coerceIn(0f, 1f) * size.width
            val center = Offset(cx.coerceIn(14.dp.toPx(), size.width - 14.dp.toPx()), size.height / 2f)
            drawCircle(Color.Black.copy(alpha = 0.35f), 12.dp.toPx(), center, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, 11.dp.toPx(), center, style = Stroke(3.dp.toPx()))
        }
    }
}