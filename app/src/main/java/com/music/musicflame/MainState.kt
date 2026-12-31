package com.music.musicflame

import android.Manifest
import android.content.Intent
import android.os.Build.VERSION.SDK_INT
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.pager.rememberPagerState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.*
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.music.musicflame.data.*
import com.music.musicflame.navigation.bottomNavItems
import com.music.musicflame.ui.screens.*
import com.music.musicflame.R
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.ActivityResult
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import kotlinx.coroutines.CoroutineScope

/**
 * Estado de la pantalla principal. Antes eran variables locales dentro de setContent de
 * MainActivity; ahora viven aquí para que cada zona de la UI pueda ser su propio composable
 * (funciones de extensión de MainState en MainTopBar.kt, MainBottomBar.kt, MainScreens.kt...).
 * Los nombres y valores iniciales son los mismos; MainState se crea una sola vez (remember).
 */
@Stable
internal class MainState(val activity: MainActivity) {
    val context: MainActivity = activity

    lateinit var signInLauncher: ManagedActivityResultLauncher<Intent, ActivityResult>
    lateinit var permissionLauncher: ManagedActivityResultLauncher<String, Boolean>
    lateinit var ignoredVersionState: State<String?>
    lateinit var coroutineScope: CoroutineScope
    lateinit var pagerState: PagerState
    lateinit var navBarListState: LazyListState
    val ignoredVersion: String? get() = ignoredVersionState.value

    // --- Lógica Google Sign-In ---
    var isUserLoggedIn by run { mutableStateOf(false) }

    var userName by run { mutableStateOf<String?>(null) }

    var userPhotoUrl by run { mutableStateOf<String?>(null) }

    // --- Google Sign-In (sin Firebase) ---
    var isYouTubeLinked by run { mutableStateOf(false) }

    var isDriveLinked by run { mutableStateOf(false) }

    val driveScope = run { Scope("https://www.googleapis.com/auth/drive.file") }

    val youtubeScope = run { Scope("https://www.googleapis.com/auth/youtube.readonly") }

    val gso = run {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestIdToken(WEB_CLIENT_ID)
            .requestScopes(driveScope)
            .build()
    }

    val googleSignInClient = run { GoogleSignIn.getClient(context, gso) }

