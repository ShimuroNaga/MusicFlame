package com.music.musicflame.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.data.FavoritesRepository
import com.music.musicflame.data.Playlist
import com.music.musicflame.data.PlaylistKind
import com.music.musicflame.data.PlaylistRepository
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.data.SmartPlaylistIds
import com.music.musicflame.data.TrashRepository
import com.music.musicflame.data.buildMostPlayedPlaylist
import com.music.musicflame.data.buildNeverPlayedPlaylist
import com.music.musicflame.data.loadSongsFromDevice
import com.music.musicflame.ui.components.AlbumArt
import com.music.musicflame.ui.theme.LocalAppPalette
import com.music.musicflame.ui.theme.LocalAppTextColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.music.musicflame.R

fun formatPlaylistDuration(ms: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(ms)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(ms) % 60
    return if (hours > 0) {
        "$hours h $minutes min"
    } else {
        "$minutes min"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlaylistsScreen(
    modifier: Modifier = Modifier,
    onPlaylistClick: (Playlist, PlaylistKind) -> Unit = { _, _ -> },
    onImportClick: () -> Unit = {},
    onChangeCoverClick: (String) -> Unit = {},
    hasBackgroundImage: Boolean = false,
    selectedPlaylists: List<Playlist> = emptyList(),
    onToggleSelection: (Playlist) -> Unit = {},
    // --- MODO DE SELECCIÓN POR TAP (sin necesidad de mantener presionado) ---
    selectionModeActive: Boolean = false,
    onToggleSelectionModeButton: () -> Unit = {},
    // Se incrementa desde afuera (ej. tras renombrar una playlist desde la selección
    // múltiple) para forzar una relectura de playlistRepo sin esperar a un pull-to-refresh.
    playlistsRefreshTrigger: Int = 0
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val playlistRepo = remember { PlaylistRepository(context) }
    val favoritesRepo = remember { FavoritesRepository(context) }
    val settingsRepo = remember { SettingsRepository(context) }
    LaunchedEffect(Unit) { com.music.musicflame.data.SongLibraryHolder.ensureLoaded(context) }

    val isSelectionMode = selectedPlaylists.isNotEmpty() || selectionModeActive

    val playlists = remember { mutableStateListOf<Playlist>() }
    val displayPlaylists = remember { mutableStateListOf<Playlist>() }
    val showCreateDialog = remember { mutableStateOf(false) }
    val isRefreshing = remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    val sortType = remember { mutableStateOf(PlaylistSortType.DATE_CREATED) }
    val showSortMenu = remember { mutableStateOf(false) }
    val favoriteCount = remember { mutableStateOf(0) }
    val defaultPlaylistsExpandedState = remember { mutableStateOf<Boolean>(settingsRepo.isDefaultPlaylistsExpanded()) }
    var defaultPlaylistsExpanded by defaultPlaylistsExpandedState
    // --- Playlists inteligentes: se recalculan al entrar y en cada "pull to refresh" ---
    val mostPlayedPlaylist = remember { mutableStateOf(Playlist(SmartPlaylistIds.MOST_PLAYED, composeResources.getString(R.string.pl_most_played), emptyList(), isDefault = true)) }
    val neverPlayedPlaylist = remember { mutableStateOf(Playlist(SmartPlaylistIds.NEVER_PLAYED, composeResources.getString(R.string.pl_never_played), emptyList(), isDefault = true)) }

    val isRounded = LocalUseRoundCorners.current
    val fabRadius = if (isRounded) 16.dp else 0.dp
    val dialogRadius = if (isRounded) 28.dp else 0.dp
    val textFieldRadius = if (isRounded) 4.dp else 0.dp
    val defaultPlaylistsHeaderRadius = if (isRounded) 16.dp else 0.dp

    val playlistToExport = remember { mutableStateOf<Playlist?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri: Uri? ->
        val playlist = playlistToExport.value
        if (uri != null && playlist != null) {
            scope.launch {
                try {
                    val allSongs = com.music.musicflame.data.SongLibraryHolder.songs
                    context.contentResolver.openOutputStream(uri).use { outputStream ->
                        if (outputStream != null) {
                            BufferedWriter(OutputStreamWriter(outputStream)).use { writer ->
                                writer.write("#EXTM3U\n")
                                playlist.songIds.forEach { id ->
                                    val song = allSongs.find { it.id == id }
                                    if (song != null) {
                                        val durationInSeconds = song.duration / 1000
                                        writer.write("#EXTINF:$durationInSeconds,${song.artist} - ${song.title}\n")
                                        writer.write("${song.path}\n")
                                    }
                                }
                            }
                        }
                    }
                    Toast.makeText(context, composeResources.getString(R.string.pl_exported), Toast.LENGTH_SHORT).show()
                } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                    Toast.makeText(context, composeResources.getString(R.string.pl_export_error), Toast.LENGTH_LONG).show()
                } finally {
                    playlistToExport.value = null
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        playlists.clear()
        playlists.addAll(playlistRepo.getPlaylists())
        favoriteCount.value = favoritesRepo.getAllFavoriteIds().size
        mostPlayedPlaylist.value = buildMostPlayedPlaylist(context)
        neverPlayedPlaylist.value = buildNeverPlayedPlaylist(context)
        displayPlaylists.clear()
        displayPlaylists.addAll(playlists)
    }

    // Al volver a esta pantalla (p. ej. tras cerrar el asistente de voz, que pudo crear o editar playlists) se relee la lista.
    val resumeTick = remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeTick.value++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(playlistsRefreshTrigger, resumeTick.value) {
        if (playlistsRefreshTrigger > 0 || resumeTick.value > 0) {
            playlists.clear()
            playlists.addAll(playlistRepo.getPlaylists())
            displayPlaylists.clear()
            displayPlaylists.addAll(
                when (sortType.value) {
                    PlaylistSortType.DATE_CREATED -> playlists
                    PlaylistSortType.A_Z -> playlists.sortedBy { it.name }
                    PlaylistSortType.Z_A -> playlists.sortedByDescending { it.name }
                }
            )
        }
    }

    LaunchedEffect(sortType.value, playlists.size) {
        displayPlaylists.clear()
        displayPlaylists.addAll(
            when (sortType.value) {
                PlaylistSortType.DATE_CREATED -> playlists
                PlaylistSortType.A_Z -> playlists.sortedBy { it.name }
                PlaylistSortType.Z_A -> playlists.sortedByDescending { it.name }
            }
        )
    }

    // --- Mostrar/ocultar los botones inferiores según la dirección del scroll ---
    // Misma lógica que en SongScreen: scroll hacia abajo los oculta, hacia arriba reaparecen.
    val listState = rememberLazyListState()
    var bottomButtonsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val scrollingUp = if (index != previousIndex) index < previousIndex else offset < previousOffset
                val scrollingDown = if (index != previousIndex) index > previousIndex else offset > previousOffset
                if (scrollingDown) bottomButtonsVisible = false
                if (scrollingUp) bottomButtonsVisible = true
                previousIndex = index
                previousOffset = offset
            }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == "com.music.musicflame.FAVORITES_CHANGED") {
                    favoriteCount.value = favoritesRepo.getAllFavoriteIds().size
                }
            }
        }
        val filter = IntentFilter("com.music.musicflame.FAVORITES_CHANGED")

        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        // Ya vive dentro del Scaffold principal (que reserva status/nav bar). Sin esto
        // reserva la status bar otra vez y deja un hueco vacío arriba de las playlists.
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            PullToRefreshBox(
                isRefreshing = isRefreshing.value,
                onRefresh = {
                    scope.launch {
                        isRefreshing.value = true
                        delay(800)
                        playlists.clear()
                        playlists.addAll(playlistRepo.getPlaylists())
                        favoriteCount.value = favoritesRepo.getAllFavoriteIds().size
                        mostPlayedPlaylist.value = buildMostPlayedPlaylist(context)
                        neverPlayedPlaylist.value = buildNeverPlayedPlaylist(context)
                        displayPlaylists.clear()
                        displayPlaylists.addAll(
                            when (sortType.value) {
                                PlaylistSortType.DATE_CREATED -> playlists
                                PlaylistSortType.A_Z -> playlists.sortedBy { it.name }
                                PlaylistSortType.Z_A -> playlists.sortedByDescending { it.name }
                            }
                        )
                        isRefreshing.value = false
                    }
                },
                state = pullState,
                modifier = Modifier
                    .fillMaxSize(),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullState,
                        isRefreshing = isRefreshing.value,
                        color = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item { Spacer(modifier = Modifier.height(8.dp)) }

                    item {
                        PlaylistsScreenSeccion9(defaultPlaylistsHeaderRadius, defaultPlaylistsExpandedState, settingsRepo, hasBackgroundImage, favoritesRepo, favoriteCount, onPlaylistClick, onChangeCoverClick, selectedPlaylists, selectionModeActive, onToggleSelection, mostPlayedPlaylist, neverPlayedPlaylist)
                    }

                    if (displayPlaylists.isEmpty()) {
                        item {
                            PlaylistsScreenSeccion4()
                        }
                    }

                    items(displayPlaylists, key = { it.id }) { playlist ->
                        PlaylistsScreenSeccion6(playlist, onPlaylistClick, onChangeCoverClick, playlistRepo, hasBackgroundImage, selectedPlaylists, selectionModeActive, onToggleSelection)
                    }

                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }

            // --- GRUPO IZQUIERDO: seleccionar (checklist) y ordenar ---
            AnimatedVisibility(
                visible = !isSelectionMode && bottomButtonsVisible,
                modifier = Modifier.align(Alignment.BottomStart),
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                PlaylistsScreenSeccion1(onToggleSelectionModeButton, fabRadius, showSortMenu, sortType)
            }

            // --- GRUPO DERECHO: nueva playlist e importar (al mismo nivel que el grupo izquierdo) ---
            AnimatedVisibility(
                visible = !isSelectionMode && bottomButtonsVisible,
                modifier = Modifier.align(Alignment.BottomEnd),
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                PlaylistsScreenSeccion3(showCreateDialog, fabRadius, onImportClick)
            }
        }
    }

    if (showCreateDialog.value) {
        val name = remember { mutableStateOf("") }
        PlaylistsScreenSeccion2(dialogRadius, showCreateDialog, name, textFieldRadius, playlistRepo, playlists, displayPlaylists, sortType)
    }
}

