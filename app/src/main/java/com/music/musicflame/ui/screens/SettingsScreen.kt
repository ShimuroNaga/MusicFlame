package com.music.musicflame.ui.screens

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.BugReport
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.music.musicflame.audio.EqPresets
import com.music.musicflame.R
import com.music.musicflame.data.AppIconManager
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.data.LicenseRepository
import com.music.musicflame.together.SupabaseSalas
import com.music.musicflame.data.DeviceInfoProvider
import com.music.musicflame.ui.theme.LocalAppTextColor
import com.music.musicflame.widget.MusicFlameWidgetProvider

@Composable
fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    colors: androidx.compose.material3.SliderColors = SliderDefaults.colors()
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        colors = colors,
        modifier = modifier
            .graphicsLayer {
                rotationZ = -90f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(-placeable.width, 0)
                }
            }
    )
}

/** Diálogos abiertos de Ajustes. */
private class SettingsViewModel : ViewModel() {
    val showDurationFilterDialog = mutableStateOf(false)
    val showAudioFormatsDialog = mutableStateOf(false)
    val showSleepTimerDialog = mutableStateOf(false)
    val showThemeDialog = mutableStateOf(false)
    val showEqualizerDialog = mutableStateOf(false)
    val showProEqualizerDialog = mutableStateOf(false)
    val showAnomalyScanDialog = mutableStateOf(false)
    val showEqualizerStyleDialog = mutableStateOf(false)
    val showFontDialog = mutableStateOf(false)
    val showFontSizeDialog = mutableStateOf(false)
    val showLanguageDialog = mutableStateOf(false)
    val showTextColorDialog = mutableStateOf(false)
    val showEqualizerColorDialog = mutableStateOf(false)
    val showMomentsColorDialog = mutableStateOf(false)
    val showFullPlayerBgDialog = mutableStateOf(false)
    val showAppBgDialog = mutableStateOf(false)
    val showTogetherColorDialog = mutableStateOf(false)
    val showTogetherTextColorDialog = mutableStateOf(false)
    val showLyricsColorDialog = mutableStateOf(false)
    val showNowPlayingColorDialog = mutableStateOf(false)
    val showAlbumArtShapeDialog = mutableStateOf(false)
    val showCoverEditor = mutableStateOf(false)

    var supaUsage by mutableStateOf<SupabaseSalas.Usage?>(null)
    var supaLoading by mutableStateOf(false)
    var supaError by mutableStateOf<String?>(null)

    fun refreshSupaUsage() {
        if (supaLoading) return
        supaLoading = true
        supaError = null
        viewModelScope.launch {
            try {
                supaUsage = SupabaseSalas.usage()
            } catch (t: Throwable) { com.music.musicflame.data.AppLog.caught(t)
                supaError = t.message ?: t.javaClass.simpleName
            } finally {
                supaLoading = false
            }
        }
    }

    suspend fun exportConfig(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(com.music.musicflame.data.ConfigExportRepository.exportToJson(context).toByteArray())
        }
    }

    /** Devuelve cuántos ajustes se aplicaron. */
    suspend fun importConfig(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
        com.music.musicflame.data.ConfigExportRepository.importFromJson(context, text)
    }
}

