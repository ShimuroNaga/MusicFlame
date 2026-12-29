package com.music.musicflame.ui.screens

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.music.musicflame.R
import com.music.musicflame.audio.EqPresets
import com.music.musicflame.data.AppIconManager
import com.music.musicflame.data.DeviceInfoProvider
import com.music.musicflame.data.LicenseRepository
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.together.SupabaseSalas
import com.music.musicflame.ui.theme.LocalAppTextColor
import com.music.musicflame.widget.MusicFlameWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sección "Apariencia" de Ajustes. Código movido tal cual desde SettingsScreen.kt (sin cambios de comportamiento). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun LazyListScope.settingsAppearanceSection(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    settingsAppearanceSectionGrupo1(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo2(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo3(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo4(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo5(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo6(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo7(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
}

private fun LazyListScope.settingsAppearanceSectionGrupo1(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    settingsAppearanceSectionGrupo1Parte1(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo1Parte2(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
}

private fun LazyListScope.settingsAppearanceSectionGrupo1Parte1(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item { SettingsSectionHeader(style, stringResource(R.string.settings_apariencia_grupo_fondos_tema)) }

    item {
        SettingsRow(style, SettingsRowPos.First) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_apariencia_de_la_aplicacion)) },
                supportingContent = { Text(stringResource(R.string.settings_tema_actual_1_s, settingsOptionLabel(appTheme.value))) },
                trailingContent = { TextButton(onClick = { showThemeDialog.value = true }) { Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor) } },
                colors = style.listItemColors
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            val destello = com.music.musicflame.ui.icons.IconStyle.isDestello(context)
            ListItem(
                headlineContent = { Text(stringResource(R.string.icon_style_title)) },
                supportingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to R.string.icon_style_classic, true to R.string.icon_style_destello).forEach { (value, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = destello == value,
                                onClick = { com.music.musicflame.ui.icons.IconStyle.setDestello(context, value) },
                                label = { Text(stringResource(label)) }
                            )
                        }
                    }
                },
                colors = style.listItemColors
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_modo_amoled_negro_puro)) },
                supportingContent = { Text(stringResource(R.string.settings_apaga_pixeles_para_ahorro_extremo)) },
                trailingContent = {
                    Switch(
                        checked = amoledMode.value,
                        onCheckedChange = { isChecked ->
                            amoledMode.value = isChecked
                            settingsRepo.saveAmoledMode(isChecked)
                        }
                    )
                },
                colors = style.listItemColors
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            // Fondo general de la app: mismo formato que "Fondo del reproductor".
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_fondo_de_la_app)) },
                supportingContent = {
                    Text(
                        when {
                            isGifPresent -> stringResource(R.string.settings_gif_propio_activado)
                            isBgPresent -> stringResource(R.string.settings_imagen_propia_activada)
                            else -> stringResource(R.string.settings_sin_fondo)
                        }
                    )
                },
                trailingContent = {
                    TextButton(onClick = { showAppBgDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showAppBgDialog.value = true }
            )
            SettingsDivider(style)
        }
    }

    item {
        settingsAppearanceSectionGrupo1Parte1Seccion1(style, settingsRepo, context, showFullPlayerBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref)
    }

}

@Composable
private fun settingsAppearanceSectionGrupo1Parte1Seccion1(
    style: SettingsStyle,
    settingsRepo: SettingsRepository,
    context: Context,
    showFullPlayerBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    SettingsRow(style, SettingsRowPos.Middle) {
        // Con el modo Blur activo no se permite poner una imagen de fondo (serían 2 fondos a la vez).
        val openPlayerBg: () -> Unit = {
            if (com.music.musicflame.ui.components.PlayerBackgroundModeHolder.state(settingsRepo).value ==
                com.music.musicflame.ui.components.PlayerBackgroundMode.BLUR
            ) {
                Toast.makeText(context, composeResources.getString(R.string.settings_blur_no_image), Toast.LENGTH_SHORT).show()
            } else {
                showFullPlayerBgDialog.value = true
            }
        }
        // NUEVO: fondo propio SOLO del reproductor expandido (no toca el fondo global).
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_fondo_del_reproductor)) },
            supportingContent = {
                Text(
                    if (fullPlayerBgModePref.value == "custom") {
                        if (fullPlayerBgIsGifPref.value) stringResource(R.string.settings_gif_propio_activado) else stringResource(R.string.settings_imagen_propia_activada)
                    } else {
                        stringResource(R.string.settings_sin_fondo)
                    }
                )
            },
            trailingContent = {
                TextButton(onClick = openPlayerBg) {
                    Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                }
            },
            colors = style.listItemColors,
            modifier = Modifier.clickable { openPlayerBg() }
        )
        SettingsDivider(style)
    }
}