@Composable
private fun PlaylistsScreenSeccion9(
    defaultPlaylistsHeaderRadius: androidx.compose.ui.unit.Dp,
    defaultPlaylistsExpandedState: androidx.compose.runtime.MutableState<Boolean>,
    settingsRepo: SettingsRepository,
    hasBackgroundImage: Boolean,
    favoritesRepo: FavoritesRepository,
    favoriteCount: androidx.compose.runtime.MutableState<Int>,
    onPlaylistClick: (Playlist, PlaylistKind) -> Unit,
    onChangeCoverClick: (String) -> Unit,
    selectedPlaylists: List<Playlist>,
    selectionModeActive: Boolean,
    onToggleSelection: (Playlist) -> Unit,
    mostPlayedPlaylist: androidx.compose.runtime.MutableState<Playlist>,
    neverPlayedPlaylist: androidx.compose.runtime.MutableState<Playlist>,
) {
    var defaultPlaylistsExpanded by defaultPlaylistsExpandedState
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(defaultPlaylistsHeaderRadius))
                .combinedClickable(
                    onClick = {
                        defaultPlaylistsExpanded = !defaultPlaylistsExpanded
                        settingsRepo.saveDefaultPlaylistsExpanded(defaultPlaylistsExpanded)
                    },
                    onLongClick = {}
                )
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.pl_default_playlists),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppTextColor.current
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (defaultPlaylistsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (defaultPlaylistsExpanded) stringResource(R.string.pl_collapse) else stringResource(R.string.pl_expand),
                tint = LocalAppTextColor.current
            )
        }

        // Las playlists predeterminadas (favoritos, más sonadas, por descubrir)
        // dependen de la biblioteca: mientras el primer escaneo no termina se
        // muestran como skeleton en vez de tarjetas con 0 canciones.
        val libraryLoaded = com.music.musicflame.data.SongLibraryHolder.isLoaded
        if (defaultPlaylistsExpanded && !libraryLoaded) {
            com.music.musicflame.ui.components.ShimmerHost {
                PlaylistsScreenSeccion5(hasBackgroundImage)
            }
        }

        PlaylistsScreenSeccion8(defaultPlaylistsExpanded, favoritesRepo, favoriteCount, onPlaylistClick, onChangeCoverClick, hasBackgroundImage, selectedPlaylists, selectionModeActive, onToggleSelection, mostPlayedPlaylist, settingsRepo, neverPlayedPlaylist)
    }
}

