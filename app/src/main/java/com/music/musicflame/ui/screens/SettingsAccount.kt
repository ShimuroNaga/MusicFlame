package com.music.musicflame.ui.screens

import android.content.Context
import androidx.compose.material.icons.filled.Group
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import com.music.musicflame.data.AccountSecurityManager
import com.music.musicflame.together.SupabaseSalas
import com.music.musicflame.ui.components.NoteBubble
import com.music.musicflame.ui.components.profileRing
import com.music.musicflame.ui.theme.LocalAppTextColor
import com.music.musicflame.widget.MusicFlameWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sección "Cuenta" de Ajustes. Código movido tal cual desde SettingsScreen.kt (sin cambios de comportamiento). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun LazyListScope.settingsAccountSection(
    style: SettingsStyle,
    isUserSignedIn: Boolean,
    userName: String?,
    userPhotoUrl: String?,
    onSignInClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    isDriveLinked: Boolean,
    onLinkDriveClick: () -> Unit,
    context: Context,
    avatarRefreshKeyState: MutableIntState,
    webClientId: String
) {
    settingsAccountSectionParte1(style, isUserSignedIn, userName, userPhotoUrl, onSignInClick, onProfileClick, onSignOut, onDeleteAccount, isDriveLinked, onLinkDriveClick, context, avatarRefreshKeyState, webClientId)
    settingsAccountSectionParte2(style, isUserSignedIn, userName, userPhotoUrl, onSignInClick, onProfileClick, onSignOut, onDeleteAccount, isDriveLinked, onLinkDriveClick, context, avatarRefreshKeyState, webClientId)
    settingsAccountSectionParte3(style, isUserSignedIn, userName, userPhotoUrl, onSignInClick, onProfileClick, onSignOut, onDeleteAccount, isDriveLinked, onLinkDriveClick, context, avatarRefreshKeyState, webClientId)
    settingsAccountSectionParte4(style, isUserSignedIn, userName, userPhotoUrl, onSignInClick, onProfileClick, onSignOut, onDeleteAccount, isDriveLinked, onLinkDriveClick, context, avatarRefreshKeyState, webClientId)
}

private fun LazyListScope.settingsAccountSectionParte1(
    style: SettingsStyle,
    isUserSignedIn: Boolean,
    userName: String?,
    userPhotoUrl: String?,
    onSignInClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    isDriveLinked: Boolean,
    onLinkDriveClick: () -> Unit,
    context: Context,
    avatarRefreshKeyState: MutableIntState,
    webClientId: String
) {
    var avatarRefreshKey by avatarRefreshKeyState

    item { SettingsSectionHeader(style, stringResource(R.string.section_account)) }

    // PERFIL: banner horizontal (toca el banner para elegir imagen y recortarla) + avatar + nombre
}