/** Valores de Ajustes que la pantalla lee y modifica. */
private class SettingsPrefs(
    context: Context,
    settingsRepo: SettingsRepository,
    composeResources: android.content.res.Resources,
    initialSection: String?,
) {
    val appLanguagePref = mutableStateOf(com.music.musicflame.data.LanguageManager.current(context))
    val fullPlayerBgModePref = mutableStateOf(settingsRepo.getFullPlayerBgMode())
    val fullPlayerBgIsGifPref = mutableStateOf(settingsRepo.isFullPlayerBgGif())

    val durationMin = mutableStateOf(settingsRepo.getDurationFilterMin().toString())
    val durationMax = mutableStateOf(settingsRepo.getDurationFilterMax().let { if (it == Int.MAX_VALUE) "" else it.toString() })
    val filterMode = mutableStateOf(settingsRepo.getDurationFilterMode())

    val appTheme = mutableStateOf(settingsRepo.getAppTheme())
    val amoledMode = mutableStateOf(settingsRepo.isAmoledModeEnabled())
    val useRoundCorners = mutableStateOf(settingsRepo.getUseRoundCorners())
    val albumGridColumns = mutableStateOf(settingsRepo.getAlbumGridColumns())
    val equalizerBarCount = mutableStateOf(settingsRepo.getEqualizerBarCount())
    // Estilo visual del ecualizador gráfico (catálogo de personalizaciones
    // estéticas, punto 4): barras clásicas, doble espejado, ondas de agua,
    // círculo pulsante, partículas, barras finas o VU meter retro.
    val equalizerStyle = mutableStateOf(settingsRepo.getEqualizerStyle())
    // Tipo de letra global (catálogo, ideas de fuentes): aplica a TODA la
    // app (ver MusicFlameTheme). Roboto y otras 5 son gratis, 5 son de pago.
    val appFontPref = mutableStateOf(com.music.musicflame.ui.theme.AppFont.fromId(settingsRepo.getAppFont()))
    val appFontSizePref = mutableStateOf(settingsRepo.getAppFontSizeSp())
    // Color propio del ecualizador gráfico (catálogo, punto 1): "Adaptativo"
    // (default, blanco/negro según fondo, sin cambios de comportamiento) o
    // "Personalizado" (equalizerCustomColorHexPref). Mismo patrón que
    // appTextColorPref/customTextColorHex de más abajo.
    val equalizerColorModePref = mutableStateOf(settingsRepo.getEqualizerColorMode())
    val equalizerCustomColorHexPref = mutableStateOf(settingsRepo.getEqualizerCustomColorHex())
    // Color de las franjas de Momentos (barra de progreso del reproductor completo).
    val momentsColorModePref = mutableStateOf(settingsRepo.getMomentsColorMode())
    val momentsCustomColorHexPref = mutableStateOf(settingsRepo.getMomentsCustomColorHex())
    // Color de acento de la pantalla "En compañía".
    val togetherColorModePref = mutableStateOf(settingsRepo.getTogetherColorMode())
    val togetherCustomColorHexPref = mutableStateOf(settingsRepo.getTogetherCustomColorHex())
    // Color de TEXTO de "En compañía" (encabezado, botones, chat).
    val togetherTextColorModePref = mutableStateOf(settingsRepo.getTogetherTextColorMode())
    val togetherTextCustomColorHexPref = mutableStateOf(settingsRepo.getTogetherTextCustomColorHex())
    // Color propio del texto de la letra sincronizada (catálogo, punto 2):
    // "Blanco", "Negro" o "Personalizado" (lyricsCustomColorHexPref). Mismo
    // patrón que equalizerColorModePref/equalizerCustomColorHexPref de arriba;
    // se resuelve con resolveLyricsTextColor() en LyricsView/FullScreenPlayer.
    val lyricsColorModePref = mutableStateOf(settingsRepo.getLyricsTextColorMode())
    val lyricsCustomColorHexPref = mutableStateOf(settingsRepo.getLyricsCustomColorHex())
    // Color único del "Now Playing" indicator (catálogo, punto 3): "Adaptativo"
    // (default, blanco/negro según el fondo, sin cambios de comportamiento) o
    // "Personalizado" (nowPlayingCustomColorHexPref). Mismo patrón que
    // equalizerColorModePref/equalizerCustomColorHexPref de arriba; se resuelve
    // globalmente en MusicFlameTheme vía LocalNowPlayingIndicatorColor.
    val nowPlayingColorModePref = mutableStateOf(settingsRepo.getNowPlayingColorMode())
    val nowPlayingCustomColorHexPref = mutableStateOf(settingsRepo.getNowPlayingCustomColorHex())

    // --- NAVEGACIÓN POR SUB-PÁGINAS: null = muestra las cards de categorías, si no, muestra solo esa sección ---
    // initialSection permite abrir una sección directamente desde GlassSettingsSidebar.
    val activeSection = mutableStateOf<String?>(initialSection)
    val albumArtShapePref = mutableStateOf(settingsRepo.getAlbumArtShape())
    // --- Editor de diseños de carátula (Forma de la carátula > "+ Crear diseño") ---
    val coverDesigns = mutableStateOf(settingsRepo.getCoverDesigns())
    val activeCoverDesignId = mutableStateOf(settingsRepo.getActiveCoverDesignId())
    // Selección provisional del diálogo de forma (se aplica con "Guardar"). Viven aquí,
    // y no dentro del diálogo, para que el editor pueda dejar marcado el diseño recién guardado.
    val shapeDialogShape = mutableStateOf(albumArtShapePref.value)
    val shapeDialogDesignId = mutableStateOf<String?>(null)
    val editingCoverDesign = mutableStateOf<com.music.musicflame.data.CoverDesign?>(null)
    val coverDesignToDelete = mutableStateOf<com.music.musicflame.data.CoverDesign?>(null)
    val iconPickerExpanded = mutableStateOf(false)
    val selectedAppIcon = mutableStateOf(settingsRepo.getSelectedAppIcon())
    val appIconOptions = run {
        listOf(
            Triple("default", "MusicFlame", R.mipmap.ic_launcher_musicflameupgrade),
            Triple("classic", composeResources.getString(R.string.settings_original_version_anterior), R.mipmap.ic_launcher),
            Triple("cookies", "Cookies N Cream", R.mipmap.ic_launcher_cookies),
            Triple("remix", "RemixFlame", R.mipmap.ic_launcher_remixflame),
            Triple("musicpika", "MusicPika", R.mipmap.ic_launcher_musicpika),
            Triple("musicbear", "BearFlame", R.mipmap.ic_launcher_musicbear),
            Triple("stoneflame", "StoneFlame", R.mipmap.ic_launcher_stoneflame)
        )
    }

    // Estado de la sección "Pagos (opcional)" — se declara aquí (contexto @Composable
    // de la función) en vez de dentro del bloque `if` de la LazyColumn, porque el
    // lambda de contenido de LazyColumn es un LazyListScope normal, no @Composable,
    // así que remember{} no puede invocarse ahí directamente salvo dentro de item{}.
    //
    // CAMBIO DE ARQUITECTURA (venta por ítem separado, ya NO todo-o-nada): ahora
    // el usuario puede terminar con VARIAS license keys guardadas (una por cada
    // producto que compró en Ko-fi), por eso el estado es una lista
    // (savedLicenses) en vez de una sola key/status/productName como antes.
    val licenseRepo = LicenseRepository(context)
    val restoreEmailState = mutableStateOf("")
    val purchasedState = mutableStateOf(licenseRepo.recognizedProducts())
    val isRestoringState = mutableStateOf(false)
    val errorMessageState = mutableStateOf<String?>(null)
    val playInBackground = mutableStateOf(settingsRepo.getPlayInBackground())
    val pauseOnDisconnect = mutableStateOf(settingsRepo.getPauseOnDisconnect())
    val volumeNormalizationEnabled = mutableStateOf(settingsRepo.getVolumeNormalizationEnabled())
    val eqPresetSelected = mutableStateOf(settingsRepo.getEqPresetSelected())
    // Igual que en el wizard de bienvenida: "Negro" y "Blanco" se fusionaron en una sola
    // opción "Adaptativo", porque MusicFlameTheme siempre auto-corrige el texto contra la
    // luminancia real del fondo (nunca deja el texto invisible). Si lo guardado es un
    // preset legado ("Negro"/"Blanco" de instalaciones previas), se muestra como
    // "Adaptativo"; "Personalizado" y "Arcoíris" se respetan tal cual.
    val appTextColorPref = run {
        mutableStateOf(
            settingsRepo.getAppTextColor().let { stored ->
                if (stored == "Personalizado" || stored == com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW) stored
                else "Adaptativo"
            }
        )
    }
    val customTextColorHex = mutableStateOf(settingsRepo.getCustomTextColorHex())

    val backgroundImageUri = mutableStateOf(settingsRepo.getBackgroundImageUri())
    val playerGifUri = mutableStateOf(settingsRepo.getPlayerGifUri())

    val backgroundBrightness = mutableStateOf(settingsRepo.getBackgroundBrightness())
    val widgetBackgroundOpacity = mutableStateOf(settingsRepo.getWidgetBackgroundOpacity())

    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val isIgnoringBatteryState = mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    // --- Guardar etiquetas/carátula reales en el archivo (RealTagWriter) ---
    val realTagWritingEnabledState = mutableStateOf(settingsRepo.isRealTagWritingEnabled())
    val avatarRefreshKeyState = mutableIntStateOf(0)


    val slidersValues = List(5) { index -> mutableStateOf(settingsRepo.getEqBand(index)) }
    val bassBoost = mutableStateOf(settingsRepo.getBassBoost())
    val virtualizer = mutableStateOf(settingsRepo.getVirtualizer())
    val eqVolume = mutableStateOf(settingsRepo.getEqVolume())
}