@Composable
private fun PlaylistsScreenSeccion8(
    defaultPlaylistsExpanded: Boolean,
    favoritesRepo: FavoritesRepository,
    favoriteCount: androidx.compose.runtime.MutableState<Int>,
    onPlaylistClick: (Playlist, PlaylistKind) -> Unit,
    onChangeCoverClick: (String) -> Unit,
    hasBackgroundImage: Boolean,
    selectedPlaylists: List<Playlist>,
    selectionModeActive: Boolean,
    onToggleSelection: (Playlist) -> Unit,
    mostPlayedPlaylist: androidx.compose.runtime.MutableState<Playlist>,
    settingsRepo: SettingsRepository,
    neverPlayedPlaylist: androidx.compose.runtime.MutableState<Playlist>,
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val libraryLoaded = com.music.musicflame.data.SongLibraryHolder.isLoaded
    val context = LocalContext.current
    val isSelectionMode = selectedPlaylists.isNotEmpty() || selectionModeActive
    AnimatedVisibility(
        visible = defaultPlaylistsExpanded && libraryLoaded,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Column(
            modifier = Modifier.padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val favoritesPlaylist = Playlist("favorites", composeResources.getString(R.string.pl_favorites), favoritesRepo.getAllFavoriteIds().toList(), customCoverUri = favoritesRepo.getCoverUri())
            PlaylistsScreenSeccion7(favoritesRepo, favoriteCount, onPlaylistClick, onChangeCoverClick, hasBackgroundImage, selectedPlaylists, selectionModeActive, onToggleSelection)
            PlaylistCard(
                playlist = mostPlayedPlaylist.value,
                songCount = mostPlayedPlaylist.value.songIds.size,
                kind = PlaylistKind.MOST_PLAYED,
                onPlaylistClick = { onPlaylistClick(it, PlaylistKind.MOST_PLAYED) },
                onChangeCoverClick = { onChangeCoverClick(SmartPlaylistIds.MOST_PLAYED) },
                onResetCoverClick = { settingsRepo.saveMostPlayedCoverUri("") },
                hasBackgroundImage = hasBackgroundImage,
                isSelected = selectedPlaylists.contains(mostPlayedPlaylist.value),
                isSelectionMode = isSelectionMode,
                onToggleSelection = { onToggleSelection(mostPlayedPlaylist.value) }
            )

            PlaylistCard(
                playlist = neverPlayedPlaylist.value,
                songCount = neverPlayedPlaylist.value.songIds.size,
                kind = PlaylistKind.NEVER_PLAYED,
                onPlaylistClick = { onPlaylistClick(it, PlaylistKind.NEVER_PLAYED) },
                onChangeCoverClick = { onChangeCoverClick(SmartPlaylistIds.NEVER_PLAYED) },
                onResetCoverClick = { settingsRepo.saveNeverPlayedCoverUri("") },
                hasBackgroundImage = hasBackgroundImage,
                isSelected = selectedPlaylists.contains(neverPlayedPlaylist.value),
                isSelectionMode = isSelectionMode,
                onToggleSelection = { onToggleSelection(neverPlayedPlaylist.value) }
            )
        }
    }
}

