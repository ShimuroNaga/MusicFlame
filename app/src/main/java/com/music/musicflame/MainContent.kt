package com.music.musicflame

import com.music.musicflame.ui.components.SplashOverlay
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.os.Build.VERSION.SDK_INT
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil.compose.AsyncImage
import androidx.compose.foundation.Image
import com.music.musicflame.ui.components.decodeStartupBackground
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*
import com.music.musicflame.ui.theme.MusicFlameTheme
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.music.musicflame.ui.screens.onboarding.OnboardingScreen
import com.music.musicflame.R

/** Raíz de la UI de Compose: lo que antes estaba dentro de setContent en MainActivity. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainContent(activity: MainActivity) {
    MusicFlameTheme {
        val state = rememberMainState(activity)
        // Solo al abrir la app: al recrear la actividad (idioma, tema) no se repite.
        var showSplash by rememberSaveable { mutableStateOf(true) }
        Box(modifier = Modifier.fillMaxSize()) {
            state.MainRoot()
            if (showSplash || state.replaySplash) {
                SplashOverlay(onFinished = { showSplash = false; state.replaySplash = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainRoot() {
    with(activity) {
        MainEffects()

        CompositionLocalProvider(LocalUseRoundCorners provides useRoundCornersState.value, LocalAlbumArtShape provides albumArtShapeState.value, LocalCustomCoverDesign provides customCoverDesignState.value, LocalAlbumGridColumns provides albumGridColumnsState.value) {
            // El gesto/botón "atrás" del sistema también cierra stringResource(R.string.main_together)
            // (la sala sigue activa en segundo plano; solo se cierra la pantalla).
            BackHandler(enabled = showWrapped && !showFullScreenPlayer) { showWrapped = false }
            BackHandler(enabled = showTogether && !showFullScreenPlayer && !isAnySelectionMode) {
                showTogether = false
            }
            BackHandler(enabled = showFullScreenPlayer || isAnySelectionMode) {
                if (showFullScreenPlayer) showFullScreenPlayer = false
                else {
                    selectedSongs.clear(); manualSongSelectionMode = false
                    selectedPlaylists.clear(); manualPlaylistSelectionMode = false
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {

                if (hasBackgroundImage) {
                    // Fondo ya decodificado para el PRIMER frame: AsyncImage decodifica en segundo
                    // plano y, mientras tanto, solo se veía el fondo negro del tema (destello de
                    // < 1 s al abrir la app). Se dibuja debajo del AsyncImage y se quita cuando
                    // Coil termina de cargar (bgReady).
                    val bgSource = playerGifUri.value ?: backgroundImageUri.value
                    var bgReady by remember(bgSource) { mutableStateOf(false) }
                    val startupBg = remember(bgSource) {
                        bgSource?.let {
                            val dm = context.resources.displayMetrics
                            decodeStartupBackground(context, it, dm.widthPixels, dm.heightPixels)
                        }
                    }
                    if (!bgReady && startupBg != null) {
                        Image(bitmap = startupBg, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    if (playerGifUri.value != null) {
                        AsyncImage(model = ImageRequest.Builder(context).data(playerGifUri.value).decoderFactory(if (SDK_INT >= 28) ImageDecoderDecoder.Factory() else GifDecoder.Factory()).build(), contentDescription = stringResource(R.string.main_background), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onSuccess = { bgReady = true }, onError = { bgReady = true })
                    } else {
                        AsyncImage(model = backgroundImageUri.value, contentDescription = stringResource(R.string.main_background), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onSuccess = { bgReady = true }, onError = { bgReady = true })
                    }

                    val brightness = bgBrightness.floatValue
                    if (brightness != 0f) Box(modifier = Modifier.fillMaxSize().background(if (brightness < 0) Color.Black.copy(alpha = abs(brightness)) else Color.White.copy(alpha = brightness)))
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.2f)))
                }

                // Mostrar cuadro de nueva versión si el estado es true
                if (showUpdateDialog) {
                    UpdateDialog(
                        newVersion = latestVersionTag,
                        hasBackgroundImage = hasBackgroundImage,
                        onConfirm = {
                            showUpdateDialog = false
                            downloadApk(context, latestReleaseUrl, "MusicFlame_$latestVersionTag.apk")
                        },
                        onDismiss = {
                            showUpdateDialog = false
                            coroutineScope.launch {
                                updatePreferences.saveIgnoredVersion(latestVersionTag)
                            }
                        }
                    )
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    topBar = { MainTopBar() },
                    bottomBar = { MainBottomBar() }
                ) { innerPadding ->
                    MainScreens(innerPadding)
                    MainDialogs()
                }

                AnimatedVisibility(
                    visible = showFullScreenPlayer,
                    enter = slideInVertically(initialOffsetY = { fullHeight -> fullHeight }),
                    exit = slideOutVertically(targetOffsetY = { fullHeight -> fullHeight })
                ) {
                    val playerSong = currentSong
                    if (playerSong != null) {
                        FullScreenPlayer(
                            song = playerSong, songList = songList, playerManager = playerManager, isPlaying = isPlaying, isFavorite = favoriteIds.contains(playerSong.id),
                            onCollapse = { showFullScreenPlayer = false }, onPlayPause = { playerManager.togglePlayPause() },
                            onToggleFavorite = {
                                favoritesRepo.toggleFavorite(playerSong.id)
                                favoriteIds = favoritesRepo.getAllFavoriteIds()
                                val intent = android.content.Intent("com.music.musicflame.FAVORITES_CHANGED")
                                intent.setPackage(packageName)
                                sendBroadcast(intent)
                            },
                            onSkipNext = { playerManager.skipNext() }, onSkipPrevious = { playerManager.skipPrevious() }, onAddToPlaylist = { songToAddToPlaylist = currentSong; showAddToPlaylist = true },
                            hasBackgroundImage = hasBackgroundImage,
                            onLyricsChanged = { lyricsRefreshTrigger++ },
                            onSongListChange = { songList = it }
                        )
                    }
                }

                // --- Wrapped automático: primera apertura de la app en abril/julio/octubre/diciembre ---
                androidx.compose.runtime.LaunchedEffect(showOnboarding) {
                    if (showOnboarding) return@LaunchedEffect
                    val key = com.music.musicflame.wrapped.WrappedAutoOpen.pendingKey(activity) ?: return@LaunchedEffect
                    var waited = 0
                    while (com.music.musicflame.data.SongLibraryHolder.songs.isEmpty() && waited < 50) {
                        kotlinx.coroutines.delay(200); waited++
                    }
                    val data = activity.wrappedVm.reload()
                    if (data.totalPlays > 0) {
                        com.music.musicflame.wrapped.WrappedAutoOpen.markShown(activity, key)
                        showWrapped = true
                    }
                }

                // --- Onboarding de primer uso: cubre toda la pantalla hasta completarse ---
                if (showOnboarding) {
                    OnboardingScreen(
                        isUserSignedIn = isUserLoggedIn,
                        userName = userName,
                        onSignInClick = { signInLauncher.launch(googleSignInClient.signInIntent) },
                        onFinished = {
                            showOnboarding = false
                            // El onboarding guarda la forma/diseño de carátula directo en las prefs:
                            // se vuelven a leer para que se apliquen sin reiniciar la app.
                            albumArtShapeState.value = settingsRepo.getAlbumArtShape()
                            customCoverDesignState.value = settingsRepo.getActiveCoverDesign()
                        }
                    )
                }
            }
        }
    }
}