private fun showLockedFeatureToast(context: Context, composeResources: android.content.res.Resources, catalogId: String) {
    val url = LicenseRepository.checkoutUrlFor(catalogId)
    if (url == null) {
        Toast.makeText(context, composeResources.getString(R.string.settings_locked_toast), Toast.LENGTH_SHORT).show()
        return
    }
    val product = LicenseRepository.productFor(catalogId)
    Toast.makeText(
        context,
        composeResources.getString(
            R.string.kofi_opening_pack,
            product?.displayName(context) ?: "",
            product?.let { LicenseRepository.productPriceMxn(it) } ?: 0
        ),
        Toast.LENGTH_SHORT
    ).show()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        Toast.makeText(context, composeResources.getString(R.string.settings_locked_toast), Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onBackgroundImageChanged: () -> Unit = {},
    onRoundCornersChanged: (Boolean) -> Unit = {},
    onAlbumGridColumnsChanged: (Int) -> Unit = {},
    onAlbumArtShapeChanged: (com.music.musicflame.AlbumArtShapeType) -> Unit = {},
    onCoverDesignChanged: (com.music.musicflame.data.CoverDesign?) -> Unit = {},
    hasBackgroundImage: Boolean = false,
    isUserSignedIn: Boolean = false,
    userName: String? = null,
    userPhotoUrl: String? = null,
    onSignInClick: () -> Unit = { /* Lógica de inicio de sesión por defecto */ },
    onProfileClick: () -> Unit = { /* Lógica de perfil por defecto */ },
    onSignOut: () -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onRefreshUserProfile: () -> Unit = { /* Lógica opcional para re-sincronizar la sesión */ },
    isDriveLinked: Boolean = false,
    onLinkDriveClick: () -> Unit = { /* Lógica para pedir el scope de Google Drive */ },
    onCheckForUpdates: () -> Unit,
    onOpenWrapped: () -> Unit = {},
    onRestartOnboarding: () -> Unit = {},
    onTestSplash: () -> Unit = {},
    playerManager: com.music.musicflame.data.MusicPlayerManager,
    /** Sección a abrir directamente al entrar (usado desde GlassSettingsSidebar). null = menú principal. */
    initialSection: String? = null
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val vm = viewModel { SettingsViewModel() }
    val context = LocalContext.current
    val settingsRepo = remember { SettingsRepository(context) }
    val p = remember { SettingsPrefs(context, settingsRepo, composeResources, initialSection) }
    val activeSection = p.activeSection
    val licenseRepo = p.licenseRepo

    SettingsScreenEffects(vm, p)
    val paymentsScope = rememberCoroutineScope()
    val hasAnyBackground = p.backgroundImageUri.value != null || p.playerGifUri.value != null
    val settingsStyle = rememberSettingsStyle(hasAnyBackground)
    val highEmphasis = settingsStyle.highEmphasis

    var isRefreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    val (onExport, onImport) = rememberConfigBackupActions(vm, refreshScope)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                // Degradado en el borde superior: evita la línea oscura bajo la barra superior.
                if (hasAnyBackground) androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background.copy(alpha = 0f),
                        MaterialTheme.colorScheme.background.copy(alpha = 0.80f)
                    ),
                    startY = 0f,
                    endY = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
                ) else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.background)
            )
    ) {
        CompositionLocalProvider(LocalContentColor provides highEmphasis) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    p.avatarRefreshKeyState.intValue++ // fuerza a Coil a re-descargar el ícono en vez de usar el cache
                    onRefreshUserProfile() // aquí el caller puede re-sincronizar nombre/foto reales
                    refreshScope.launch {
                        delay(800)
                        isRefreshing = false
                    }
                },
                state = pullState,
                modifier = Modifier.fillMaxSize(),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullState,
                        isRefreshing = isRefreshing,
                        color = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (activeSection.value == null) {
                        settingsMainMenu(settingsStyle, activeSection, licenseRepo.isRealOwnerAccount(), vm)
                    }

                    // --- ENCABEZADO DE REGRESO cuando hay una sub-página activa ---
                    if (activeSection.value != null) {
                        item {
                            SettingsScreenSeccion4(activeSection, p.backgroundImageUri, p.playerGifUri)
                        }
                    }

                    // COPIA DE SEGURIDAD (exportar/importar configuración)
                    if (activeSection.value == "Copia de seguridad") {
                        settingsCopySecuritySection(style = settingsStyle, onExport = onExport, onImport = onImport)
                    }

                    // CUENTA
                    if (activeSection.value == "Cuenta") {
                        settingsAccountSection(
                            style = settingsStyle,
                            isUserSignedIn = isUserSignedIn,
                            userName = userName,
                            userPhotoUrl = userPhotoUrl,
                            onSignInClick = onSignInClick,
                            onProfileClick = onProfileClick,
                            onSignOut = onSignOut,
                            onDeleteAccount = onDeleteAccount,
                            isDriveLinked = isDriveLinked,
                            onLinkDriveClick = onLinkDriveClick,
                            context = context,
                            avatarRefreshKeyState = p.avatarRefreshKeyState,
                            webClientId = com.music.musicflame.data.WEB_CLIENT_ID
                        )
                    }

                    settingsAppearanceRoute(
                        settingsStyle, context, composeResources, settingsRepo, vm, p, p.appIconOptions,
                        onRoundCornersChanged, onAlbumGridColumnsChanged
                    )
                    settingsSongsRoute(settingsStyle, context, settingsRepo, vm, p, playerManager)
                    if (activeSection.value == "Especificaciones") {
                        settingsEspecificacionesSection(
                            style = settingsStyle,
                            onCheckForUpdates = onCheckForUpdates,
                            context = context,
                            onOpenWrapped = onOpenWrapped,
                            onRestartOnboarding = onRestartOnboarding,
                            onTestSplash = onTestSplash
                        )
                    }

                    settingsOtherSections(settingsStyle, context, settingsRepo, p, paymentsScope, paymentsSectionLocked = false)
                }
            }
        }

        SettingsGeneralDialogs(
            settingsRepo, vm, p, settingsStyle, refreshScope, playerManager,
            onAlbumArtShapeChanged, onCoverDesignChanged
        )
        SettingsColorAndBackgroundDialogs(settingsRepo, vm, p, settingsStyle, refreshScope, onBackgroundImageChanged)
        SettingsToolDialogs(settingsRepo, vm, p, playerManager)
    }
}

/** Efectos de la pantalla: registro de sección, botón volver y refrescos. */
@Composable
private fun SettingsScreenEffects(vm: SettingsViewModel, p: SettingsPrefs) {
    val context = LocalContext.current
    val activeSection = p.activeSection
    val licenseRepo = p.licenseRepo

    // Para Ajustes > Logs: en qué sección de Ajustes se está (ver ScreenTracker).
    LaunchedEffect(activeSection.value) { com.music.musicflame.data.ScreenTracker.setSection(activeSection.value) }
    DisposableEffect(Unit) { onDispose { com.music.musicflame.data.ScreenTracker.setSection(null) } }
    // En una sub-sección, "volver" regresa al menú de Ajustes en vez de salir.
    BackHandler(enabled = activeSection.value != null) {
        activeSection.value = null
    }

    LaunchedEffect(Unit) {
        com.music.musicflame.data.ProStatusHolder.refresh(context)
    }
    LaunchedEffect(Unit) {
        if (licenseRepo.isRealOwnerAccount()) vm.refreshSupaUsage()
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                p.isIgnoringBatteryState.value = p.powerManager.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

@Composable
private fun rememberSettingsStyle(hasAnyBackground: Boolean): SettingsStyle {
    val highEmphasis = LocalAppTextColor.current
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    val trailingColor = MaterialTheme.colorScheme.primary

    val listItemColors = ListItemDefaults.colors(
        containerColor = Color.Transparent,
        headlineColor = highEmphasis,
        supportingColor = mediumEmphasis,
        trailingIconColor = trailingColor
    )

    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (hasAnyBackground) 0.5f else 1f)
    val groupColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (hasAnyBackground) 0.92f else 1f)
    return SettingsStyle(highEmphasis, mediumEmphasis, trailingColor, listItemColors, dividerColor, groupColor, hasAnyBackground)
}