@Composable
private fun PlaylistsScreenSeccion7(
    favoritesRepo: FavoritesRepository,
    favoriteCount: androidx.compose.runtime.MutableState<Int>,
    onPlaylistClick: (Playlist, PlaylistKind) -> Unit,
    onChangeCoverClick: (String) -> Unit,
    hasBackgroundImage: Boolean,
    selectedPlaylists: List<Playlist>,
    selectionModeActive: Boolean,
    onToggleSelection: (Playlist) -> Unit,
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val favoritesPlaylist = Playlist("favorites", composeResources.getString(R.string.pl_favorites), favoritesRepo.getAllFavoriteIds().toList(), customCoverUri = favoritesRepo.getCoverUri())
    val isSelectionMode = selectedPlaylists.isNotEmpty() || selectionModeActive
    PlaylistCard(
        playlist = favoritesPlaylist,
        songCount = favoriteCount.value,
        kind = PlaylistKind.FAVORITES,
        onPlaylistClick = { onPlaylistClick(it, PlaylistKind.FAVORITES) },
        onChangeCoverClick = { onChangeCoverClick("favorites") },
        onResetCoverClick = { favoritesRepo.saveCoverUri("") },
        hasBackgroundImage = hasBackgroundImage,
        isSelected = selectedPlaylists.contains(favoritesPlaylist),
        isSelectionMode = isSelectionMode,
        onToggleSelection = { onToggleSelection(favoritesPlaylist) }
    )

}