private fun LazyListScope.settingsAppearanceSectionGrupo1Parte2(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            val playerBgModeState = com.music.musicflame.ui.components.PlayerBackgroundModeHolder.state(settingsRepo)
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_player_bg_mode)) },
                supportingContent = {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            com.music.musicflame.ui.components.PlayerBackgroundMode.CLASSIC to R.string.settings_player_bg_mode_classic,
                            com.music.musicflame.ui.components.PlayerBackgroundMode.BLUR to R.string.settings_player_bg_mode_blur
                        ).forEach { (option, labelRes) ->
                            androidx.compose.material3.FilterChip(
                                selected = playerBgModeState.value == option,
                                onClick = {
                                    playerBgModeState.value = option
                                    settingsRepo.savePlayerBackgroundMode(option)
                                },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }
                },
                colors = style.listItemColors
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Last) {
            val playerStyleState = com.music.musicflame.ui.screens.PlayerStyleHolder.state(settingsRepo)
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_player_style)) },
                supportingContent = {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            com.music.musicflame.ui.screens.PlayerStyle.CLASSIC to R.string.settings_player_style_classic,
                            com.music.musicflame.ui.screens.PlayerStyle.PULSO to R.string.settings_player_style_pulso,
                            com.music.musicflame.ui.screens.PlayerStyle.ACORDE to R.string.settings_player_style_acorde,
                            com.music.musicflame.ui.screens.PlayerStyle.FULL_COVER to R.string.settings_player_style_full_cover,
                            com.music.musicflame.ui.screens.PlayerStyle.RETRO to R.string.settings_player_style_retro,
                            com.music.musicflame.ui.screens.PlayerStyle.VINYL to R.string.settings_player_style_vinyl
                        ).forEach { (option, labelRes) ->
                            androidx.compose.material3.FilterChip(
                                selected = playerStyleState.value == option,
                                onClick = {
                                    playerStyleState.value = option
                                    settingsRepo.savePlayerStyle(option)
                                },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }
                },
                colors = style.listItemColors
            )
        }
    }

    // Colores de la app: Material You / Personalizado, presets y editor por elemento (ver SettingsPalette.kt)
    settingsPaletteSection(style, settingsRepo, unlockedIds, showLockedFeatureToast)

}