    val audioPermission = if (SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    val settingsRepo = run { SettingsRepository(context) }

    val trashRepo = run { TrashRepository(context) }

    val licenseRepo = run { LicenseRepository(context) }

    // --- Onboarding de primer uso: se muestra una sola vez ---
    var showOnboarding by run { mutableStateOf(!settingsRepo.isOnboardingCompleted()) }

    // --- SISTEMA DE ACTUALIZACIONES ---
    val updatePreferences = run { UpdatePreferences(context) }

    var showUpdateDialog by run { mutableStateOf(false) }

    var latestVersionTag by run { mutableStateOf("") }

    var latestReleaseUrl by run { mutableStateOf("") }

    val backgroundImageUri = run { mutableStateOf(settingsRepo.getBackgroundImageUri()) }

    val playerGifUri = run { mutableStateOf(settingsRepo.getPlayerGifUri()) }

    val bgBrightness = run { mutableFloatStateOf(settingsRepo.getBackgroundBrightness()) }

    val hasBackgroundImage get() = backgroundImageUri.value != null || playerGifUri.value != null

    val useRoundCornersState = run { mutableStateOf(settingsRepo.getUseRoundCorners()) }

    val albumArtShapeState = run { mutableStateOf(settingsRepo.getAlbumArtShape()) }

    val customCoverDesignState = run { mutableStateOf(settingsRepo.getActiveCoverDesign()) }

    val albumGridColumnsState = run { mutableStateOf(settingsRepo.getAlbumGridColumns()) }

    val currentSong by activity.playerManager.currentSong

    val isPlaying by activity.playerManager.isPlayingState

    var songList by run { mutableStateOf<List<Song>>(emptyList()) }

    var songToAddToPlaylist by run { mutableStateOf<Song?>(null) }

    var showAddToPlaylist by run { mutableStateOf(false) }

    var selectedPlaylist by run { mutableStateOf<Playlist?>(null) }

    var selectedPlaylistKind by run { mutableStateOf(PlaylistKind.REGULAR) }

    var selectedAlbum by run { mutableStateOf<com.music.musicflame.data.Album?>(null) }

    // NUEVO: mismo patrón que selectedAlbum, para las pestañas de Artistas y
    // Géneros dentro del tab de Album (ver AlbumScreen.kt).
    var selectedArtist by run { mutableStateOf<com.music.musicflame.data.Artist?>(null) }

    var selectedGenre by run { mutableStateOf<com.music.musicflame.data.Genre?>(null) }

    var showSettings by run { mutableStateOf(false) }

    var showTogether by run { mutableStateOf(false) }

    // Selector de modo YouTube / YouTube Music (pulsación larga en la pestaña YouTube)
    var showYoutubeModeSheet by run { mutableStateOf(false) }

    var showWrapped by run { mutableStateOf(false) }

    // Botón "Probar splash" (solo dueño): repite la animación de arranque.
    var replaySplash by run { mutableStateOf(false) }

    // Fase 1: sidebar de vidrio
    var pendingSidebarSection by run { mutableStateOf<String?>(null) }

    // Se recalcula cada vez que el usuario cierra Settings por si lo cambió dentro.
    var settingsAccessStyle by run {
        mutableStateOf(
            com.music.musicflame.data.SettingsAccessStyle.fromName(settingsRepo.getSettingsAccessStyle())
        )
    }

    var isSearchActive by run { mutableStateOf(false) }

    var searchQuery by run { mutableStateOf("") }

    var showFullScreenPlayer by run { mutableStateOf(false) }

    var isMiniPlayerVisible by run { mutableStateOf(true) }

    // --- Variables de Estado para Favoritos y Drive ---
    var favoriteIds by run { mutableStateOf(activity.favoritesRepo.getAllFavoriteIds()) }

    var syncedFileNames by run { mutableStateOf(setOf<String>()) } // <-- NUEVO

    val selectedSongs = run { mutableStateListOf<Song>() }

    val selectedPlaylists = run { mutableStateListOf<Playlist>() }

    // Permite entrar en modo selección de playlists tocando un botón, sin mantener presionado
    var manualPlaylistSelectionMode by run { mutableStateOf(false) }

    // Permite entrar en modo selección tocando un botón, sin necesidad de mantener presionado
    var manualSongSelectionMode by run { mutableStateOf(false) }

    val isSongSelectionMode get() = selectedSongs.isNotEmpty() || manualSongSelectionMode

    val isPlaylistSelectionMode get() = selectedPlaylists.isNotEmpty() || manualPlaylistSelectionMode

    val isAnySelectionMode get() = isSongSelectionMode || isPlaylistSelectionMode

    var totalSongsOnDevice by run { mutableIntStateOf(0) }

    var showSelectionMenu by run { mutableStateOf(false) }

    var showPlaylistSelectionMenu by run { mutableStateOf(false) }

    var showMultiPlaylistDialog by run { mutableStateOf(false) }

    var showCreatePlaylistFromSelection by run { mutableStateOf(false) }

    var newPlaylistNameFromSelection by run { mutableStateOf("") }

    var showMultiDeleteDialog by run { mutableStateOf(false) }

    var showDeletePlaylistsDialog by run { mutableStateOf(false) }

    // Renombrar playlist propia desde la selección múltiple (solo aplica de a una,
    // y solo a playlists REGULAR: no Favoritos ni las inteligentes)
    var showRenamePlaylistDialog by run { mutableStateOf(false) }

    var renamePlaylistText by run { mutableStateOf("") }

    var playlistsRefreshTrigger by run { mutableIntStateOf(0) }

    // --- Editar carátula (imagen/GIF) y nombre de canción(es), desde la selección múltiple ---
    var showEditSongDialog by run { mutableStateOf(false) }

    var songsPatchTrigger by run { mutableIntStateOf(0) }

    var pendingSongPatches by run { mutableStateOf<List<SongEditPatch>>(emptyList()) }

    // --- Refresca el icono de "letra disponible" en la lista cuando cambia
    // desde el reproductor a pantalla completa (borrar, encontrar, insertar). ---
    var lyricsRefreshTrigger by run { mutableIntStateOf(0) }

    // Archivo .orbita abierto desde otra app: ir a la pestaña Mix (ahí vive Órbita).
    val pendingOrbitaUri get() = com.music.musicflame.data.OrbitaInbox.pendingUri
}

/** Crea el MainState y los objetos que solo pueden crearse dentro de la composición. */
@Composable
internal fun rememberMainState(activity: MainActivity): MainState {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val state = remember { MainState(activity) }
    with(state) {
        signInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
                isUserLoggedIn = true
                userName = account.displayName
                userPhotoUrl = account.photoUrl?.toString()
                isYouTubeLinked = GoogleSignIn.hasPermissions(account, youtubeScope)
                isDriveLinked = GoogleSignIn.hasPermissions(account, driveScope)
                // Si esta es la cuenta dueña, activa Arcoíris y el resto de
                // cosméticos de pago al instante, sin reiniciar la app.
                com.music.musicflame.data.ProStatusHolder.refresh(context)
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                Toast.makeText(context, composeResources.getString(R.string.main_login_error), Toast.LENGTH_SHORT).show()
            }
        }

        permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (!isGranted) Toast.makeText(context, composeResources.getString(R.string.main_permission_needed), Toast.LENGTH_LONG).show()
        }

        ignoredVersionState = updatePreferences.ignoredVersionFlow.collectAsStateWithLifecycle(initialValue = null)
        coroutineScope = rememberCoroutineScope()
        pagerState = rememberPagerState(pageCount = { bottomNavItems.size })
        // Barra inferior deslizable (6 pantallas): su scroll sigue al pager y viceversa.
        navBarListState = androidx.compose.foundation.lazy.rememberLazyListState()
    }
    return state
}