private fun LazyListScope.settingsAccountSectionParte2(
    style: SettingsStyle,
    isUserSignedIn: Boolean,
    userName: String?,
    userPhotoUrl: String?,
    onSignInClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    isDriveLinked: Boolean,
    onLinkDriveClick: () -> Unit,
    context: Context,
    avatarRefreshKeyState: MutableIntState,
    webClientId: String
) {
    var avatarRefreshKey by avatarRefreshKeyState

    item {
        SettingsRow(style, SettingsRowPos.First) {
            var bannerBitmap by remember {
                mutableStateOf(com.music.musicflame.data.ProfileBanner.load(context)?.asImageBitmap())
            }
            var bannerUri by remember { mutableStateOf<Uri?>(null) }
            val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) bannerUri = uri
            }
            val avatarSize = 72.dp
            val look by com.music.musicflame.data.ProfileLook.observe(context)
            val editingLookState = remember { mutableStateOf<Boolean>(false) }
            var editingLook by editingLookState

            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val bannerHeight = maxWidth / com.music.musicflame.data.ProfileBanner.ASPECT

                Column(Modifier.fillMaxWidth()) {
                    // BANNER: todo el área es tocable
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bannerHeight)
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(
                                        style.trailingColor.copy(alpha = 0.35f),
                                        MaterialTheme.colorScheme.surfaceVariant
                                    )
                                )
                            )
                            .clickable { bannerPicker.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = bannerBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = stringResource(R.string.settings_banner_desc),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = {
                                    com.music.musicflame.data.ProfileBanner.clear(context)
                                    bannerBitmap = null
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    stringResource(R.string.settings_banner_remove),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            settingsAccountSectionParte2Seccion2(style)
                        }
                    }

                    // Nombre a la derecha del avatar (el avatar se dibuja encima, solapando el banner)
                    settingsAccountSectionParte2Seccion4(isUserSignedIn, onProfileClick, onSignInClick, userName, style)
                }

                // AVATAR superpuesto a la esquina inferior izquierda del banner
                Box(
                    modifier = Modifier
                        .padding(start = 16.dp, top = bannerHeight - avatarSize / 2)
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .then(
                            if (look.colors.isEmpty()) Modifier.padding(3.dp)
                            else Modifier.profileRing(look.colors, width = 3.5.dp, gap = 2.dp)
                        )
                        .clip(CircleShape)
                        .background(
                            if (isUserSignedIn) Color.Transparent
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable { if (isUserSignedIn) editingLook = true else onSignInClick() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isUserSignedIn && !userPhotoUrl.isNullOrEmpty()) {
                        AccountAvatarImage(context, userPhotoUrl, avatarRefreshKey)
                    } else {
                        settingsAccountSectionParte2Seccion3(isUserSignedIn, style)
                    }
                }

                // Lápiz sobre el avatar: indica que tocándolo se editan anillo y estado
                if (isUserSignedIn) {
                    Box(
                        modifier = Modifier
                            .padding(start = 16.dp + avatarSize - 22.dp, top = bannerHeight + avatarSize / 2 - 22.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { editingLook = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            stringResource(R.string.look_title),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Burbuja de la nota, encima del avatar
                Box(
                    Modifier.padding(start = 22.dp).height(bannerHeight - avatarSize / 2),
                    contentAlignment = Alignment.BottomStart
                ) {
                    NoteBubble(look.note, Modifier.clickable { editingLook = true })
                }
            }

            SettingsDivider(style)

            settingsAccountSectionParte2Seccion5(editingLookState, isUserSignedIn, userPhotoUrl)
            // Editor de recorte de proporción fija (3:1): el recuadro se mueve y se agranda/achica sin deformarse
            bannerUri?.let { uri ->
                com.music.musicflame.ui.components.FreeCropDialog(
                    uri = uri,
                    outWidth = com.music.musicflame.data.ProfileBanner.WIDTH_PX,
                    aspect = com.music.musicflame.data.ProfileBanner.ASPECT,
                    onDismiss = { bannerUri = null },
                    onConfirm = { bmp ->
                        com.music.musicflame.data.ProfileBanner.save(context, bmp)
                        bannerBitmap = bmp.asImageBitmap()
                        bannerUri = null
                    }
                )
            }
        }
    }

}

@Composable
private fun settingsAccountSectionParte2Seccion5(
    editingLookState: androidx.compose.runtime.MutableState<Boolean>,
    isUserSignedIn: Boolean,
    userPhotoUrl: String?,
) {
    var editingLook by editingLookState
    if (editingLook) {
        ProfileLookEditor(
            photoUrl = if (isUserSignedIn) userPhotoUrl else null,
            onDismiss = { editingLook = false }
        )
    }

}

@Composable
private fun settingsAccountSectionParte2Seccion4(
    isUserSignedIn: Boolean,
    onProfileClick: () -> Unit,
    onSignInClick: () -> Unit,
    userName: String?,
    style: SettingsStyle,
) {
    val avatarSize = 72.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = avatarSize / 2 + 24.dp)
            .clickable { if (isUserSignedIn) onProfileClick() else onSignInClick() }
            .padding(start = 16.dp + avatarSize + 14.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        settingsAccountSectionParte2Seccion1(isUserSignedIn, userName, style)
    }
}

@Composable
private fun settingsAccountSectionParte2Seccion3(
    isUserSignedIn: Boolean,
    style: SettingsStyle,
) {
    Icon(
        imageVector = Icons.Filled.AccountCircle,
        contentDescription = stringResource(R.string.settings_sin_foto_de_perfil),
        modifier = Modifier.fillMaxSize(),
        tint = if (isUserSignedIn) style.trailingColor
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    )
}

@Composable
private fun settingsAccountSectionParte2Seccion2(
    style: SettingsStyle,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Image, null, tint = style.mediumEmphasis)
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.settings_banner_hint),
            fontSize = 13.sp,
            color = style.mediumEmphasis
        )
    }
}

