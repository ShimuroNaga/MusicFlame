package com.music.musicflame

import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.music.musicflame.data.*
import com.music.musicflame.navigation.Screen
import com.music.musicflame.navigation.bottomNavItems
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Efectos (LaunchedEffect/DisposableEffect) de la pantalla principal, en su orden original. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainEffects() {
    with(activity) {
        // Pantalla actual para Ajustes > Logs (ver ScreenTracker): pestaña, reproductor expandido, Ajustes, etc.
        val playerStyleForLog = PlayerStyleHolder.state(settingsRepo)
        LaunchedEffect(Unit) {
            snapshotFlow {
                val tab = when (bottomNavItems.getOrNull(pagerState.currentPage)?.route) {
                    "songs" -> "Canciones"
                    "playlists" -> "Playlists"
                    "album" -> "Álbumes"
                    "youtube" -> "YouTube"
                    "mix" -> "Mix"
                    "ai" -> "IA"
                    "trash" -> "Papelera"
                    else -> "Principal"
                }
                val name = when {
                    showFullScreenPlayer -> "Reproductor expandido"
                    showSettings -> "Ajustes"
                    showTogether -> "Together"
                    showWrapped -> "Wrapped"
                    showOnboarding -> "Bienvenida"
                    else -> tab
                }
                val play = com.music.musicflame.data.LogText.of(if (isPlaying) "playing" else "paused")
                val detail = if (showFullScreenPlayer) com.music.musicflame.data.LogText.of("detail_style", playerStyleForLog.value.name, play) else play
                name to detail
            }.collect { (name, detail) -> ScreenTracker.setScreen(name, detail) }
        }

        LaunchedEffect(Unit) {
            val account = GoogleSignIn.getLastSignedInAccount(context)
            if (account != null) {
                isUserLoggedIn = true
                userName = account.displayName
                userPhotoUrl = account.photoUrl?.toString()
                isYouTubeLinked = GoogleSignIn.hasPermissions(account, youtubeScope)
                isDriveLinked = GoogleSignIn.hasPermissions(account, driveScope)
            }
            // Si la cuenta con sesión ya iniciada es la del dueño (correo),
            // esto activa Arcoíris y el resto de cosméticos de pago al instante.
            com.music.musicflame.data.ProStatusHolder.refresh(context)
        }

        LaunchedEffect(Unit) {
            val hasPermission = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) permissionLauncher.launch(audioPermission)
        }

        // Al abrir la app se consultan en silencio (sin diálogos ni Toasts) las compras de
        // Ko-fi del correo de la cuenta de Google (o el que se usó al restaurar), por si el
        // usuario pagó fuera de la app. Si no hay internet, no se toca el estado local.
        LaunchedEffect(Unit) {
            licenseRepo.restoreSilently()
            com.music.musicflame.data.ProStatusHolder.refresh(context)
        }

        LaunchedEffect(Unit) {
            checkForUpdates(isManualCheck = false)
        }

        LaunchedEffect(pagerState.currentPage) {
            // Solo desliza la barra si la pestaña activa no se ve completa (así siempre
            // se ven 4 y las demás aparecen al deslizar o al ir a esa pantalla).
            val info = navBarListState.layoutInfo
            val target = info.visibleItemsInfo.firstOrNull { it.index == pagerState.currentPage }
            if (target == null) {
                navBarListState.animateScrollToItem(pagerState.currentPage)
            } else {
                val start = info.viewportStartOffset
                val end = info.viewportEndOffset
                val delta = when {
                    target.offset < start -> (target.offset - start).toFloat()
                    target.offset + target.size > end -> (target.offset + target.size - end).toFloat()
                    else -> 0f
                }
                if (delta != 0f) navBarListState.animateScrollBy(delta)
            }
        }

        // FIX: cuando la app se reabre (Activity recreada tras salir/segundo plano),
        // currentSong se restaura solo desde el MediaSession que sigue sonando, pero
        // songList vuelve a emptyList() porque solo se llena cuando tocas una canción
        // manualmente. Ese desfase dejaba al HorizontalPager del reproductor expandido
        // con 0 páginas (carátula invisible) y provocaba el cierre de la app al saltar
        // de canción, porque el pager quedaba en un estado inconsistente. Aquí
        // reconstruimos songList con la librería completa en cuanto detectamos el desfase.
        LaunchedEffect(currentSong?.id) {
            val cs = currentSong
            if (cs != null && songList.isEmpty()) {
                SongLibraryHolder.ensureLoaded(context)
                val trashedIds = withContext(Dispatchers.IO) { trashRepo.getTrash().map { it.song.id } }
                songList = SongLibraryHolder.songs.filter { it.id !in trashedIds }
            } else if (cs != null && songList.none { it.id == cs.id }) {
                // La reproducción la arrancó algo ajeno a la UI (atajo de app): se usa la
                // misma lista con la que sonó, para que el pager del reproductor completo
                // y el mini-reproductor coincidan con lo que realmente suena.
                val played = playerManager.getCurrentPlaylistSnapshot()
                if (played.any { it.id == cs.id }) songList = played
            }
        }

        LaunchedEffect(showSettings) {
            if (!showSettings) {
                settingsAccessStyle = com.music.musicflame.data.SettingsAccessStyle.fromName(
                    settingsRepo.getSettingsAccessStyle()
                )
            }
        }

        // Enlace musicflame://sala/CODIGO -> abre la pantalla stringResource(R.string.main_together)
        LaunchedEffect(togetherManager.pendingDeepLinkCode) {
            if (togetherManager.pendingDeepLinkCode != null) { showSettings = false; showTogether = true }
        }

        // Tocar la notificación del chat -> abre "En compañía" (TogetherScreen abre el chat solo)
        LaunchedEffect(togetherManager.openChatRequested) {
            if (togetherManager.openChatRequested) { showSettings = false; showTogether = true }
        }

        LaunchedEffect(Unit) { togetherManager.onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() } }

        // "A tu amigo le falta esta canción, ¿subirla?" (solo le sale al anfitrión de la sala)
        com.music.musicflame.together.TogetherUploadPrompt(togetherManager)

        // Se refresca solo si los favoritos cambian desde fuera (corazón de la notificación).
        androidx.compose.runtime.DisposableEffect(Unit) {
            val favoritesListener = com.music.musicflame.data.FavoritesChangeListener {
                favoriteIds = favoritesRepo.getAllFavoriteIds()
            }
            FavoritesRepository.addOnChangeListener(favoritesListener)
            onDispose { FavoritesRepository.removeOnChangeListener(favoritesListener) }
        }

        LaunchedEffect(Unit) { SongLibraryHolder.ensureLoaded(context) }

        // Total "N / TOTAL" de la selección y mismo criterio que la pantalla Canciones: librería MENOS papelera,
        // y en vivo (antes se calculaba una sola vez al abrir la app, así que quedaba desfasado).
        androidx.compose.runtime.remember { com.music.musicflame.data.TrashRepository(context).ensureObservable(); true }
        val libSongsNow = SongLibraryHolder.songs
        val trashedNow = com.music.musicflame.data.TrashRepository.trashedIdsState
        LaunchedEffect(libSongsNow, trashedNow) {
            totalSongsOnDevice = libSongsNow.count { it.id !in trashedNow }
        }

        // Permiso de Drive pendiente (NeedRemoteConsent): se muestra la pantalla de Google y, si acepta, se reintenta.
        var driveRetry by remember { mutableIntStateOf(0) }
        val driveConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            if (r.resultCode == android.app.Activity.RESULT_OK) driveRetry++
        }
        val pendingConsent by DriveRepository.consentNeeded.collectAsState()
        LaunchedEffect(pendingConsent) {
            val intent = pendingConsent ?: return@LaunchedEffect
            DriveRepository.consentNeeded.value = null
            try { driveConsentLauncher.launch(intent) } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e) }
        }

        // --- NUEVO: Efecto para cargar los archivos de Drive ---
        LaunchedEffect(isDriveLinked, driveRetry) {
            if (isDriveLinked) {
                val account = GoogleSignIn.getLastSignedInAccount(context)
                if (account != null) {
                    try {
                        val driveRepo = DriveRepository(context)
                        val folderId = driveRepo.getOrCreateAppFolder(account)
                        if (folderId != null) {
                            val files = driveRepo.getSongsFromFolder(account, folderId)
                            syncedFileNames = files.map { it.name }.toSet()
                        }
                    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                        e.printStackTrace()
                    }
                }
            }
        }

        LaunchedEffect(pendingOrbitaUri) {
            if (pendingOrbitaUri != null) {
                val mixIndex = bottomNavItems.indexOf(Screen.Mix)
                if (mixIndex >= 0 && pagerState.currentPage != mixIndex) pagerState.scrollToPage(mixIndex)
            }
        }

        LaunchedEffect(pagerState.currentPage) {
            val currentScreen = bottomNavItems[pagerState.currentPage]
            isSearchActive = false
            searchQuery = ""

            selectedSongs.clear(); manualSongSelectionMode = false
            selectedPlaylists.clear(); manualPlaylistSelectionMode = false
            if (currentScreen != Screen.Playlists) selectedPlaylist = null
            if (currentScreen != Screen.Album) {
                selectedAlbum = null
                selectedArtist = null
                selectedGenre = null
            }
        }
    }
}
