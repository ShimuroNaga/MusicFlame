package com.music.musicflame

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.music.musicflame.data.*
import com.music.musicflame.navigation.Screen
import com.music.musicflame.navigation.bottomNavItems
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.launch
import com.music.musicflame.R
import com.music.musicflame.data.AccountSecurityManager

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainScreens(innerPadding: PaddingValues) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    with(activity) {
        if (showWrapped) {
            com.music.musicflame.wrapped.WrappedScreen(
                playerManager = playerManager,
                vm = wrappedVm,
                onClose = { showWrapped = false }
            )
        } else if (showTogether) {
            com.music.musicflame.together.TogetherScreen(
                manager = togetherManager,
                // Con el chat abierto no hay barras: el chat maneja sus propios insets (barra de estado, teclado).
                modifier = if (togetherManager.chatScreenOpen) Modifier else Modifier.padding(innerPadding)
            )
        } else if (showSettings) {
            SettingsScreen(
                modifier = Modifier.padding(innerPadding),
                playerManager = playerManager,
                initialSection = pendingSidebarSection.also { pendingSidebarSection = null },
                onBackgroundImageChanged = {
                    backgroundImageUri.value = settingsRepo.getBackgroundImageUri()
                    playerGifUri.value = settingsRepo.getPlayerGifUri()
                    bgBrightness.floatValue = settingsRepo.getBackgroundBrightness()
                },
                onRoundCornersChanged = { newState -> useRoundCornersState.value = newState },
                onAlbumGridColumnsChanged = { newState -> albumGridColumnsState.value = newState },
                onAlbumArtShapeChanged = { newShape -> albumArtShapeState.value = newShape },
                onCoverDesignChanged = { newDesign -> customCoverDesignState.value = newDesign },
                hasBackgroundImage = hasBackgroundImage,
                isUserSignedIn = isUserLoggedIn,
                userName = userName,
                userPhotoUrl = userPhotoUrl,
                onCheckForUpdates = { checkForUpdates(isManualCheck = true) },
                onOpenWrapped = { wrappedVm.load(); showSettings = false; showWrapped = true },
                onRestartOnboarding = { settingsRepo.setOnboardingCompleted(false); showSettings = false; showOnboarding = true },
                onTestSplash = { replaySplash = true },
                onSignInClick = { signInLauncher.launch(googleSignInClient.signInIntent) },
                onProfileClick = {
                    // Solo abre el perfil — cerrar sesión ahora tiene su propio botón
                },
                onSignOut = {
                    AccountSecurityManager.signOut(context) {
                        isUserLoggedIn = false
                        userName = null
                        userPhotoUrl = null
                        isYouTubeLinked = false
                        isDriveLinked = false
                        syncedFileNames = emptySet()
                        com.music.musicflame.data.ProStatusHolder.refresh(context)
                    }
                },
                onDeleteAccount = {
                    // El borrado real ya lo hizo SettingsAccount; aquí solo limpiamos el estado
                    isUserLoggedIn = false
                    userName = null
                    userPhotoUrl = null
                    isYouTubeLinked = false
                    isDriveLinked = false
                    syncedFileNames = emptySet()
                    com.music.musicflame.data.ProStatusHolder.refresh(context)
                    Toast.makeText(context, composeResources.getString(R.string.settings_account_deleted_ok), Toast.LENGTH_LONG).show()
                },
                onRefreshUserProfile = {
                    val account = GoogleSignIn.getLastSignedInAccount(context)
                    if (account != null) {
                        userName = account.displayName
                        userPhotoUrl = account.photoUrl?.toString()
                        isYouTubeLinked = GoogleSignIn.hasPermissions(account, youtubeScope)
                        isDriveLinked = GoogleSignIn.hasPermissions(account, driveScope)
                    }
                },
                isDriveLinked = isDriveLinked,
                onLinkDriveClick = {
                    if (isDriveLinked) {
                        Toast.makeText(context, composeResources.getString(R.string.main_drive_already_linked), Toast.LENGTH_SHORT).show()
                    } else {
                        signInLauncher.launch(googleSignInClient.signInIntent)
                    }
                }
            )
        } else {
            // ANTES: HorizontalPager sin beyondViewportPageCount usa el
            // default (0), que hace que Compose DESTRUYA por completo la
            // composición de cualquier tab que no sea la visible. Al volver
            // a esa tab, todo su LaunchedEffect(Unit) se vuelve a ejecutar
            // desde cero (SongsScreen re-filtra/ordena toda la librería,
            // AlbumScreen reagrupa TODOS los álbumes, PlaylistDetailScreen
            // reconstruye "Más escuchadas"/"Nunca reproducidas" buscando
            // canción por canción) — todo síncrono en el hilo principal, lo
            // que se sentía como un freeze de ~1s en CADA pantalla, cada vez.
            // AHORA: con solo 5 tabs simples, mantenerlas todas compuestas
            // a la vez es barato en memoria y evita ese recálculo repetido.
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                beyondViewportPageCount = bottomNavItems.size
            ) { page ->

                val onToggleSong: (Song) -> Unit = { song -> if (selectedSongs.contains(song)) selectedSongs.remove(song) else selectedSongs.add(song) }
                val onTogglePlaylist: (Playlist) -> Unit = { playlist -> if (selectedPlaylists.contains(playlist)) selectedPlaylists.remove(playlist) else selectedPlaylists.add(playlist) }

                when (bottomNavItems[page]) {

                    Screen.Songs -> Box(modifier = Modifier.fillMaxSize()) {
                        // --- AQUÍ PASAMOS LOS NUEVOS PARÁMETROS ---
                        SongsScreen(
                            onSongClick = { song, list ->
                                songList = list
                                playerManager.playSong(song, list)
                            },
                            hasBackgroundImage = hasBackgroundImage,
                            searchQuery = searchQuery,
                            selectedSongs = selectedSongs,
                            onToggleSelection = onToggleSong,
                            favoriteIds = favoriteIds,
                            onToggleFavorite = { song ->
                                favoritesRepo.toggleFavorite(song.id)
                                favoriteIds = favoritesRepo.getAllFavoriteIds()
                                val intent = android.content.Intent("com.music.musicflame.FAVORITES_CHANGED")
                                intent.setPackage(packageName)
                                sendBroadcast(intent)
                            },
                            syncedFileNames = syncedFileNames,
                            selectionModeActive = manualSongSelectionMode,
                            onToggleSelectionModeButton = { manualSongSelectionMode = !manualSongSelectionMode },
                            patchTrigger = songsPatchTrigger,
                            pendingPatches = pendingSongPatches,
                            lyricsRefreshTrigger = lyricsRefreshTrigger,
                            currentPlayingSongId = currentSong?.id
                        )

                    }

                    Screen.Youtube -> {
                        // Modo elegido con pulsación larga en la pestaña (YoutubeModeSheet)
                        val youtubeMode = com.music.musicflame.data.YoutubeSettings.get(context).mode
                        val playDownloaded: (String, String, Long, String) -> Unit = { title, artist, durationMs, uri ->
                            val song = Song(
                                id = MainActivity.EXTERNAL_SONG_ID_BASE - kotlin.math.abs(uri.hashCode().toLong()),
                                title = title,
                                artist = artist,
                                album = if (youtubeMode == com.music.musicflame.data.YoutubeSettings.MODE_MUSIC) "YouTube Music" else "YouTube",
                                duration = durationMs,
                                path = uri
                            )
                            songList = listOf(song)
                            playerManager.playSong(song, listOf(song))
                        }
                        if (youtubeMode == com.music.musicflame.data.YoutubeSettings.MODE_MUSIC) {
                            YoutubeMusicScreen(
                                hasBackgroundImage = hasBackgroundImage,
                                isActive = pagerState.settledPage == page && !showSettings && !showTogether,
                                onPlayDownloaded = playDownloaded
                            )
                        } else {
                            YoutubeScreen(
                                hasBackgroundImage = hasBackgroundImage,
                                isActive = pagerState.settledPage == page && !showSettings && !showTogether,
                                onPlayDownloaded = playDownloaded
                            )
                        }
                    }

                    Screen.Playlists -> if (selectedPlaylist != null) {
                        PlaylistDetailScreen(
                            playlist = requireNotNull(selectedPlaylist) { "selectedPlaylist es null" },
                            kind = selectedPlaylistKind,
                            onBack = { selectedPlaylist = null },
                            onSongClick = { song, list -> songList = list; playerManager.playSong(song, list, selectedPlaylist?.id, selectedPlaylistKind) },
                            hasBackgroundImage = hasBackgroundImage,
                            selectedSongs = selectedSongs,
                            onToggleSelection = onToggleSong,
                            selectionModeActive = manualSongSelectionMode,
                            onToggleSelectionModeButton = { manualSongSelectionMode = !manualSongSelectionMode },
                            currentPlayingSongId = currentSong?.id
                        )
                    } else PlaylistsScreen(
                        onPlaylistClick = { playlist, kind -> selectedPlaylist = playlist; selectedPlaylistKind = kind },
                        onImportClick = { importM3ULauncher.launch("audio/x-mpegurl") },
                        onChangeCoverClick = { playlistId -> selectedPlaylistForCover = playlistId; pickImageLauncher.launch("image/*") },
                        hasBackgroundImage = hasBackgroundImage,
                        selectedPlaylists = selectedPlaylists,
                        onToggleSelection = onTogglePlaylist,
                        selectionModeActive = manualPlaylistSelectionMode,
                        onToggleSelectionModeButton = { manualPlaylistSelectionMode = !manualPlaylistSelectionMode },
                        playlistsRefreshTrigger = playlistsRefreshTrigger
                    )
                    Screen.Mix -> MixScreen(onSongClick = { song, list -> songList = list; playerManager.playSong(song, list) }, onPlayMoments = { list, clips, startIndex -> songList = list; playerManager.playHighlights(list, clips, startIndex) }, hasBackgroundImage = hasBackgroundImage, selectedSongs = selectedSongs, onToggleSelection = onToggleSong, currentPlayingSongId = currentSong?.id, isScreenVisible = bottomNavItems[pagerState.currentPage] == Screen.Mix)
                    Screen.Album -> AlbumScreen(
                        hasBackgroundImage = hasBackgroundImage,
                        selectedAlbum = selectedAlbum,
                        onAlbumClick = { selectedAlbum = it },
                        selectedArtist = selectedArtist,
                        onArtistClick = { selectedArtist = it },
                        selectedGenre = selectedGenre,
                        onGenreClick = { selectedGenre = it },
                        // Álbum/Artista/Género: son "listas" -> habilitan Repetir todo y Mezclar y repetir todo.
                        onPlaySong = { song, list -> songList = list; playerManager.playSong(song, list, fromListContext = true) },
                        together = togetherManager,
                        selectedSongs = selectedSongs,
                        onToggleSelection = onToggleSong,
                        selectionModeActive = manualSongSelectionMode,
                        onToggleSelectionModeButton = { manualSongSelectionMode = !manualSongSelectionMode },
                        currentPlayingSongId = currentSong?.id
                    )
                    Screen.Ai -> com.music.musicflame.ui.screens.AiChatScreen(
                        nowPlayingLabel = currentSong?.let { "${it.title} - ${it.artist}" },
                        // Los términos de la IA salen al ENTRAR a la pantalla, no al abrir la app
                        // (el pager mantiene todas las pantallas compuestas).
                        isActive = pagerState.settledPage == page && !showSettings && !showTogether,
                        hasBackgroundImage = hasBackgroundImage,
                        nowPlayingSongId = currentSong?.id,
                        onPlaySong = { song, list -> songList = list; playerManager.playSong(song, list) },
                        onPlaylistsChanged = { playlistsRefreshTrigger++ },
                        modifier = Modifier.consumeWindowInsets(innerPadding)
                    )
                    Screen.Trash -> TrashScreen(
                        onSongClick = { song, list -> songList = list; playerManager.playSong(song, list) },
                        hasBackgroundImage = hasBackgroundImage,
                        selectedSongs = selectedSongs,
                        onToggleSelection = onToggleSong
                    )
                    else -> {}
                }
            }
        }

    }
}