private fun LazyListScope.settingsAppearanceSectionGrupo2(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item { SettingsSectionHeader(style, stringResource(R.string.settings_apariencia_grupo_texto)) }

    item {
        SettingsRow(style, SettingsRowPos.First) {
            // NUEVO: tipo de letra global (catálogo, ideas de fuentes).
            // Se aplica a TODA la app, no solo al título de la canción.
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_tipo_de_letra)) },
                supportingContent = {
                    val language = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
                    if (appFontPref.value.isAvailableFor(language)) {
                        Text(appFontPref.value.displayName, fontFamily = appFontPref.value.fontFamily)
                    } else {
                        Text(stringResource(R.string.font_unavailable))
                    }
                },
                trailingContent = {
                    TextButton(onClick = { showFontDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showFontDialog.value = true }
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            // NUEVO: tamaño de letra global. Gratis (usabilidad, no
            // cosmético puro) — afecta a toda la app vía appTypographyFor().
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_tamano_de_letra)) },
                supportingContent = { Text("${appFontSizePref.value.toInt()} sp") },
                trailingContent = {
                    TextButton(onClick = { showFontSizeDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showFontSizeDialog.value = true }
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_color_de_texto)) },
                supportingContent = {
                    Text(
                        stringResource(R.string.settings_current_color, if (appTextColorPref.value == com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW) stringResource(R.string.settings_arcoiris_en_movimiento) else settingsOptionLabel(appTextColorPref.value))
                    )
                },
                trailingContent = { TextButton(onClick = { showTextColorDialog.value = true }) { Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor) } },
                colors = style.listItemColors
            )
            SettingsDivider(style)
        }
    }

    item {
        settingsAppearanceSectionGrupo2Seccion1(style, settingsRepo, lyricsColorModePref, lyricsCustomColorHexPref, showLyricsColorDialog)
    }

    item {
        SettingsRow(style, SettingsRowPos.Last) {
            // Idioma de la app (es / en / pt-BR / sistema). Ver LanguageManager.kt
            ListItem(
                headlineContent = { Text(stringResource(R.string.language_title)) },
                supportingContent = {
                    Text(com.music.musicflame.ui.components.appLanguageLabel(appLanguagePref.value))
                },
                trailingContent = {
                    TextButton(onClick = { showLanguageDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showLanguageDialog.value = true }
            )
        }
    }

}

@Composable
private fun settingsAppearanceSectionGrupo2Seccion1(
    style: SettingsStyle,
    settingsRepo: SettingsRepository,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    showLyricsColorDialog: MutableState<Boolean>,
) {
    SettingsRow(style, SettingsRowPos.Middle) {
        // Color del texto de la letra (antes en la sección Lyrics). También se usa en el widget.
        val paletteCfg = PaletteConfigHolder.state(settingsRepo).value
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val paletteColor = remember(paletteCfg, isDark) { settingsRepo.getLyricsPaletteColor(isDark) }
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_color_del_texto_de_la_letra)) },
            supportingContent = {
                Text(
                    if (paletteColor != null) {
                        stringResource(R.string.settings_personalizado_1_s, com.music.musicflame.ui.palette.formatColorHex(paletteColor))
                    } else when (lyricsColorModePref.value) {
                        "Personalizado" -> stringResource(R.string.settings_personalizado_1_s, lyricsCustomColorHexPref.value)
                        com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> stringResource(R.string.settings_arcoiris_en_movimiento)
                        "Adaptativo" -> stringResource(R.string.settings_adaptativo_segun_el_fondo)
                        else -> settingsOptionLabel(lyricsColorModePref.value)
                    }
                )
            },
            trailingContent = {
                TextButton(onClick = { showLyricsColorDialog.value = true }) {
                    Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                }
            },
            colors = style.listItemColors,
            modifier = Modifier.clickable { showLyricsColorDialog.value = true }
        )
        SettingsDivider(style)
    }
}

