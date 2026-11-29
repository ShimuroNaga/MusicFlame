package com.music.musicflame

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.musicflame.data.*
import com.music.musicflame.navigation.bottomNavItems
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainBottomBar() {
    with(activity) {
        if (!(showTogether && togetherManager.chatScreenOpen)) {
          Column(
              modifier = Modifier
                  .fillMaxWidth()
                  // Reserva EXACTAMENTE el inset real de la barra de navegación
                  // del sistema (gestos, 3 botones tipo Honor/EMUI, lo que sea).
                  // Esto va primero (más "afuera") para que sea lo único que
                  // separa la barra de los botones físicos/virtuales del sistema.
                  .navigationBarsPadding()
                  // Aire visual solo arriba y a los lados; el bottom ya lo puso
                  // navigationBarsPadding de sobra, así que no se suma dos veces.
                  .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 0.dp)
          ) {
              if (currentSong != null) {
                  // Reaparece automáticamente si cambia la canción, para no dejar "atrapado" al usuario
                  LaunchedEffect(currentSong?.id) { isMiniPlayerVisible = true }

                  AnimatedVisibility(
                      visible = isMiniPlayerVisible,
                      enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                      exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                  ) {
                      Box(
                          modifier = Modifier
                              .fillMaxWidth()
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

                  // Pestañita para volver a mostrar el mini-reproductor si lo ocultaste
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

              // Barra deslizable: con 6 pantallas ya no caben todas a la vez, así que se
              // muestran 5 y el resto se alcanza deslizando (en cualquier dirección,
              // con inercia, como el selector de íconos). Siempre se centra sola en la
              // pantalla activa, también cuando cambias de pantalla deslizando el contenido.
              val navBarStyleValue = com.music.musicflame.ui.components.NavBarStyleHolder.state(settingsRepo).value
              Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
              Box(modifier = Modifier.weight(1f)) {
              if (navBarStyleValue == com.music.musicflame.ui.components.NavBarStyle.CLASSIC) {
              BoxWithConstraints(
                  modifier = Modifier
                      .fillMaxWidth()
                      .padding(top = 8.dp)
                      .clip(RoundedCornerShape(if (useRoundCornersState.value) 24.dp else 0.dp))
                      .background(if (hasBackgroundImage) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.70f) else MaterialTheme.colorScheme.surfaceContainer)
              ) {
                  val navItemWidth = maxWidth / com.music.musicflame.ui.components.NAV_VISIBLE_ITEMS.toFloat()
                  androidx.compose.foundation.lazy.LazyRow(
                      state = navBarListState,
                      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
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
                          modifier = Modifier.padding(top = 8.dp),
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
                          modifier = Modifier.padding(top = 8.dp),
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