@Composable
private fun settingsAccountSectionParte2Seccion1(
    isUserSignedIn: Boolean,
    userName: String?,
    style: SettingsStyle,
) {
    Column {
        if (isUserSignedIn && !userName.isNullOrEmpty()) {
            Text(userName, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = style.highEmphasis)
            Text(stringResource(R.string.settings_toca_para_ver_tu_cuenta), fontSize = 13.sp, color = style.mediumEmphasis)
        } else {
            Text(
                stringResource(R.string.settings_sin_usuario_por_favor_registrese),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = style.mediumEmphasis
            )
            Text(
                stringResource(R.string.settings_inicia_sesion_con_google),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = style.trailingColor
            )
        }
    }
}

private fun LazyListScope.settingsAccountSectionParte3(
    style: SettingsStyle,
    isUserSignedIn: Boolean,
    userName: String?,
    userPhotoUrl: String?,
    onSignInClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    isDriveLinked: Boolean,
    onLinkDriveClick: () -> Unit,
    context: Context,
    avatarRefreshKeyState: MutableIntState,
    webClientId: String
) {
    var avatarRefreshKey by avatarRefreshKeyState

    // ICONO DE "EN COMPAÑÍA": se muestra a los demás en la sala (editor de recorte estilo Discord)
    item {
        SettingsRow(style, SettingsRowPos.Middle) {
            var avatarB64 by remember { mutableStateOf(com.music.musicflame.together.TogetherAvatar.load(context)) }
            // Sin icono propio se muestra mi blobatar (su forma sale de mi nombre en En compañía, igual que lo ven los demás).
            val myName = remember { com.music.musicflame.together.TogetherManager.currentName(context) }
            val avatarBitmap = remember(avatarB64) {
                com.music.musicflame.together.TogetherAvatar.decode(avatarB64)?.asImageBitmap()
            }
            var pickedUri by remember { mutableStateOf<Uri?>(null) }
            val look by com.music.musicflame.data.ProfileLook.observe(context)
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) pickedUri = uri
            }

            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_together_icon_title)) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (avatarBitmap != null) {
                            IconButton(onClick = {
                                com.music.musicflame.together.TogetherAvatar.clear(context)
                                avatarB64 = null
                            }) {
                                Icon(Icons.Filled.Delete, stringResource(R.string.settings_together_icon_remove), tint = style.mediumEmphasis)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .profileRing(look.colors, width = 2.5.dp, gap = 1.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarBitmap != null) {
                                Image(
                                    bitmap = avatarBitmap,
                                    contentDescription = stringResource(R.string.settings_together_icon_title),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (myName.isNotBlank()) {
                                com.music.musicflame.ui.blobatar.Blobatar(
                                    name = myName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentDescription = stringResource(R.string.settings_together_icon_title)
                                )
                            } else {
                                Icon(Icons.Filled.Add, null, tint = style.trailingColor)
                            }
                        }
                    }
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable { picker.launch("image/*") }
            )
            SettingsDivider(style)

            pickedUri?.let { uri ->
                com.music.musicflame.ui.components.AvatarCropDialog(
                    uri = uri,
                    onDismiss = { pickedUri = null },
                    onConfirm = { bmp ->
                        com.music.musicflame.together.TogetherAvatar.save(context, bmp)
                        avatarB64 = com.music.musicflame.together.TogetherAvatar.load(context)
                        pickedUri = null
                    }
                )
            }
        }
    }

    item {
        SettingsRow(style, SettingsRowPos.Last) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_vincular_google_drive)) },
                supportingContent = {
                    Text(
                        if (isDriveLinked) stringResource(R.string.settings_google_drive_vinculado_con_tu_cuen)
                        else stringResource(R.string.settings_vincula_tu_cuenta_para_respaldar_t)
                    )
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = if (isDriveLinked) style.trailingColor
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                },
                colors = style.listItemColors,
                modifier = Modifier.clickable {
                    if (isUserSignedIn) onLinkDriveClick() else onSignInClick()
                }
            )
        }
    }

    // AMIGOS: una sola tarjeta con el acceso y, debajo, el estado en línea
    item {
        Spacer(Modifier.height(4.dp))
        SettingsRow(style, SettingsRowPos.Only) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.friends_title), fontWeight = FontWeight.Bold) },
                leadingContent = {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(style.trailingColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Group, null, tint = style.trailingColor) }
                },
                trailingContent = { Icon(Icons.Filled.ChevronRight, null, tint = style.mediumEmphasis) },
                colors = style.listItemColors,
                modifier = Modifier.clickable {
                    context.startActivity(
                        android.content.Intent(context, com.music.musicflame.friends.FriendsActivity::class.java)
                    )
                }
            )
            PresenceRow(style)
        }
    }

    item {
        Spacer(Modifier.height(4.dp))
        DeviceInfoCard(
            highEmphasis = style.highEmphasis,
            mediumEmphasis = style.mediumEmphasis,
            trailingColor = style.trailingColor
        )
    }

    // CERRAR SESIÓN
}

