package com.music.musicflame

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.data.*
import com.music.musicflame.navigation.bottomNavItems
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainBottomBar() {
    with(activity) {
        if (!(showTogether && togetherManager.chatScreenOpen)) {

            // Nombre de la sección activa (para mostrarlo encima de la barra)
            val currentLabel = stringResource(bottomNavItems[pagerState.currentPage].labelRes)

            Column(
                modifier = Modifier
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
                                // El mini-reproductor sí lleva padding lateral (16dp) y su propio clip
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(if (useRoundCornersState.value) 16.dp else 0.dp))
                        ) {
                            MiniPlayer(
                                currentSong = currentSong!!,
                                isPlaying = isPlaying,
                                playerManager = playerManager,
                                hasBackgroundImage = hasBackgroundImage,
                                onExpand = { showFullScreenPlayer = true },
                                onPlayPause = { playerManager.togglePlayPause() },
                                onSkipNext = { playerManager.skipNext() },
                                onSkipPrevious = { playerManager.skipPrevious() },
                                onSwipeDownToHide = { isMiniPlayerVisible = false }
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

                // ── Etiqueta de sección activa (espacio ganado por quitar el margen lateral) ──
                // Solo se muestra si la barra tiene fondo sólido o semitransparente (no flotante),
                // para no duplicar información. Es discreta: solo texto pequeño alineado a la izquierda.
                val navBarStyleValue = com.music.musicflame.ui.components.NavBarStyleHolder.state(settingsRepo).value

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Nombre de la sección: aparece/desaparece con animación al cambiar pantalla
                    val labelColor by animateColorAsState(
                        targetValue = MaterialTheme.colorScheme.primary,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "sectionLabelColor"
                    )
                    Text(
                        text = currentLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = labelColor.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                // ── Barra de navegación (edge-to-edge, sin margen lateral) ──
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (navBarStyleValue == com.music.musicflame.ui.components.NavBarStyle.CLASSIC) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // Sin padding top extra: el label de sección lo reemplaza
                                    .clip(
                                        // Solo esquinas superiores redondeadas en edge-to-edge
                                        // Las esquinas inferiores van rectas (pegadas al borde de pantalla)
                                        RoundedCornerShape(
                                            topStart = if (useRoundCornersState.value) 20.dp else 0.dp,
                                            topEnd = if (useRoundCornersState.value) 20.dp else 0.dp,
                                            bottomStart = 0.dp,
                                            bottomEnd = 0.dp
                                        )
                                    )
                                    .background(
                                        if (hasBackgroundImage)
                                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.70f)
                                        else
                                            MaterialTheme.colorScheme.surfaceContainer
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
                                        Row(modifier = Modifier.width(navItemWidth)) {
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
                                                icon = { Icon(screen.icon, stringResource(screen.labelRes)) },
                                                label = { Text(stringResource(screen.labelRes), maxLines = 1) }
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
                            if (navBarStyleValue.usesMotionBar) {
                                com.music.musicflame.ui.components.MotionNavBar(
                                    style = navBarStyleValue,
                                    items = bottomNavItems,
                                    selectedIndex = pagerState.currentPage,
                                    listState = navBarListState,
                                    roundCorners = useRoundCornersState.value,
                                    hasBackgroundImage = hasBackgroundImage,
                                    // Sin padding top: el label de sección ya separó visualmente
                                    modifier = Modifier,
                                    onItemClick = navItemClick
                                )
                            } else {
                                com.music.musicflame.ui.components.GlassNavBar(
                                    style = navBarStyleValue,
                                    items = bottomNavItems,
                                    selectedIndex = pagerState.currentPage,
                                    listState = navBarListState,
                                    roundCorners = useRoundCornersState.value,
                                    hasBackgroundImage = hasBackgroundImage,
                                    modifier = Modifier,
                                    onItemClick = navItemClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