@Composable
private fun PlaylistsScreenSeccion6(
    playlist: Playlist,
    onPlaylistClick: (Playlist, PlaylistKind) -> Unit,
    onChangeCoverClick: (String) -> Unit,
    playlistRepo: PlaylistRepository,
    hasBackgroundImage: Boolean,
    selectedPlaylists: List<Playlist>,
    selectionModeActive: Boolean,
    onToggleSelection: (Playlist) -> Unit,
) {
    val isSelectionMode = selectedPlaylists.isNotEmpty() || selectionModeActive
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        PlaylistCard(
            playlist = playlist,
            songCount = playlist.songIds.size,
            kind = PlaylistKind.REGULAR,
            onPlaylistClick = { onPlaylistClick(it, PlaylistKind.REGULAR) },
            onChangeCoverClick = onChangeCoverClick,
            onResetCoverClick = { playlistRepo.updatePlaylistCover(it, "") },
            hasBackgroundImage = hasBackgroundImage,
            isSelected = selectedPlaylists.contains(playlist),
            isSelectionMode = isSelectionMode,
            onToggleSelection = { onToggleSelection(playlist) }
        )
    }
}

@Composable
private fun PlaylistsScreenSeccion5(
    hasBackgroundImage: Boolean,
) {
    val isRounded = LocalUseRoundCorners.current
    Column(
        modifier = Modifier.padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(3) {
            com.music.musicflame.ui.components.SongRowSkeleton(
                cardRadius = if (isRounded) 16.dp else 0.dp,
                artRadius = if (isRounded) 8.dp else 0.dp,
                hasBackgroundImage = hasBackgroundImage
            )
        }
    }
}

@Composable
private fun PlaylistsScreenSeccion4(
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = LocalAppTextColor.current.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.pl_empty),
                color = LocalAppTextColor.current,
                fontWeight = FontWeight.Medium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
}

@Composable
private fun PlaylistsScreenSeccion3(
    showCreateDialog: androidx.compose.runtime.MutableState<Boolean>,
    fabRadius: androidx.compose.ui.unit.Dp,
    onImportClick: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(16.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExtendedFloatingActionButton(
            onClick = { showCreateDialog.value = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.pl_new)) },
            shape = RoundedCornerShape(fabRadius),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            elevation = FloatingActionButtonDefaults.elevation()
        )
        ExtendedFloatingActionButton(
            onClick = onImportClick,
            icon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
            text = { Text(stringResource(R.string.pl_import)) },
            shape = RoundedCornerShape(fabRadius),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            elevation = FloatingActionButtonDefaults.elevation()
        )
    }
}