/** Devuelve las acciones de exportar e importar la configuración. */
@Composable
private fun rememberConfigBackupActions(
    vm: SettingsViewModel,
    refreshScope: kotlinx.coroutines.CoroutineScope,
): Pair<() -> Unit, () -> Unit> {
    val context = LocalContext.current
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    // --- EXPORTAR / IMPORTAR CONFIGURACIÓN (copia de seguridad entre dispositivos) ---
    val exportConfigLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let {
            refreshScope.launch {
                try {
                    vm.exportConfig(context, it)
                    Toast.makeText(context, composeResources.getString(R.string.settings_configuracion_exportada), Toast.LENGTH_SHORT).show()
                } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                    Toast.makeText(context, composeResources.getString(R.string.settings_no_se_pudo_exportar_1_s, e.message), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importConfigLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            refreshScope.launch {
                try {
                    val applied = vm.importConfig(context, it)
                    Toast.makeText(context, composeResources.getString(R.string.settings_se_aplicaron_1_s_ajustes_reinicia, applied), Toast.LENGTH_LONG).show()
                } catch (e: IllegalArgumentException) { com.music.musicflame.data.AppLog.caught(e);
                    Toast.makeText(context, e.message ?: composeResources.getString(R.string.settings_archivo_invalido), Toast.LENGTH_LONG).show()
                } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                    Toast.makeText(context, composeResources.getString(R.string.settings_no_se_pudo_importar_1_s, e.message), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val onExport: () -> Unit = { exportConfigLauncher.launch("musicflame_config.json") }
    val onImport: () -> Unit = { importConfigLauncher.launch("application/json") }
    return onExport to onImport
}

private fun LazyListScope.settingsMainMenu(
    settingsStyle: SettingsStyle,
    activeSection: androidx.compose.runtime.MutableState<String?>,
    showProjectTools: Boolean,
    vm: SettingsViewModel,
) {
    item {
        // Categorías agrupadas; cada una con su color distintivo (Material You).
        val categoryGroups = listOf(
            stringResource(R.string.settings_group_personalization) to listOf(
                "Apariencia" to stringResource(R.string.settings_fondo_colores_caratula_icono),
                "Lyrics" to stringResource(R.string.settings_velocidad_animacion_y_color_de_la),
                "Hogar de Shimuro" to stringResource(R.string.settings_tu_mascota_interactiva)
            ),
            stringResource(R.string.settings_group_playback) to listOf(
                "Canciones" to stringResource(R.string.settings_manejo_de_canciones_y_reproduccion),
                "IA" to stringResource(R.string.settings_ai_section_sub),
            ),
            stringResource(R.string.settings_group_account_data) to listOf(
                "Cuenta" to stringResource(R.string.settings_cuenta_de_google_y_sesion),
                "Copia de seguridad" to stringResource(R.string.settings_exportar_importar_tu_configuracion)
            ),
            stringResource(R.string.settings_group_support) to listOf(
                "Pagos (opcional)" to stringResource(R.string.settings_licencia_de_apoyo_y_donacion_opcio)
            ),
            stringResource(R.string.settings_group_about) to listOf(
                "Especificaciones" to stringResource(R.string.settings_version_comunidad),
                "Aviso de Uso" to stringResource(R.string.settings_redistribucion_promocion_y_termino),
                "Licencias de terceros" to stringResource(R.string.settings_third_party_licenses_sub),
                "Logs" to stringResource(R.string.settings_logs_sub)
            )
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            categoryGroups.forEach { (groupTitle, entries) ->
                SettingsSectionHeader(settingsStyle, groupTitle)
                entries.forEach { (catKey, subtitle) ->
                    SettingsCategoryCard(
                        style = settingsStyle,
                        title = settingsSectionTitle(catKey),
                        subtitle = subtitle,
                        icon = settingsSectionIcon(catKey),
                        accent = settingsAccentFor(catKey),
                        onClick = { activeSection.value = catKey }
                    )
                }
            }
        }
    }

    // Herramienta del proyecto (solo dueño): almacenamiento de Supabase, al final de la lista.
    if (showProjectTools) {
        item { SettingsSectionHeader(settingsStyle, stringResource(R.string.settings_group_project)) }
        item { SettingsSupabaseCard(vm) }
    }
}

@Composable
private fun SettingsSupabaseCard(vm: SettingsViewModel) {
    val supaUsage = vm.supaUsage
    val supaLoading = vm.supaLoading
    val supaError = vm.supaError
    val refreshSupaUsage: () -> Unit = { vm.refreshSupaUsage() }
    val highEmphasis = LocalAppTextColor.current
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
Card(
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
) {
    Column(modifier = Modifier.padding(16.dp)) {
        val usage = supaUsage
        val pct = ((usage?.fraction ?: 0f) * 100).toInt()
        SettingsScreenSeccion2(supaUsage)
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.LinearProgressIndicator(
            progress = { usage?.fraction ?: 0f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            // Rojo cuando ya se usó el 80% o más.
            color = if (pct >= 80) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (usage == null) stringResource(R.string.settings_calculando) else stringResource(R.string.settings_1_s_de_1_gb, SupabaseSalas.formatSize(usage.usedBytes)),
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                color = highEmphasis
            )
            TextButton(onClick = refreshSupaUsage, enabled = !supaLoading) {
                Text(if (supaLoading) "..." else stringResource(R.string.settings_actualizar))
            }
        }
        SettingsScreenSeccion3(supaUsage)
        Text(
            stringResource(R.string.settings_solo_cuenta_lo_que_hay_en_el_bucke),
            fontSize = 11.sp,
            color = mediumEmphasis
        )
        supaError?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
    }
}
}

private fun LazyListScope.settingsAppearanceRoute(
    style: SettingsStyle,
    context: Context,
    composeResources: android.content.res.Resources,
    settingsRepo: SettingsRepository,
    vm: SettingsViewModel,
    p: SettingsPrefs,
    appIconOptions: List<Triple<String, String, Int>>,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
) {
    val appLanguagePref = p.appLanguagePref
    val fullPlayerBgModePref = p.fullPlayerBgModePref
    val fullPlayerBgIsGifPref = p.fullPlayerBgIsGifPref
    val appTheme = p.appTheme
    val amoledMode = p.amoledMode
    val useRoundCorners = p.useRoundCorners
    val albumGridColumns = p.albumGridColumns
    val equalizerBarCount = p.equalizerBarCount
    val equalizerStyle = p.equalizerStyle
    val appFontPref = p.appFontPref
    val appFontSizePref = p.appFontSizePref
    val equalizerColorModePref = p.equalizerColorModePref
    val equalizerCustomColorHexPref = p.equalizerCustomColorHexPref
    val momentsColorModePref = p.momentsColorModePref
    val momentsCustomColorHexPref = p.momentsCustomColorHexPref
    val togetherColorModePref = p.togetherColorModePref
    val togetherCustomColorHexPref = p.togetherCustomColorHexPref
    val togetherTextColorModePref = p.togetherTextColorModePref
    val togetherTextCustomColorHexPref = p.togetherTextCustomColorHexPref
    val lyricsColorModePref = p.lyricsColorModePref
    val lyricsCustomColorHexPref = p.lyricsCustomColorHexPref
    val nowPlayingColorModePref = p.nowPlayingColorModePref
    val nowPlayingCustomColorHexPref = p.nowPlayingCustomColorHexPref
    val activeSection = p.activeSection
    val albumArtShapePref = p.albumArtShapePref
    val coverDesigns = p.coverDesigns
    val activeCoverDesignId = p.activeCoverDesignId
    val shapeDialogShape = p.shapeDialogShape
    val shapeDialogDesignId = p.shapeDialogDesignId
    val iconPickerExpanded = p.iconPickerExpanded
    val selectedAppIcon = p.selectedAppIcon
    val appTextColorPref = p.appTextColorPref
    val widgetBackgroundOpacity = p.widgetBackgroundOpacity
    val showAlbumArtShapeDialog = vm.showAlbumArtShapeDialog
    val showAppBgDialog = vm.showAppBgDialog
    val showEqualizerColorDialog = vm.showEqualizerColorDialog
    val showEqualizerStyleDialog = vm.showEqualizerStyleDialog
    val showFontDialog = vm.showFontDialog
    val showFontSizeDialog = vm.showFontSizeDialog
    val showFullPlayerBgDialog = vm.showFullPlayerBgDialog
    val showLanguageDialog = vm.showLanguageDialog
    val showLyricsColorDialog = vm.showLyricsColorDialog
    val showMomentsColorDialog = vm.showMomentsColorDialog
    val showNowPlayingColorDialog = vm.showNowPlayingColorDialog
    val showTextColorDialog = vm.showTextColorDialog
    val showThemeDialog = vm.showThemeDialog
    val showTogetherColorDialog = vm.showTogetherColorDialog
    val showTogetherTextColorDialog = vm.showTogetherTextColorDialog
    val isBgPresent = p.backgroundImageUri.value != null
    val isGifPresent = p.playerGifUri.value != null
    val unlockedIds = com.music.musicflame.data.ProStatusHolder.unlockedIds
    if (activeSection.value == "Apariencia") {
        settingsAppearanceSection(
            style = style,
            onRoundCornersChanged = onRoundCornersChanged,
            onAlbumGridColumnsChanged = onAlbumGridColumnsChanged,
            context = context,
            settingsRepo = settingsRepo,
            showThemeDialog = showThemeDialog,
            showEqualizerStyleDialog = showEqualizerStyleDialog,
            showFontDialog = showFontDialog,
            showFontSizeDialog = showFontSizeDialog,
            showLanguageDialog = showLanguageDialog,
            appLanguagePref = appLanguagePref,
            showTextColorDialog = showTextColorDialog,
            showEqualizerColorDialog = showEqualizerColorDialog,
            showMomentsColorDialog = showMomentsColorDialog,
            showFullPlayerBgDialog = showFullPlayerBgDialog,
            showAppBgDialog = showAppBgDialog,
            fullPlayerBgModePref = fullPlayerBgModePref,
            fullPlayerBgIsGifPref = fullPlayerBgIsGifPref,
            showTogetherColorDialog = showTogetherColorDialog,
            showTogetherTextColorDialog = showTogetherTextColorDialog,
            showNowPlayingColorDialog = showNowPlayingColorDialog,
            showLyricsColorDialog = showLyricsColorDialog,
            lyricsColorModePref = lyricsColorModePref,
            lyricsCustomColorHexPref = lyricsCustomColorHexPref,
            unlockedIds = unlockedIds,
            showLockedFeatureToast = { id -> showLockedFeatureToast(context, composeResources, id) },
            appTheme = appTheme,
            amoledMode = amoledMode,
            useRoundCorners = useRoundCorners,
            albumGridColumns = albumGridColumns,
            equalizerBarCount = equalizerBarCount,
            equalizerStyle = equalizerStyle,
            appFontPref = appFontPref,
            appFontSizePref = appFontSizePref,
            equalizerColorModePref = equalizerColorModePref,
            equalizerCustomColorHexPref = equalizerCustomColorHexPref,
            momentsColorModePref = momentsColorModePref,
            momentsCustomColorHexPref = momentsCustomColorHexPref,
            togetherColorModePref = togetherColorModePref,
            togetherCustomColorHexPref = togetherCustomColorHexPref,
            togetherTextColorModePref = togetherTextColorModePref,
            togetherTextCustomColorHexPref = togetherTextCustomColorHexPref,
            nowPlayingColorModePref = nowPlayingColorModePref,
            nowPlayingCustomColorHexPref = nowPlayingCustomColorHexPref,
            albumArtShapePref = albumArtShapePref,
            showAlbumArtShapeDialog = showAlbumArtShapeDialog,
            coverDesigns = coverDesigns,
            activeCoverDesignId = activeCoverDesignId,
            shapeDialogShape = shapeDialogShape,
            shapeDialogDesignId = shapeDialogDesignId,
            iconPickerExpanded = iconPickerExpanded,
            selectedAppIcon = selectedAppIcon,
            appIconOptions = appIconOptions,
            appTextColorPref = appTextColorPref,
            widgetBackgroundOpacity = widgetBackgroundOpacity,
            isBgPresent = isBgPresent,
            isGifPresent = isGifPresent
        )
    }
    if (activeSection.value == "Apariencia") {
        settingsFloatingPlayerSection(style = style, settingsRepo = settingsRepo)
    }
}

private fun LazyListScope.settingsSongsRoute(
    settingsStyle: SettingsStyle,
    context: Context,
    settingsRepo: SettingsRepository,
    vm: SettingsViewModel,
    p: SettingsPrefs,
    playerManager: com.music.musicflame.data.MusicPlayerManager,
) {
    val activeSection = p.activeSection
    val playInBackground = p.playInBackground
    val pauseOnDisconnect = p.pauseOnDisconnect
    val volumeNormalizationEnabled = p.volumeNormalizationEnabled
    val eqPresetSelected = p.eqPresetSelected
    val isIgnoringBatteryState = p.isIgnoringBatteryState
    val realTagWritingEnabledState = p.realTagWritingEnabledState
    val showAnomalyScanDialog = vm.showAnomalyScanDialog
    val showAudioFormatsDialog = vm.showAudioFormatsDialog
    val showDurationFilterDialog = vm.showDurationFilterDialog
    val showEqualizerDialog = vm.showEqualizerDialog
    val showProEqualizerDialog = vm.showProEqualizerDialog
    val showSleepTimerDialog = vm.showSleepTimerDialog

    if (activeSection.value == "Canciones") {
        settingsSongsSection(
            style = settingsStyle,
            playerManager = playerManager,
            context = context,
            settingsRepo = settingsRepo,
            showDurationFilterDialog = showDurationFilterDialog,
            showAudioFormatsDialog = showAudioFormatsDialog,
            showSleepTimerDialog = showSleepTimerDialog,
            showEqualizerDialog = showEqualizerDialog,
            showProEqualizerDialog = showProEqualizerDialog,
            showAnomalyScanDialog = showAnomalyScanDialog,
            playInBackground = playInBackground,
            pauseOnDisconnect = pauseOnDisconnect,
            volumeNormalizationEnabled = volumeNormalizationEnabled,
            eqPresetSelected = eqPresetSelected,
            isIgnoringBatteryState = isIgnoringBatteryState,
            realTagWritingEnabledState = realTagWritingEnabledState
        )
    }
}

private fun LazyListScope.settingsOtherSections(
    settingsStyle: SettingsStyle,
    context: Context,
    settingsRepo: SettingsRepository,
    p: SettingsPrefs,
    paymentsScope: kotlinx.coroutines.CoroutineScope,
    paymentsSectionLocked: Boolean,
) {
    val activeSection = p.activeSection
    val licenseRepo = p.licenseRepo
    val restoreEmailState = p.restoreEmailState
    val purchasedState = p.purchasedState
    val isRestoringState = p.isRestoringState
    val errorMessageState = p.errorMessageState
    val unlockedIds = com.music.musicflame.data.ProStatusHolder.unlockedIds

    // LYRICS
    if (activeSection.value == "Lyrics") {
        settingsLyricsSection(
            context = context,
            settingsRepo = settingsRepo
        )
    }

    // PAGOS (OPCIONAL) — Licencia de apoyo vía Ko-fi
    // CAMBIO DE ARQUITECTURA (venta por ítem separado, ya NO todo-o-nada):
    // cada ítem (o grupo chico de 2, agrupados solo por precio mínimo de
    // Ko-fi) es un producto propio con su propia license key. El
    // usuario puede comprar solo lo que le interesa, o "TODO" de una vez.
    // Puede terminar con VARIAS keys guardadas — ver savedLicenses arriba.
    if (activeSection.value == "Pagos (opcional)") {
        settingsPaymentsSection(
            style = settingsStyle,
            context = context,
            licenseRepo = licenseRepo,
            restoreEmailState = restoreEmailState,
            purchasedState = purchasedState,
            isRestoringState = isRestoringState,
            errorMessageState = errorMessageState,
            paymentsScope = paymentsScope,
            paymentsSectionLocked = paymentsSectionLocked,
            unlockedIds = unlockedIds
        )
    }


    // AVISO DE USO
    if (activeSection.value == "Aviso de Uso") {
        settingsAvisoDeUsoSection()
    }

    // LICENCIAS DE TERCEROS
    if (activeSection.value == "Licencias de terceros") {
        settingsLicenseSection(settingsStyle)
    }

    // LOGS: errores (incluso ocultos), bloqueos y batería
    if (activeSection.value == "Logs") {
        settingsLogsSection(settingsStyle)
    }

    // IA (chat): API key, nombre, burbujas y fondo
    if (activeSection.value == "IA") {
        settingsAiSection(settingsStyle)
    }

    // HOGAR DE SHIMURO
    if (activeSection.value == "Hogar de Shimuro") {
        settingsHomeShimuroSection(settingsStyle)
    }
}

@Composable
private fun SettingsGeneralDialogs(
    settingsRepo: SettingsRepository,
    vm: SettingsViewModel,
    p: SettingsPrefs,
    settingsStyle: SettingsStyle,
    refreshScope: kotlinx.coroutines.CoroutineScope,
    playerManager: com.music.musicflame.data.MusicPlayerManager,
    onAlbumArtShapeChanged: (com.music.musicflame.AlbumArtShapeType) -> Unit,
    onCoverDesignChanged: (com.music.musicflame.data.CoverDesign?) -> Unit,
) {
    val context = LocalContext.current
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val appLanguagePref = p.appLanguagePref
    val durationMin = p.durationMin
    val durationMax = p.durationMax
    val filterMode = p.filterMode
    val appTheme = p.appTheme
    val equalizerStyle = p.equalizerStyle
    val appFontPref = p.appFontPref
    val appFontSizePref = p.appFontSizePref
    val albumArtShapePref = p.albumArtShapePref
    val coverDesigns = p.coverDesigns
    val activeCoverDesignId = p.activeCoverDesignId
    val shapeDialogShape = p.shapeDialogShape
    val shapeDialogDesignId = p.shapeDialogDesignId
    val editingCoverDesign = p.editingCoverDesign
    val coverDesignToDelete = p.coverDesignToDelete
    val showAlbumArtShapeDialog = vm.showAlbumArtShapeDialog
    val showAudioFormatsDialog = vm.showAudioFormatsDialog
    val showCoverEditor = vm.showCoverEditor
    val showEqualizerStyleDialog = vm.showEqualizerStyleDialog
    val showFontDialog = vm.showFontDialog
    val showFontSizeDialog = vm.showFontSizeDialog
    val showLanguageDialog = vm.showLanguageDialog
    val showSleepTimerDialog = vm.showSleepTimerDialog
    val showThemeDialog = vm.showThemeDialog
    val unlockedIds = com.music.musicflame.data.ProStatusHolder.unlockedIds

    // DIÁLOGOS ADICIONALES ORIGINALES

    SettingsScreenSeccion6(settingsRepo, vm, durationMin, durationMax, filterMode, refreshScope)
    SettingsAudioFormatsDialog(
        style = settingsStyle,
        context = context,
        settingsRepo = settingsRepo,
        showAudioFormatsDialog = showAudioFormatsDialog,
        refreshScope = refreshScope
    )

    SettingsSleepTimerDialog(
        playerManager = playerManager,
        showSleepTimerDialog = showSleepTimerDialog
    )

    SettingsThemeDialog(
        settingsRepo = settingsRepo,
        showThemeDialog = showThemeDialog,
        appTheme = appTheme
    )

    SettingsEqualizerStyleDialog(
        settingsRepo = settingsRepo,
        showEqualizerStyleDialog = showEqualizerStyleDialog,
        equalizerStyle = equalizerStyle,
        unlockedIds = unlockedIds,
        showLockedFeatureToast = { id -> showLockedFeatureToast(context, composeResources, id) }
    )

    SettingsFontDialog(
        settingsRepo = settingsRepo,
        showFontDialog = showFontDialog,
        appFontPref = appFontPref
    )

    SettingsFontSizeDialog(
        settingsRepo = settingsRepo,
        showFontSizeDialog = showFontSizeDialog,
        appFontPref = appFontPref,
        appFontSizePref = appFontSizePref
    )

    SettingsLanguageDialog(
        context = context,
        showLanguageDialog = showLanguageDialog,
        appLanguagePref = appLanguagePref
    )

    SettingsAlbumArtShapeDialog(
        onAlbumArtShapeChanged = onAlbumArtShapeChanged,
        onCoverDesignChanged = onCoverDesignChanged,
        context = context,
        settingsRepo = settingsRepo,
        albumArtShapePref = albumArtShapePref,
        showAlbumArtShapeDialog = showAlbumArtShapeDialog,
        coverDesigns = coverDesigns,
        activeCoverDesignId = activeCoverDesignId,
        shapeDialogShape = shapeDialogShape,
        shapeDialogDesignId = shapeDialogDesignId,
        showCoverEditor = showCoverEditor,
        editingCoverDesign = editingCoverDesign,
        coverDesignToDelete = coverDesignToDelete
    )

    // Editor de diseños (pantalla completa, con vista previa en vivo).
    SettingsCoverEditorDialog(
        onCoverDesignChanged = onCoverDesignChanged,
        playerManager = playerManager,
        context = context,
        settingsRepo = settingsRepo,
        albumArtShapePref = albumArtShapePref,
        coverDesigns = coverDesigns,
        activeCoverDesignId = activeCoverDesignId,
        shapeDialogShape = shapeDialogShape,
        shapeDialogDesignId = shapeDialogDesignId,
        showCoverEditor = showCoverEditor,
        editingCoverDesign = editingCoverDesign
    )

    // Confirmación antes de borrar un diseño.
    SettingsCoverDesignDeleteDialog(
        onAlbumArtShapeChanged = onAlbumArtShapeChanged,
        onCoverDesignChanged = onCoverDesignChanged,
        context = context,
        settingsRepo = settingsRepo,
        albumArtShapePref = albumArtShapePref,
        coverDesigns = coverDesigns,
        activeCoverDesignId = activeCoverDesignId,
        shapeDialogShape = shapeDialogShape,
        shapeDialogDesignId = shapeDialogDesignId,
        coverDesignToDelete = coverDesignToDelete
    )
}

@Composable
private fun SettingsColorAndBackgroundDialogs(
    settingsRepo: SettingsRepository,
    vm: SettingsViewModel,
    p: SettingsPrefs,
    settingsStyle: SettingsStyle,
    refreshScope: kotlinx.coroutines.CoroutineScope,
    onBackgroundImageChanged: () -> Unit,
) {
    val context = LocalContext.current
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val fullPlayerBgModePref = p.fullPlayerBgModePref
    val fullPlayerBgIsGifPref = p.fullPlayerBgIsGifPref
    val equalizerColorModePref = p.equalizerColorModePref
    val equalizerCustomColorHexPref = p.equalizerCustomColorHexPref
    val momentsColorModePref = p.momentsColorModePref
    val momentsCustomColorHexPref = p.momentsCustomColorHexPref
    val togetherColorModePref = p.togetherColorModePref
    val togetherCustomColorHexPref = p.togetherCustomColorHexPref
    val togetherTextColorModePref = p.togetherTextColorModePref
    val togetherTextCustomColorHexPref = p.togetherTextCustomColorHexPref
    val lyricsColorModePref = p.lyricsColorModePref
    val lyricsCustomColorHexPref = p.lyricsCustomColorHexPref
    val nowPlayingColorModePref = p.nowPlayingColorModePref
    val nowPlayingCustomColorHexPref = p.nowPlayingCustomColorHexPref
    val appTextColorPref = p.appTextColorPref
    val customTextColorHex = p.customTextColorHex
    val backgroundImageUri = p.backgroundImageUri
    val playerGifUri = p.playerGifUri
    val backgroundBrightness = p.backgroundBrightness
    val showAppBgDialog = vm.showAppBgDialog
    val showEqualizerColorDialog = vm.showEqualizerColorDialog
    val showFullPlayerBgDialog = vm.showFullPlayerBgDialog
    val showLyricsColorDialog = vm.showLyricsColorDialog
    val showMomentsColorDialog = vm.showMomentsColorDialog
    val showNowPlayingColorDialog = vm.showNowPlayingColorDialog
    val showTextColorDialog = vm.showTextColorDialog
    val showTogetherColorDialog = vm.showTogetherColorDialog
    val showTogetherTextColorDialog = vm.showTogetherTextColorDialog
    val unlockedIds = com.music.musicflame.data.ProStatusHolder.unlockedIds

    SettingsTextColorDialog(
        style = settingsStyle,
        settingsRepo = settingsRepo,
        showTextColorDialog = showTextColorDialog,
        unlockedIds = unlockedIds,
        showLockedFeatureToast = { id -> showLockedFeatureToast(context, composeResources, id) },
        appTextColorPref = appTextColorPref,
        customTextColorHex = customTextColorHex
    )

    SettingsEqualizerColorDialog(
        style = settingsStyle,
        settingsRepo = settingsRepo,
        showEqualizerColorDialog = showEqualizerColorDialog,
        equalizerColorModePref = equalizerColorModePref,
        equalizerCustomColorHexPref = equalizerCustomColorHexPref,
        unlockedIds = unlockedIds,
        showLockedFeatureToast = { id -> showLockedFeatureToast(context, composeResources, id) }
    )

    SettingsFullPlayerBgDialog(
        style = settingsStyle,
        context = context,
        settingsRepo = settingsRepo,
        showFullPlayerBgDialog = showFullPlayerBgDialog,
        fullPlayerBgModePref = fullPlayerBgModePref,
        fullPlayerBgIsGifPref = fullPlayerBgIsGifPref,
        refreshScope = refreshScope
    )

    SettingsAppBgDialog(
        style = settingsStyle,
        onBackgroundImageChanged = onBackgroundImageChanged,
        context = context,
        settingsRepo = settingsRepo,
        showAppBgDialog = showAppBgDialog,
        backgroundImageUri = backgroundImageUri,
        playerGifUri = playerGifUri,
        backgroundBrightness = backgroundBrightness
    )

    SettingsMomentsColorDialog(
        style = settingsStyle,
        settingsRepo = settingsRepo,
        showMomentsColorDialog = showMomentsColorDialog,
        momentsColorModePref = momentsColorModePref,
        momentsCustomColorHexPref = momentsCustomColorHexPref
    )

    SettingsTogetherColorDialog(
        style = settingsStyle,
        settingsRepo = settingsRepo,
        showTogetherColorDialog = showTogetherColorDialog,
        togetherColorModePref = togetherColorModePref,
        togetherCustomColorHexPref = togetherCustomColorHexPref
    )

    SettingsTogetherTextColorDialog(
        style = settingsStyle,
        settingsRepo = settingsRepo,
        showTogetherTextColorDialog = showTogetherTextColorDialog,
        togetherTextColorModePref = togetherTextColorModePref,
        togetherTextCustomColorHexPref = togetherTextCustomColorHexPref
    )

    SettingsLyricsColorDialog(
        style = settingsStyle,
        settingsRepo = settingsRepo,
        showLyricsColorDialog = showLyricsColorDialog,
        lyricsColorModePref = lyricsColorModePref,
        lyricsCustomColorHexPref = lyricsCustomColorHexPref,
        unlockedIds = unlockedIds,
        showLockedFeatureToast = { id -> showLockedFeatureToast(context, composeResources, id) }
    )

    SettingsNowPlayingColorDialog(
        style = settingsStyle,
        settingsRepo = settingsRepo,
        showNowPlayingColorDialog = showNowPlayingColorDialog,
        nowPlayingColorModePref = nowPlayingColorModePref,
        nowPlayingCustomColorHexPref = nowPlayingCustomColorHexPref,
        unlockedIds = unlockedIds,
        showLockedFeatureToast = { id -> showLockedFeatureToast(context, composeResources, id) }
    )
}

@Composable
private fun SettingsToolDialogs(
    settingsRepo: SettingsRepository,
    vm: SettingsViewModel,
    p: SettingsPrefs,
    playerManager: com.music.musicflame.data.MusicPlayerManager,
) {
    val eqPresetSelected = p.eqPresetSelected
    val slidersValues = p.slidersValues
    val bassBoost = p.bassBoost
    val virtualizer = p.virtualizer
    val eqVolume = p.eqVolume
    val showAnomalyScanDialog = vm.showAnomalyScanDialog
    val showProEqualizerDialog = vm.showProEqualizerDialog

    SettingsAnomalyScanDialog(
        playerManager = playerManager,
        settingsRepo = settingsRepo,
        showAnomalyScanDialog = showAnomalyScanDialog
    )

    SettingsProEqualizerDialog(
        showProEqualizerDialog = showProEqualizerDialog
    )

    SettingsScreenSeccion5(settingsRepo, vm, eqPresetSelected, slidersValues, bassBoost, virtualizer, eqVolume)
}

@Composable
private fun SettingsScreenSeccion6(
    settingsRepo: SettingsRepository,
    vm: SettingsViewModel,
    durationMin: androidx.compose.runtime.MutableState<String>,
    durationMax: androidx.compose.runtime.MutableState<String>,
    filterMode: androidx.compose.runtime.MutableState<String>,
    refreshScope: kotlinx.coroutines.CoroutineScope,
) {
    val context = LocalContext.current
    val showDurationFilterDialog = vm.showDurationFilterDialog
    SettingsDurationFilterDialog(
        context = context,
        settingsRepo = settingsRepo,
        showDurationFilterDialog = showDurationFilterDialog,
        durationMin = durationMin,
        durationMax = durationMax,
        filterMode = filterMode,
        refreshScope = refreshScope
    )

}

@Composable
private fun SettingsScreenSeccion5(
    settingsRepo: SettingsRepository,
    vm: SettingsViewModel,
    eqPresetSelected: androidx.compose.runtime.MutableState<String>,
    slidersValues: List<androidx.compose.runtime.MutableState<Float>>,
    bassBoost: androidx.compose.runtime.MutableState<Float>,
    virtualizer: androidx.compose.runtime.MutableState<Float>,
    eqVolume: androidx.compose.runtime.MutableState<Float>,
) {
    val context = LocalContext.current
    val sharedPrefs = remember { com.music.musicflame.data.SettingsStore.get(context) }
    val showEqualizerDialog = vm.showEqualizerDialog
    SettingsEqualizerDialog(
        context = context,
        settingsRepo = settingsRepo,
        sharedPrefs = sharedPrefs,
        showEqualizerDialog = showEqualizerDialog,
        eqPresetSelected = eqPresetSelected,
        slidersValues = slidersValues,
        bassBoost = bassBoost,
        virtualizer = virtualizer,
        eqVolume = eqVolume
    )
}

@Composable
private fun SettingsScreenSeccion4(
    activeSection: androidx.compose.runtime.MutableState<String?>,
    backgroundImageUri: androidx.compose.runtime.MutableState<String?>,
    playerGifUri: androidx.compose.runtime.MutableState<String?>,
) {
    val isBgPresent = backgroundImageUri.value != null
    val isGifPresent = playerGifUri.value != null
    val hasAnyBackground = isBgPresent || isGifPresent
    // Encabezado con el mismo color distintivo que la tarjeta de la categoría.
    val sectionKey = activeSection.value ?: ""
    val accent = settingsAccentFor(sectionKey)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = accent.container.copy(alpha = if (hasAnyBackground) 0.92f else 1f)
    ) {
        SettingsScreenSeccion1(activeSection)
    }
}

@Composable
private fun SettingsScreenSeccion3(
    supaUsage: SupabaseSalas.Usage?,
) {
    val usage = supaUsage
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    if (usage != null) {
        Text(
            stringResource(R.string.settings_te_quedan_1_s_2_s_archivo_s_en_sal, SupabaseSalas.formatSize(usage.remainingBytes), usage.files),
            fontSize = 12.sp,
            color = mediumEmphasis
        )
    }
}

@Composable
private fun SettingsScreenSeccion2(
    supaUsage: SupabaseSalas.Usage?,
) {
    val highEmphasis = LocalAppTextColor.current
    val usage = supaUsage
    val pct = ((usage?.fraction ?: 0f) * 100).toInt()
    val mediumEmphasis = LocalAppTextColor.current.copy(alpha = 0.7f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.settings_almacenamiento_supabase), fontWeight = FontWeight.Black, fontSize = 16.sp, color = highEmphasis)
        Text(if (usage == null) "—" else "$pct%", fontSize = 14.sp, color = mediumEmphasis)
    }
}

@Composable
private fun SettingsScreenSeccion1(
    activeSection: androidx.compose.runtime.MutableState<String?>,
) {
    val sectionKey = activeSection.value ?: ""
    val accent = settingsAccentFor(sectionKey)
    Row(
        modifier = Modifier
            .clickable { activeSection.value = null }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.settings_volver),
            tint = accent.onContainer
        )
        Spacer(Modifier.width(12.dp))
        SettingsIconBadge(settingsSectionIcon(sectionKey), accent)
        Spacer(Modifier.width(12.dp))
        Text(
            settingsSectionTitle(sectionKey),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = accent.onContainer
        )
    }
}