private fun LazyListScope.settingsAccountSectionParte4(
    style: SettingsStyle,
    isUserSignedIn: Boolean,
    userName: String?,
    userPhotoUrl: String?,
    onSignInClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    isDriveLinked: Boolean,
    onLinkDriveClick: () -> Unit,
    context: Context,
    avatarRefreshKeyState: MutableIntState,
    webClientId: String
) {
    var avatarRefreshKey by avatarRefreshKeyState

    if (isUserSignedIn) {
        item {
            var showSignOutDialog by remember { mutableStateOf(false) }
            Spacer(Modifier.height(4.dp))
            SettingsRow(style, SettingsRowPos.Only) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_sign_out_title), color = MaterialTheme.colorScheme.error) },
                    leadingContent = { Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.error) },
                    colors = style.listItemColors,
                    modifier = Modifier.clickable { showSignOutDialog = true }
                )
            }
            if (showSignOutDialog) {
                AlertDialog(
                    onDismissRequest = { showSignOutDialog = false },
                    title = { Text(stringResource(R.string.settings_sign_out_title)) },
                    text = { Text(stringResource(R.string.settings_sign_out_confirm)) },
                    confirmButton = {
                        TextButton(onClick = {
                            showSignOutDialog = false
                            onSignOut()
                        }) { Text(stringResource(R.string.settings_sign_out_title), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showSignOutDialog = false }) { Text(stringResource(R.string.action_cancel)) }
                    }
                )
            }
        }

        // BORRAR CUENTA
        item {
            var showDeleteDialog by remember { mutableStateOf(false) }
            var isDeletingAccount by remember { mutableStateOf(false) }
            Spacer(Modifier.height(4.dp))
            SettingsRow(style, SettingsRowPos.Only) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_delete_account_title), color = MaterialTheme.colorScheme.error) },
                    supportingContent = { Text(stringResource(R.string.settings_delete_account_desc), color = style.mediumEmphasis) },
                    leadingContent = {
                        if (isDeletingAccount)
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        else
                            Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error)
                    },
                    colors = style.listItemColors,
                    modifier = Modifier.clickable(enabled = !isDeletingAccount) { showDeleteDialog = true }
                )
            }
            if (showDeleteDialog) {
                AlertDialog(
                    onDismissRequest = { showDeleteDialog = false },
                    title = { Text(stringResource(R.string.settings_delete_account_title)) },
                    text = { Text(stringResource(R.string.settings_delete_account_confirm)) },
                    confirmButton = {
                        TextButton(onClick = {
                            showDeleteDialog = false
                            isDeletingAccount = true
                            // Antes de borrar la cuenta (después ya no hay token) se borran los datos de amigos.
                            kotlinx.coroutines.MainScope().launch {
                            com.music.musicflame.data.runLogged { com.music.musicflame.friends.FriendsRepository.deleteMyData(context) }
                            AccountSecurityManager.deleteAccount(
                                context = context,
                                webClientId = webClientId,
                                onSuccess = {
                                    isDeletingAccount = false
                                    onDeleteAccount()
                                },
                                onError = { msg ->
                                    isDeletingAccount = false
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            )
                            }
                        }) { Text(stringResource(R.string.settings_delete_account_title), color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.action_cancel)) }
                    }
                )
            }
        }
    }

    // APARIENCIA
}


@Composable
private fun AccountAvatarImage(context: Context, userPhotoUrl: String, avatarRefreshKey: Int) {
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(userPhotoUrl)
            .memoryCacheKey("$userPhotoUrl-$avatarRefreshKey")
            .diskCacheKey("$userPhotoUrl-$avatarRefreshKey")
            .build(),
        contentDescription = stringResource(R.string.settings_foto_de_perfil),
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
    )
}