@Composable
private fun PlaylistsScreenSeccion2(
    dialogRadius: androidx.compose.ui.unit.Dp,
    showCreateDialog: androidx.compose.runtime.MutableState<Boolean>,
    name: androidx.compose.runtime.MutableState<String>,
    textFieldRadius: androidx.compose.ui.unit.Dp,
    playlistRepo: PlaylistRepository,
    playlists: androidx.compose.runtime.snapshots.SnapshotStateList<Playlist>,
    displayPlaylists: androidx.compose.runtime.snapshots.SnapshotStateList<Playlist>,
    sortType: androidx.compose.runtime.MutableState<PlaylistSortType>,
) {
    AlertDialog(
        shape = RoundedCornerShape(dialogRadius),
        onDismissRequest = { showCreateDialog.value = false },
        title = { Text(stringResource(R.string.pl_new_playlist), fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name.value,
                onValueChange = { name.value = it },
                label = { Text(stringResource(R.string.ce_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(textFieldRadius)
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.value.isNotBlank()) {
                        playlistRepo.createPlaylist(name.value.trim())
                        playlists.clear()
                        playlists.addAll(playlistRepo.getPlaylists())
                        displayPlaylists.clear()
                        displayPlaylists.addAll(
                            when (sortType.value) {
                                PlaylistSortType.DATE_CREATED -> playlists
                                PlaylistSortType.A_Z -> playlists.sortedBy { it.name }
                                PlaylistSortType.Z_A -> playlists.sortedByDescending { it.name }
                            }
                        )
                        showCreateDialog.value = false
                    }
                }
            ) { Text(stringResource(R.string.pl_create)) }
        },
        dismissButton = {
            TextButton(onClick = { showCreateDialog.value = false }) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun PlaylistsScreenSeccion1(
    onToggleSelectionModeButton: () -> Unit,
    fabRadius: androidx.compose.ui.unit.Dp,
    showSortMenu: androidx.compose.runtime.MutableState<Boolean>,
    sortType: androidx.compose.runtime.MutableState<PlaylistSortType>,
) {
    Column(
        modifier = Modifier.padding(16.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FloatingActionButton(
            onClick = onToggleSelectionModeButton,
            shape = RoundedCornerShape(fabRadius),
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            elevation = FloatingActionButtonDefaults.elevation()
        ) {
            Icon(Icons.Filled.Checklist, contentDescription = stringResource(R.string.pl_select_playlists))
        }

        Box {
            FloatingActionButton(
                onClick = { showSortMenu.value = true },
                shape = RoundedCornerShape(fabRadius),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                elevation = FloatingActionButtonDefaults.elevation()
            ) {
                Icon(Icons.Filled.Sort, contentDescription = stringResource(R.string.sg_sort))
            }

            DropdownMenu(
                expanded = showSortMenu.value,
                onDismissRequest = { showSortMenu.value = false }
            ) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = sortType.value == PlaylistSortType.DATE_CREATED, onClick = { sortType.value = PlaylistSortType.DATE_CREATED; showSortMenu.value = false })
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.pl_sort_date_created), color = LocalAppTextColor.current)
                        }
                    },
                    onClick = { sortType.value = PlaylistSortType.DATE_CREATED; showSortMenu.value = false }
                )
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = sortType.value == PlaylistSortType.A_Z, onClick = { sortType.value = PlaylistSortType.A_Z; showSortMenu.value = false })
                            Spacer(Modifier.width(8.dp))
                            Text("A - Z", color = LocalAppTextColor.current)
                        }
                    },
                    onClick = { sortType.value = PlaylistSortType.A_Z; showSortMenu.value = false }
                )
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = sortType.value == PlaylistSortType.Z_A, onClick = { sortType.value = PlaylistSortType.Z_A; showSortMenu.value = false })
                            Spacer(Modifier.width(8.dp))
                            Text("Z - A", color = LocalAppTextColor.current)
                        }
                    },
                    onClick = { sortType.value = PlaylistSortType.Z_A; showSortMenu.value = false }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistCard(
    playlist: Playlist,
    songCount: Int,
    kind: PlaylistKind,
    onPlaylistClick: (Playlist) -> Unit,
    onChangeCoverClick: (String) -> Unit,
    onResetCoverClick: (String) -> Unit = {},
    hasBackgroundImage: Boolean = false,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onToggleSelection: () -> Unit = {}
) {
    val context = LocalContext.current
    val playlistRepo = remember { PlaylistRepository(context) }
    val showCoverDialog = remember { mutableStateOf(false) }
    // Las playlists inteligentes (Lo Más Sonado / Por Descubrir) sí pueden
    // llevar carátula personalizada, igual que Favoritos: si el usuario no
    // eligió ninguna, se cae al ícono fijo (fuego / brújula / corazón).
    val coverIsEditable = kind == PlaylistKind.REGULAR || kind == PlaylistKind.FAVORITES ||
        kind == PlaylistKind.MOST_PLAYED || kind == PlaylistKind.NEVER_PLAYED

    // Solo cuentan las canciones que de verdad se pueden reproducir: existen en la librería, no están en
    // la papelera y no se repiten. Antes se contaba playlist.songIds.size tal cual (ids huérfanos, de
    // la papelera o duplicados), por eso Playlists mostraba más canciones que la pantalla Canciones.
    remember { TrashRepository(context).ensureObservable(); true }
    val trashedIdsNow = TrashRepository.trashedIdsState
    val libraryIndex = com.music.musicflame.data.SongLibraryHolder.index
    val visibleSongs = remember(playlist.songIds, libraryIndex, trashedIdsNow) {
        val byId = libraryIndex.byId
        playlist.songIds.distinct().mapNotNull { id -> if (id in trashedIdsNow) null else byId[id] }
    }
    val shownCount = visibleSongs.size
    val totalDurationFormatted = remember(visibleSongs) {
        formatPlaylistDuration(visibleSongs.sumOf { it.duration })
    }

    val isRounded = LocalUseRoundCorners.current
    val albumArtShape = LocalAlbumArtShape.current
    val cardRadius = if (isRounded) 16.dp else 0.dp
    val albumRadius = if (isRounded) 8.dp else 0.dp
    val dialogRadius = if (isRounded) 28.dp else 0.dp

    val (specialContentColor, containerColor) = playlistCardColors(kind, isSelected, hasBackgroundImage)
    val customCards = LocalAppPalette.current.isCustom

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .combinedClickable(
                onClick = { if (isSelectionMode) onToggleSelection() else onPlaylistClick(playlist) },
                onLongClick = { onToggleSelection() }
            ),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(cardRadius),
        elevation = if (hasBackgroundImage || isSelected) CardDefaults.cardElevation(0.dp) else CardDefaults.cardElevation(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = if (!isSelected) {
                    Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(albumRadius))
                        .combinedClickable(
                            onClick = { },
                            onLongClick = { if (!isSelectionMode && coverIsEditable) showCoverDialog.value = true }
                        )
                } else {
                    Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(albumRadius))
                },
                contentAlignment = Alignment.Center
            ) {
                if (kind == PlaylistKind.FAVORITES && playlist.customCoverUri == null) {
                    // La tarjeta de Favoritos es vino fijo, no dinámica. Usamos onSurface
                    // (el tono de texto estándar de Material You que usa el resto de la app)
                    // en vez de onTertiaryContainer, que sacaba un matiz raro (verde) del wallpaper.
                    val favoritesIconTint = specialContentColor
                    Box(modifier = Modifier.size(50.dp).background(Color.Transparent), contentAlignment = Alignment.Center) {
                        Icon(imageVector = Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(28.dp), tint = favoritesIconTint)
                    }
                } else if (kind == PlaylistKind.MOST_PLAYED && playlist.customCoverUri == null) {
                    Box(modifier = Modifier.size(50.dp).background(Color.Transparent), contentAlignment = Alignment.Center) {
                        Icon(imageVector = Icons.Filled.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(28.dp), tint = specialContentColor)
                    }
                } else if (kind == PlaylistKind.NEVER_PLAYED && playlist.customCoverUri == null) {
                    Box(modifier = Modifier.size(50.dp).background(Color.Transparent), contentAlignment = Alignment.Center) {
                        Icon(imageVector = Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(28.dp), tint = specialContentColor)
                    }
                } else if (playlist.customCoverUri != null) {
                    AlbumArt(albumArtUri = playlist.customCoverUri, size = 50.dp, cornerRadius = albumRadius, shape = albumArtShape)
                } else {
                    val firstSongId = playlist.songIds.firstOrNull()
                    if (firstSongId != null) {
                        val allSongs = com.music.musicflame.data.SongLibraryHolder.songs
                        val firstSong = allSongs.find { it.id == firstSongId }
                        AlbumArt(albumArtUri = firstSong?.albumArtUri, size = 50.dp, cornerRadius = albumRadius, shape = albumArtShape, filePath = firstSong?.path, isCustomCover = firstSong?.hasCustomCover ?: false)
                    } else {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }

                // Overlay + check centrado al seleccionar (estilo unificado, igual que al
                // seleccionar una canción manteniendo pulsado): la carátula/ícono se mantiene
                // visible debajo, no se reemplaza por completo.
                PlaylistCardSeccion2(isSelected, albumRadius)
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                val favoritesTextColor = if (customCards) specialContentColor else LocalAppTextColor.current
                Text(
                    text = playlist.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else if (kind != PlaylistKind.REGULAR) favoritesTextColor else LocalAppTextColor.current
                )
                Text(
                    text = if (shownCount == 1) stringResource(R.string.pl_song_one, shownCount, totalDurationFormatted) else stringResource(R.string.pl_song_many, shownCount, totalDurationFormatted),
                    fontSize = 13.sp,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else if (kind != PlaylistKind.REGULAR) favoritesTextColor.copy(alpha = 0.85f) else LocalAppTextColor.current.copy(alpha = 0.7f)
                )
            }
        }
    }

    if (showCoverDialog.value && coverIsEditable) {
        PlaylistCardSeccion1(dialogRadius, showCoverDialog, playlist, onChangeCoverClick, onResetCoverClick)
    }
}