private fun LazyListScope.settingsAppearanceSectionGrupo3(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    settingsAppearanceSectionGrupo3Parte1(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
    settingsAppearanceSectionGrupo3Parte2(style, onRoundCornersChanged, onAlbumGridColumnsChanged, context, settingsRepo, showThemeDialog, showEqualizerStyleDialog, showFontDialog, showFontSizeDialog, showLanguageDialog, appLanguagePref, showTextColorDialog, showEqualizerColorDialog, showMomentsColorDialog, showFullPlayerBgDialog, showAppBgDialog, fullPlayerBgModePref, fullPlayerBgIsGifPref, showTogetherColorDialog, showTogetherTextColorDialog, showNowPlayingColorDialog, showLyricsColorDialog, lyricsColorModePref, lyricsCustomColorHexPref, unlockedIds, showLockedFeatureToast, appTheme, amoledMode, useRoundCorners, albumGridColumns, equalizerBarCount, equalizerStyle, appFontPref, appFontSizePref, equalizerColorModePref, equalizerCustomColorHexPref, momentsColorModePref, momentsCustomColorHexPref, togetherColorModePref, togetherCustomColorHexPref, togetherTextColorModePref, togetherTextCustomColorHexPref, nowPlayingColorModePref, nowPlayingCustomColorHexPref, albumArtShapePref, showAlbumArtShapeDialog, coverDesigns, activeCoverDesignId, shapeDialogShape, shapeDialogDesignId, iconPickerExpanded, selectedAppIcon, appIconOptions, appTextColorPref, widgetBackgroundOpacity, isBgPresent, isGifPresent)
}

private fun LazyListScope.settingsAppearanceSectionGrupo3Parte1(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item { SettingsSectionHeader(style, stringResource(R.string.settings_apariencia_grupo_reproductor)) }

    item {
        SettingsRow(style, SettingsRowPos.First) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_forma_de_la_caratula)) },
                supportingContent = {
                    Text(
                        stringResource(R.string.settings_current_shape, when (albumArtShapePref.value) {
                            com.music.musicflame.AlbumArtShapeType.SQUARE -> stringResource(R.string.settings_cuadrado)
                            com.music.musicflame.AlbumArtShapeType.CIRCLE -> stringResource(R.string.settings_circulo)
                            com.music.musicflame.AlbumArtShapeType.HEXAGON -> stringResource(R.string.settings_hexagono)
                            com.music.musicflame.AlbumArtShapeType.VINYL -> stringResource(R.string.settings_vinilo)
                            com.music.musicflame.AlbumArtShapeType.SQUIRCLE -> stringResource(R.string.settings_squircle)
                            com.music.musicflame.AlbumArtShapeType.CUSTOM ->
                                coverDesigns.value.firstOrNull { it.id == activeCoverDesignId.value }?.name ?: stringResource(R.string.option_custom)
                        })
                    )
                },
                trailingContent = { TextButton(onClick = {
                    // El diálogo arranca mostrando lo que está aplicado ahora mismo.
                    shapeDialogShape.value = albumArtShapePref.value
                    shapeDialogDesignId.value = activeCoverDesignId.value
                    showAlbumArtShapeDialog.value = true
                }) { Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor) } },
                colors = style.listItemColors
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            // NUEVO: color único del "Now Playing" indicator (catálogo,
            // punto 3). Mismo patrón de diálogo que "Color del
            // ecualizador": Adaptativo (blanco/negro según el fondo,
            // como hasta ahora) o Personalizado (presets + hex/RGBA).
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_color_del_now_playing)) },
                supportingContent = {
                    Text(
                        when (nowPlayingColorModePref.value) {
                            "Personalizado" -> stringResource(R.string.settings_personalizado_1_s, nowPlayingCustomColorHexPref.value)
                            com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> stringResource(R.string.settings_arcoiris_en_movimiento)
                            else -> stringResource(R.string.settings_adaptativo_segun_el_fondo)
                        }
                    )
                },
                trailingContent = {
                    TextButton(onClick = { showNowPlayingColorDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showNowPlayingColorDialog.value = true }
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            // NUEVO: selector de estilo visual del ecualizador gráfico
            // (barras clásicas, doble espejado, ondas de agua, círculo
            // pulsante, partículas, barras finas o VU meter retro).
            // Parte del catálogo de personalizaciones estéticas — por
            // ahora libre para probar (ver
            // SettingsRepository.EQUALIZER_STYLES_UNLOCKED_FOR_TESTING).
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_estilo_de_ecualizador_grafico)) },
                supportingContent = { Text(stringResource(equalizerStyle.value.displayNameRes)) },
                trailingContent = {
                    TextButton(onClick = { showEqualizerStyleDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showEqualizerStyleDialog.value = true }
            )
            SettingsDivider(style)
        }
    }

}