@Composable
internal fun DeviceInfoCard(
    highEmphasis: Color,
    mediumEmphasis: Color,
    trailingColor: Color
) {
    val context = LocalContext.current
    val deviceInfo = remember { DeviceInfoProvider.get(context) }
    var batteryExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            // Encabezado: fabricante + modelo + hardware
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.PhoneAndroid,
                    contentDescription = null,
                    tint = trailingColor,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "${deviceInfo.manufacturer} ${deviceInfo.model}".trim(),
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = highEmphasis
                    )
                    if (deviceInfo.hardware.isNotBlank()) {
                        Text(
                            deviceInfo.model + " (" + deviceInfo.hardware + ")",
                            fontSize = 13.sp,
                            color = mediumEmphasis
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Versión de Android
            val androidTitle = if (deviceInfo.codename.isNotBlank())
                "Android ${deviceInfo.androidRelease} (${deviceInfo.codename})"
            else
                "Android ${deviceInfo.androidRelease}"
            Text(androidTitle, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = trailingColor)
            val patchLine = if (deviceInfo.securityPatch.isNotBlank())
                "API ${deviceInfo.apiLevel} • Patch: ${deviceInfo.securityPatch}"
            else
                "API ${deviceInfo.apiLevel}"
            Text(patchLine, fontSize = 12.sp, color = mediumEmphasis)
            if (deviceInfo.buildDisplay.isNotBlank()) {
                Text("Build: ${deviceInfo.buildDisplay}", fontSize = 11.sp, color = mediumEmphasis.copy(alpha = 0.8f))
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(14.dp))

            // Almacenamiento y memoria
            Row(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Storage, null, tint = trailingColor, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(stringResource(R.string.settings_almacenamiento), fontSize = 12.sp, color = mediumEmphasis)
                        Text(
                            DeviceInfoProvider.bytesToGbLabel(deviceInfo.storageTotalBytes),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = highEmphasis
                        )
                    }
                }
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Memory, null, tint = trailingColor, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(stringResource(R.string.settings_memoria), fontSize = 12.sp, color = mediumEmphasis)
                        Text(
                            DeviceInfoProvider.bytesToGbLabel(deviceInfo.ramTotalBytes),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = highEmphasis
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(4.dp))

            // Batería, expandible con el detalle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { batteryExpanded = !batteryExpanded }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (deviceInfo.battery.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                    contentDescription = null,
                    tint = trailingColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "${deviceInfo.battery.percent}%",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = highEmphasis
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_bateria), fontSize = 14.sp, color = mediumEmphasis, modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (batteryExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = mediumEmphasis
                )
            }

            AnimatedVisibility(visible = batteryExpanded) {
                DeviceBatteryDetails(deviceInfo, mediumEmphasis, highEmphasis)
            }
        }
    }
}