@Composable
private fun PlaylistCardSeccion2(
    isSelected: Boolean,
    albumRadius: androidx.compose.ui.unit.Dp,
) {
    if (isSelected) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(albumRadius))
                .background(Color.Black.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.pl_selected),
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun PlaylistCardSeccion1(
    dialogRadius: androidx.compose.ui.unit.Dp,
    showCoverDialog: androidx.compose.runtime.MutableState<Boolean>,
    playlist: Playlist,
    onChangeCoverClick: (String) -> Unit,
    onResetCoverClick: (String) -> Unit,
) {
    AlertDialog(
        shape = RoundedCornerShape(dialogRadius),
        onDismissRequest = { showCoverDialog.value = false },
        title = { Text(stringResource(R.string.pl_cover_title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.pl_cover_message, playlist.name)) },
        confirmButton = {
            Button(onClick = {
                onChangeCoverClick(playlist.id)
                showCoverDialog.value = false
            }) { Text(stringResource(R.string.pl_cover_pick)) }
        },
        dismissButton = {
            TextButton(onClick = {
                onResetCoverClick(playlist.id)
                showCoverDialog.value = false
            }) { Text(stringResource(R.string.pl_cover_reset)) }
        }
    )
}

@Composable
private fun playlistCardColors(kind: PlaylistKind, isSelected: Boolean, hasBackgroundImage: Boolean): Pair<Color, Color> {
    // <-- CAMBIO APLICADO: Lógica de color de fondo dependiente del tema
    // Rojo vino fijo para Favoritos (no depende de Material You dinámico).
    // Naranja/fuego para "Lo Más Sonado" (a tono con el nombre "MusicFlame") y
    // un azul/teal para "Por Descubrir" (sensación de exploración).
    //
    // Modo "Personalizado" (Ajustes > Apariencia > Colores de la app): las tres cards toman los acentos de la
    // paleta (principal / secundario / terciario) y el texto y los íconos usan su color "on" para que se lean.
    // En Material You se conservan los colores fijos de siempre. Seleccionada sigue siendo primaryContainer.
    val paletteScheme = MaterialTheme.colorScheme
    val customCards = LocalAppPalette.current.isCustom
    val favoritesWineRed = if (customCards) paletteScheme.primary else Color(0xFF6D1B2A)
    val mostPlayedFlameOrange = if (customCards) paletteScheme.secondary else Color(0xFF9A4B0C)
    val neverPlayedDiscoveryTeal = if (customCards) paletteScheme.tertiary else Color(0xFF14555C)
    val specialContentColor = when {
        !customCards -> Color.White
        kind == PlaylistKind.FAVORITES -> paletteScheme.onPrimary
        kind == PlaylistKind.MOST_PLAYED -> paletteScheme.onSecondary
        kind == PlaylistKind.NEVER_PLAYED -> paletteScheme.onTertiary
        else -> Color.White
    }
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        kind == PlaylistKind.FAVORITES -> if (hasBackgroundImage) favoritesWineRed.copy(alpha = 0.7f) else favoritesWineRed
        kind == PlaylistKind.MOST_PLAYED -> if (hasBackgroundImage) mostPlayedFlameOrange.copy(alpha = 0.7f) else mostPlayedFlameOrange
        kind == PlaylistKind.NEVER_PLAYED -> if (hasBackgroundImage) neverPlayedDiscoveryTeal.copy(alpha = 0.7f) else neverPlayedDiscoveryTeal
        else -> if (hasBackgroundImage) {
            // Si el tema es claro, la tarjeta es blanca; si es oscuro, negra.
            if (MaterialTheme.colorScheme.surface.red > 0.5f) Color.White.copy(alpha = 0.8f)
            else Color.Black.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    }
    return specialContentColor to containerColor
}