private fun LazyListScope.settingsAppearanceSectionGrupo3Parte2(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            // NUEVO: cantidad de barras del ecualizador gráfico animado que se
            // ve en el reproductor a pantalla completa. 6 = mínimo, 32 =
            // estándar (default), 64 = máximo.
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.settings_barras_del_ecualizador_grafico), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = style.trailingColor)
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = equalizerBarCount.value.toFloat(),
                    onValueChange = {
                        val count = it.toInt()
                        equalizerBarCount.value = count
                        settingsRepo.saveEqualizerBarCount(count)
                    },
                    valueRange = 6f..64f,
                    steps = 57, // un paso por cada valor entero entre 6 y 64
                    colors = SliderDefaults.colors(
                        thumbColor = style.trailingColor,
                        activeTrackColor = style.trailingColor
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.settings_6_minimo), fontSize = 12.sp, color = style.mediumEmphasis)
                    Text(stringResource(R.string.settings_1_s_barras, equalizerBarCount.value), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = style.trailingColor)
                    Text(stringResource(R.string.settings_64_maximo), fontSize = 12.sp, color = style.mediumEmphasis)
                }
                Text(
                    stringResource(R.string.settings_se_aplica_la_proxima_vez_que_abras),
                    fontSize = 11.sp,
                    color = style.mediumEmphasis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            SettingsDivider(style)
        }
    }

    item {
        settingsAppearanceSectionGrupo3Parte2Seccion1(style, equalizerColorModePref, equalizerCustomColorHexPref, showEqualizerColorDialog)
    }

    item {
        SettingsRow(style, SettingsRowPos.Last) {
            // NUEVO: color de las franjas de Momentos en la barra de progreso.
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_color_de_momentos)) },
                supportingContent = {
                    Text(
                        when (momentsColorModePref.value) {
                            "Personalizado" -> stringResource(R.string.settings_personalizado_1_s, momentsCustomColorHexPref.value)
                            com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> stringResource(R.string.settings_arcoiris_en_movimiento)
                            else -> stringResource(R.string.settings_adaptativo_color_del_tema)
                        }
                    )
                },
                trailingContent = {
                    TextButton(onClick = { showMomentsColorDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showMomentsColorDialog.value = true }
            )
        }
    }

}

@Composable
private fun settingsAppearanceSectionGrupo3Parte2Seccion1(
    style: SettingsStyle,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    showEqualizerColorDialog: MutableState<Boolean>,
) {
    SettingsRow(style, SettingsRowPos.Middle) {
        // NUEVO: color propio del ecualizador gráfico (catálogo,
        // punto 1). Ortogonal al estilo de arriba — aplica sea
        // cual sea el estilo elegido. Mismo patrón de diálogo
        // que "Color de texto" (presets + hex/RGBA manual).
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_color_del_ecualizador)) },
            supportingContent = {
                Text(
                    when (equalizerColorModePref.value) {
                        "Personalizado" -> stringResource(R.string.settings_personalizado_1_s, equalizerCustomColorHexPref.value)
                        com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> stringResource(R.string.settings_arcoiris_en_movimiento)
                        else -> stringResource(R.string.settings_adaptativo_segun_el_fondo)
                    }
                )
            },
            trailingContent = {
                TextButton(onClick = { showEqualizerColorDialog.value = true }) {
                    Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                }
            },
            colors = style.listItemColors,
            modifier = Modifier.clickable { showEqualizerColorDialog.value = true }
        )
        SettingsDivider(style)
    }
}

private fun LazyListScope.settingsAppearanceSectionGrupo4(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item { SettingsSectionHeader(style, stringResource(R.string.settings_apariencia_grupo_interfaz)) }

    item {
        SettingsRow(style, SettingsRowPos.First) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.settings_tamano_de_caratulas_de_albumes), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = style.trailingColor)
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = albumGridColumns.value.toFloat(),
                    onValueChange = {
                        val columns = it.toInt()
                        albumGridColumns.value = columns
                        settingsRepo.saveAlbumGridColumns(columns)
                        onAlbumGridColumnsChanged(columns)
                    },
                    valueRange = 2f..4f,
                    steps = 1, // dos pasos intermedios entre 2 y 4 -> valores posibles: 2, 3, 4
                    colors = SliderDefaults.colors(
                        thumbColor = style.trailingColor,
                        activeTrackColor = style.trailingColor
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.settings_grande), fontSize = 12.sp, color = style.mediumEmphasis)
                    Text(stringResource(R.string.settings_chico), fontSize = 12.sp, color = style.mediumEmphasis)
                }
            }
            SettingsDivider(style)
        }
    }

    item {
        settingsAppearanceSectionGrupo4Seccion1(style, settingsRepo)
    }

    item {
        SettingsRow(style, SettingsRowPos.Last) {
            val miniStyleState = com.music.musicflame.ui.screens.MiniPlayerStyleHolder.state(settingsRepo)
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_mini_player_style)) },
                supportingContent = {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            com.music.musicflame.ui.screens.MiniPlayerStyle.CLASSIC to R.string.settings_mini_player_classic,
                            com.music.musicflame.ui.screens.MiniPlayerStyle.CAPSULE to R.string.settings_mini_player_capsule,
                            com.music.musicflame.ui.screens.MiniPlayerStyle.COVER_LINE to R.string.settings_mini_player_cover_line,
                            com.music.musicflame.ui.screens.MiniPlayerStyle.COVER_BACKGROUND to R.string.settings_mini_player_cover_background,
                            com.music.musicflame.ui.screens.MiniPlayerStyle.COMPACT to R.string.settings_mini_player_compact,
                            com.music.musicflame.ui.screens.MiniPlayerStyle.VINYL to R.string.settings_mini_player_vinyl
                        ).forEach { (option, labelRes) ->
                            androidx.compose.material3.FilterChip(
                                selected = miniStyleState.value == option,
                                onClick = {
                                    miniStyleState.value = option
                                    settingsRepo.saveMiniPlayerStyle(option)
                                },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }
                },
                colors = style.listItemColors
            )
        }
    }

}