@Composable
internal fun DeviceInfoDetailRow(label: String, value: String, mediumEmphasis: Color, highEmphasis: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = mediumEmphasis)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = highEmphasis)
    }
}

/**
 * Los modos de color (y tipos de animación) se GUARDAN con su nombre en español
 * ("Adaptativo", "Personalizado", "Blanco"...) para no romper lo que los
 * usuarios ya tienen guardado; esta función solo traduce lo que se MUESTRA.
 */
@Composable
internal fun settingsOptionLabel(option: String): String = when (option) {
    "Adaptativo" -> stringResource(R.string.option_adaptive)
    "Siguiendo al sistema" -> stringResource(R.string.settings_siguiendo_al_sistema)
    "Fondo blanco" -> stringResource(R.string.settings_fondo_blanco)
    "Fondo oscuro" -> stringResource(R.string.settings_fondo_oscuro)
    "Personalizado" -> stringResource(R.string.option_custom)
    "Blanco" -> stringResource(R.string.option_white)
    "Negro" -> stringResource(R.string.option_black)
    "Deslizar" -> stringResource(R.string.option_anim_slide)
    "Desvanecer" -> stringResource(R.string.option_anim_fade)
    "Rebote" -> stringResource(R.string.option_anim_bounce)
    com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> stringResource(R.string.option_rainbow)
    else -> option
}

