package com.music.musicflame

import com.music.musicflame.ui.icons.Icon
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.data.*
import com.music.musicflame.navigation.bottomNavItems
import com.music.musicflame.ui.components.longPressPassive
import com.music.musicflame.ui.screens.*
import com.music.musicflame.ui.theme.LocalAppPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainBottomBar() {
    with(activity) {
        if (!showWrapped && !(showTogether && togetherManager.chatScreenOpen)) {

            // El estilo Vinilo deja 24dp transparentes sobre su tarjeta (ahí asoma el disco).
            // Con los 8dp de arriba de la barra, se ve como una franja que corta el contenido.
            val vinylOverlap = if (currentSong != null && isMiniPlayerVisible &&
                com.music.musicflame.ui.screens.MiniPlayerStyleHolder.state(settingsRepo).value ==
                com.music.musicflame.ui.screens.MiniPlayerStyle.VINYL
            ) 32.dp else 0.dp

            Column(
                modifier = Modifier
                    // Reporta menos alto al Scaffold para que el contenido llegue hasta la
                    // tarjeta; la barra se dibuja en el mismo sitio de siempre.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val overlap = vinylOverlap.roundToPx().coerceAtMost(placeable.height)
                        layout(placeable.width, placeable.height - overlap) {
                            placeable.place(0, -overlap)
                        }
                    }
                    .fillMaxWidth()
                    // Sin padding lateral: la barra va de borde a borde
                    // El padding inferior es SOLO el inset del sistema (gestos o 3 botones),
                    // así la barra queda justo encima de ellos sin tocarlos.
                    .navigationBarsPadding()
                    .padding(top = 8.dp)
            ) {
                // ── MiniPlayer ──────────────────────────────────────────────
                if (currentSong != null) {
                    LaunchedEffect(currentSong?.id) { isMiniPlayerVisible = true }

                    AnimatedVisibility(
                        visible = isMiniPlayerVisible,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                // Sin padding ni clip aquí: el margen lateral (8dp) y la forma
                                // los pone el Card del MiniPlayer, así queda más ancho.
                        ) {
                            MiniPlayer(
                                currentSong = requireNotNull(currentSong) { "currentSong es null" },
                                isPlaying = isPlaying,
                                playerManager = playerManager,
                                hasBackgroundImage = hasBackgroundImage,
                                onExpand = { showFullScreenPlayer = true },
                                onPlayPause = { playerManager.togglePlayPause() },
                                onSkipNext = { playerManager.skipNext() },
                                onSkipPrevious = { playerManager.skipPrevious() },
                                onSwipeDownToHide = { isMiniPlayerVisible = false },
                                style = com.music.musicflame.ui.screens.MiniPlayerStyleHolder.state(settingsRepo).value
                            )
                        }
                    }

                    // Pestañita para volver a mostrar el mini-reproductor
                    AnimatedVisibility(visible = !isMiniPlayerVisible, enter = fadeIn(), exit = fadeOut()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clickable { isMiniPlayerVisible = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                            )
                        }
                    }
                }

                val navBarStyleValue = com.music.musicflame.ui.components.NavBarStyleHolder.state(settingsRepo).value
                // Pulsación larga en la pestaña YouTube: abre el selector de modo (YouTube / YouTube Music)
                val haptic = LocalHapticFeedback.current
                val youtubeRoute = com.music.musicflame.navigation.Screen.Youtube.route
                // Ícono de la pestaña YouTube según el modo elegido (YouTube / YouTube Music)
                val ytMusicMode = YoutubeSettings.get(androidx.compose.ui.platform.LocalContext.current).mode == YoutubeSettings.MODE_MUSIC
                val tabIcon: (com.music.musicflame.navigation.Screen) -> androidx.compose.ui.graphics.vector.ImageVector = { sc ->
                    if (sc.route == youtubeRoute && ytMusicMode) androidx.compose.material.icons.Icons.Filled.LibraryMusic else sc.icon
                }
                val openYoutubeSheet: () -> Unit = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showYoutubeModeSheet = true
                }
                // Color de la barra clásica: ranura "Barra inferior" de la paleta (o surfaceContainer, como siempre)
                val navExtras = LocalAppPalette.current
                val navBarColor = if (navExtras.navBar.isSpecified) navExtras.navBar else MaterialTheme.colorScheme.surfaceContainer

                // ── Barra de navegación (edge-to-edge, sin margen lateral) ──
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (navBarStyleValue == com.music.musicflame.ui.components.NavBarStyle.CLASSIC) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // Barra cuadrada: sin redondeo en ningún estilo
                                    .background(
                                        if (hasBackgroundImage)
                                            navBarColor.copy(alpha = navBarColor.alpha * 0.70f)
                                        else
                                            navBarColor
                                    )
                            ) {
                                val navItemWidth = maxWidth / com.music.musicflame.ui.components.NAV_VISIBLE_ITEMS.toFloat()
                                androidx.compose.foundation.lazy.LazyRow(
                                    state = navBarListState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    itemsIndexed(bottomNavItems) { index, screen ->
                                        Row(
                                            modifier = Modifier
                                                .width(navItemWidth)
                                                .then(
                                                    if (screen.route == youtubeRoute)
                                                        Modifier.longPressPassive(openYoutubeSheet)
                                                    else Modifier
                                                )
                                        ) {
                                            NavigationBarItem(
                                                selected = pagerState.currentPage == index,
                                                onClick = {
                                                    selectedPlaylist = null
                                                    selectedAlbum = null
                                                    selectedArtist = null
                                                    selectedGenre = null
                                                    showSettings = false
                                                    showTogether = false
                                                    isSearchActive = false
                                                    searchQuery = ""
                                                    selectedSongs.clear(); manualSongSelectionMode = false
                                                    selectedPlaylists.clear(); manualPlaylistSelectionMode = false
                                                    coroutineScope.launch { pagerState.animateScrollToPage(index) }
                                                },
                                                icon = { Icon(tabIcon(screen), stringResource(screen.labelRes)) },
                                                label = { Text(stringResource(screen.labelRes), maxLines = 1) },
                                                // Íconos inactivos legibles si la barra tiene un color propio
                                                colors = if (navExtras.navContent.isSpecified) {
                                                    NavigationBarItemDefaults.colors(
                                                        unselectedIconColor = navExtras.navContent.copy(alpha = 0.75f),
                                                        unselectedTextColor = navExtras.navContent.copy(alpha = 0.75f)
                                                    )
                                                } else NavigationBarItemDefaults.colors()
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val navItemClick: (Int) -> Unit = { index ->
                                selectedPlaylist = null
                                selectedAlbum = null
                                selectedArtist = null
                                selectedGenre = null
                                showSettings = false
                                showTogether = false
                                isSearchActive = false
                                searchQuery = ""
                                selectedSongs.clear(); manualSongSelectionMode = false
                                selectedPlaylists.clear(); manualPlaylistSelectionMode = false
                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                            }
                            if (navBarStyleValue == com.music.musicflame.ui.components.NavBarStyle.MUSICFLAME) {
                                com.music.musicflame.ui.components.FlameNavBar(
                                    items = bottomNavItems,
                                    selectedIndex = pagerState.currentPage,
                                    listState = navBarListState,
                                    hasBackgroundImage = hasBackgroundImage,
                                    onItemClick = navItemClick,
                                    longClickRoute = youtubeRoute,
                                    onItemLongClick = { openYoutubeSheet() },
                                    iconFor = tabIcon
                                )
                            } else if (navBarStyleValue.usesMotionBar) {
                                com.music.musicflame.ui.components.MotionNavBar(
                                    style = navBarStyleValue,
                                    items = bottomNavItems,
                                    selectedIndex = pagerState.currentPage,
                                    listState = navBarListState,
                                    roundCorners = false, // barra cuadrada
                                    hasBackgroundImage = hasBackgroundImage,
                                    modifier = Modifier,
                                    onItemClick = navItemClick,
                                    longClickRoute = youtubeRoute,
                                    onItemLongClick = { openYoutubeSheet() },
                                    iconFor = tabIcon
                                )
                            } else {
                                com.music.musicflame.ui.components.GlassNavBar(
                                    style = navBarStyleValue,
                                    items = bottomNavItems,
                                    selectedIndex = pagerState.currentPage,
                                    listState = navBarListState,
                                    roundCorners = false, // barra cuadrada
                                    hasBackgroundImage = hasBackgroundImage,
                                    modifier = Modifier,
                                    onItemClick = navItemClick,
                                    longClickRoute = youtubeRoute,
                                    onItemLongClick = { openYoutubeSheet() },
                                    iconFor = tabIcon
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