@Composable
private fun settingsAppearanceSectionGrupo4Seccion1(
    style: SettingsStyle,
    settingsRepo: SettingsRepository,
) {
    SettingsRow(style, SettingsRowPos.Middle) {
        val navBarStyleState = com.music.musicflame.ui.components.NavBarStyleHolder.state(settingsRepo)
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_nav_bar_style)) },
            supportingContent = {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        com.music.musicflame.ui.components.NavBarStyle.CLASSIC to R.string.settings_nav_bar_classic,
                        com.music.musicflame.ui.components.NavBarStyle.GLASS_NOTCH to R.string.settings_nav_bar_glass_notch,
                        com.music.musicflame.ui.components.NavBarStyle.GLASS_BUBBLE to R.string.settings_nav_bar_glass_bubble,
                        com.music.musicflame.ui.components.NavBarStyle.SLIDING_PILL to R.string.settings_nav_bar_sliding_pill,
                        com.music.musicflame.ui.components.NavBarStyle.LIQUID_BULGE to R.string.settings_nav_bar_liquid_bulge,
                        com.music.musicflame.ui.components.NavBarStyle.ICON_FILL to R.string.settings_nav_bar_icon_fill
                    ).forEach { (option, labelRes) ->
                        androidx.compose.material3.FilterChip(
                            selected = navBarStyleState.value == option,
                            onClick = {
                                navBarStyleState.value = option
                                settingsRepo.saveNavBarStyle(option)
                            },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
            },
            colors = style.listItemColors
        )
    }
}

private fun LazyListScope.settingsAppearanceSectionGrupo5(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item { SettingsSectionHeader(style, stringResource(R.string.settings_apariencia_grupo_en_compania)) }

    item {
        SettingsRow(style, SettingsRowPos.First) {
            // NUEVO: color de acento de la pantalla "En compañía".
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_color_de_en_compania)) },
                supportingContent = {
                    Text(
                        when (togetherColorModePref.value) {
                            "Personalizado" -> stringResource(R.string.settings_personalizado_1_s, togetherCustomColorHexPref.value)
                            com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> stringResource(R.string.settings_arcoiris_en_movimiento)
                            else -> stringResource(R.string.settings_adaptativo_color_del_tema)
                        }
                    )
                },
                trailingContent = {
                    TextButton(onClick = { showTogetherColorDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showTogetherColorDialog.value = true }
            )
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Last) {
            // NUEVO: color de TEXTO de "En compañía" (encabezado, botones y chat), aparte del color de acento.
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_color_texto_en_compania)) },
                supportingContent = {
                    Text(
                        when (togetherTextColorModePref.value) {
                            "Personalizado" -> stringResource(R.string.settings_personalizado_1_s, togetherTextCustomColorHexPref.value)
                            com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> stringResource(R.string.settings_arcoiris_en_movimiento)
                            else -> stringResource(R.string.settings_adaptativo_color_de_texto)
                        }
                    )
                },
                trailingContent = {
                    TextButton(onClick = { showTogetherTextColorDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showTogetherTextColorDialog.value = true }
            )
        }
    }

}