/** Los presets se identifican por su nombre en español (se guardan así); esto traduce el nombre visible. */
@Composable
internal fun eqPresetLabel(preset: String): String = when (preset) {
    "Electronico" -> stringResource(R.string.eq_preset_electronic)
    "Refuerzo de graves" -> stringResource(R.string.eq_preset_bass_boost)
    "Refuerzo de agudos" -> stringResource(R.string.eq_preset_treble_boost)
    "Vocales" -> stringResource(R.string.eq_preset_vocals)
    "Customizar" -> stringResource(R.string.eq_preset_customize)
    else -> preset
}

/** Mismo criterio: las secciones de Ajustes se identifican por su nombre en español; esto traduce el título visible. */
@Composable
internal fun settingsSectionTitle(key: String): String = when (key) {
    "Hogar de Shimuro" -> stringResource(R.string.section_shimuro_home)
    "Cuenta" -> stringResource(R.string.section_account)
    "Apariencia" -> stringResource(R.string.section_appearance)
    "IA" -> stringResource(R.string.section_ai)
    "YouTube" -> stringResource(R.string.section_youtube)
    "Canciones" -> stringResource(R.string.section_songs)
    "Copia de seguridad" -> stringResource(R.string.section_backup)
    "Especificaciones" -> stringResource(R.string.section_specs)
    "Pagos (opcional)" -> stringResource(R.string.section_payments)
    "Aviso de Uso" -> stringResource(R.string.section_usage_notice)
    "Licencias de terceros" -> stringResource(R.string.section_third_party_licenses)
    "Logs" -> stringResource(R.string.section_logs)
    else -> key
}


@Composable
private fun DeviceBatteryDetails(deviceInfo: com.music.musicflame.data.DeviceInfo, mediumEmphasis: Color, highEmphasis: Color) {
    Column(modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)) {
        DeviceInfoDetailRow(stringResource(R.string.settings_estado), deviceInfo.battery.statusLabel, mediumEmphasis, highEmphasis)
        DeviceInfoDetailRow(stringResource(R.string.settings_salud), deviceInfo.battery.healthLabel, mediumEmphasis, highEmphasis)
        deviceInfo.battery.temperatureC?.let {
            DeviceInfoDetailRow(stringResource(R.string.settings_temperatura), "${it}°C", mediumEmphasis, highEmphasis)
        }
        deviceInfo.battery.voltageMv?.let {
            DeviceInfoDetailRow(stringResource(R.string.settings_voltaje), "${it} mV", mediumEmphasis, highEmphasis)
        }
        deviceInfo.battery.technology?.let {
            DeviceInfoDetailRow(stringResource(R.string.settings_tecnologia), it, mediumEmphasis, highEmphasis)
        }
        deviceInfo.battery.plugLabel?.let {
            DeviceInfoDetailRow(stringResource(R.string.settings_fuente_de_carga), it, mediumEmphasis, highEmphasis)
        }
    }
}