private fun LazyListScope.settingsAppearanceSectionGrupo6(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item { SettingsSectionHeader(style, stringResource(R.string.settings_apariencia_grupo_widget_icono)) }

    item {
        SettingsRow(style, SettingsRowPos.First) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.settings_opacidad_del_fondo_del_widget), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = style.trailingColor)
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = widgetBackgroundOpacity.value,
                    onValueChange = {
                        widgetBackgroundOpacity.value = it
                        settingsRepo.saveWidgetBackgroundOpacity(it)
                        MusicFlameWidgetProvider.refreshAllWidgets(context)
                    },
                    valueRange = 0f..1f,
                    steps = 9, // pasos de 10% en 10%
                    colors = SliderDefaults.colors(
                        thumbColor = style.trailingColor,
                        activeTrackColor = style.trailingColor
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.settings_transparente), fontSize = 12.sp, color = style.mediumEmphasis)
                    Text(stringResource(R.string.settings_opaco), fontSize = 12.sp, color = style.mediumEmphasis)
                }
                Text(
                    stringResource(R.string.settings_el_texto_del_widget_siempre_lleva),
                    fontSize = 11.sp,
                    color = style.mediumEmphasis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            SettingsDivider(style)
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Last) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_icono_de_la_app)) },
                supportingContent = { Text(stringResource(R.string.settings_elige_entre_los_iconos_predetermin)) },
                trailingContent = {
                    Icon(
                        imageVector = if (iconPickerExpanded.value) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = style.trailingColor
                    )
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { iconPickerExpanded.value = !iconPickerExpanded.value }
            )

            settingsAppearanceSectionGrupo6Seccion1(iconPickerExpanded, appIconOptions, selectedAppIcon, settingsRepo, context, style)
        }
    }

    // --- Widget de amigos: transparencia del fondo y color de la letra ---
}

@Composable
private fun settingsAppearanceSectionGrupo6Seccion1(
    iconPickerExpanded: MutableState<Boolean>,
    appIconOptions: List<Triple<String, String, Int>>,
    selectedAppIcon: MutableState<String>,
    settingsRepo: SettingsRepository,
    context: Context,
    style: SettingsStyle,
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    AnimatedVisibility(visible = iconPickerExpanded.value) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            items(appIconOptions) { (key, label, previewRes) ->
                val isSelected = selectedAppIcon.value == key
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        selectedAppIcon.value = key
                        settingsRepo.saveSelectedAppIcon(key)
                        AppIconManager.setIcon(context, key)
                        Toast.makeText(context, composeResources.getString(R.string.settings_icono_cambiado_a_1_s, label), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isSelected) style.trailingColor.copy(alpha = 0.15f)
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
                        color = if (isSelected) style.trailingColor else style.mediumEmphasis
                    )
                }
            }
        }
    }
}

private fun LazyListScope.settingsAppearanceSectionGrupo7(
    style: SettingsStyle,
    onRoundCornersChanged: (Boolean) -> Unit,
    onAlbumGridColumnsChanged: (Int) -> Unit,
    context: Context,
    settingsRepo: SettingsRepository,
    showThemeDialog: MutableState<Boolean>,
    showEqualizerStyleDialog: MutableState<Boolean>,
    showFontDialog: MutableState<Boolean>,
    showFontSizeDialog: MutableState<Boolean>,
    showLanguageDialog: MutableState<Boolean>,
    appLanguagePref: MutableState<com.music.musicflame.data.AppLanguage>,
    showTextColorDialog: MutableState<Boolean>,
    showEqualizerColorDialog: MutableState<Boolean>,
    showMomentsColorDialog: MutableState<Boolean>,
    showFullPlayerBgDialog: MutableState<Boolean>,
    showAppBgDialog: MutableState<Boolean>,
    fullPlayerBgModePref: MutableState<String>,
    fullPlayerBgIsGifPref: MutableState<Boolean>,
    showTogetherColorDialog: MutableState<Boolean>,
    showTogetherTextColorDialog: MutableState<Boolean>,
    showNowPlayingColorDialog: MutableState<Boolean>,
    showLyricsColorDialog: MutableState<Boolean>,
    lyricsColorModePref: MutableState<String>,
    lyricsCustomColorHexPref: MutableState<String>,
    unlockedIds: Set<String>,
    showLockedFeatureToast: (String) -> Unit,
    appTheme: MutableState<String>,
    amoledMode: MutableState<Boolean>,
    useRoundCorners: MutableState<Boolean>,
    albumGridColumns: MutableState<Int>,
    equalizerBarCount: MutableState<Int>,
    equalizerStyle: MutableState<com.music.musicflame.ui.components.EqualizerStyle>,
    appFontPref: MutableState<com.music.musicflame.ui.theme.AppFont>,
    appFontSizePref: MutableState<Float>,
    equalizerColorModePref: MutableState<String>,
    equalizerCustomColorHexPref: MutableState<String>,
    momentsColorModePref: MutableState<String>,
    momentsCustomColorHexPref: MutableState<String>,
    togetherColorModePref: MutableState<String>,
    togetherCustomColorHexPref: MutableState<String>,
    togetherTextColorModePref: MutableState<String>,
    togetherTextCustomColorHexPref: MutableState<String>,
    nowPlayingColorModePref: MutableState<String>,
    nowPlayingCustomColorHexPref: MutableState<String>,
    albumArtShapePref: MutableState<com.music.musicflame.AlbumArtShapeType>,
    showAlbumArtShapeDialog: MutableState<Boolean>,
    coverDesigns: MutableState<List<com.music.musicflame.data.CoverDesign>>,
    activeCoverDesignId: MutableState<String?>,
    shapeDialogShape: MutableState<com.music.musicflame.AlbumArtShapeType>,
    shapeDialogDesignId: MutableState<String?>,
    iconPickerExpanded: MutableState<Boolean>,
    selectedAppIcon: MutableState<String>,
    appIconOptions: List<Triple<String, String, Int>>,
    appTextColorPref: MutableState<String>,
    widgetBackgroundOpacity: MutableState<Float>,
    isBgPresent: Boolean,
    isGifPresent: Boolean
) {
    item { SettingsSectionHeader(style, stringResource(R.string.settings_friends_widget_header)) }

    item {
        val friendsOpacity = remember { mutableStateOf(settingsRepo.getFriendsWidgetBackgroundOpacity()) }
        SettingsRow(style, SettingsRowPos.First) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.settings_friends_widget_opacity), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = style.trailingColor)
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = friendsOpacity.value,
                    onValueChange = { friendsOpacity.value = it },
                    // Se guarda y se repinta al soltar: repintar en cada paso arma 7 tamaños de widget.
                    onValueChangeFinished = {
                        settingsRepo.saveFriendsWidgetBackgroundOpacity(friendsOpacity.value)
                        com.music.musicflame.friends.FriendWidgetProvider.refreshAsync(context)
                    },
                    valueRange = 0f..1f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = style.trailingColor,
                        activeTrackColor = style.trailingColor
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.settings_transparente), fontSize = 12.sp, color = style.mediumEmphasis)
                    Text(stringResource(R.string.settings_opaco), fontSize = 12.sp, color = style.mediumEmphasis)
                }
            }
            SettingsDivider(style)
        }
    }

    item {
        val textMode = remember { mutableStateOf(settingsRepo.getFriendsWidgetTextColorMode()) }
        val textHex = remember { mutableStateOf(settingsRepo.getFriendsWidgetTextCustomColorHex()) }
        val showTextDialog = remember { mutableStateOf(false) }
        SettingsRow(style, SettingsRowPos.Last) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_friends_widget_text_color)) },
                supportingContent = {
                    Text(
                        if (textMode.value == "Personalizado") stringResource(R.string.settings_personalizado_1_s, textHex.value)
                        else stringResource(R.string.settings_adaptativo_color_de_texto)
                    )
                },
                trailingContent = {
                    TextButton(onClick = { showTextDialog.value = true }) {
                        Text(stringResource(R.string.action_change), fontWeight = FontWeight.ExtraBold, color = style.trailingColor)
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { showTextDialog.value = true }
            )
        }
        SettingsFriendsWidgetTextColorDialog(
            style = style,
            settingsRepo = settingsRepo,
            show = showTextDialog,
            modePref = textMode,
            hexPref = textHex,
            onSaved = { com.music.musicflame.friends.FriendWidgetProvider.refreshAsync(context) }
        )
    }

}
