package com.music.musicflame

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*
import com.music.musicflame.ui.theme.LocalAppTextColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.music.musicflame.ui.components.SelectionActionsSheet
import com.music.musicflame.ui.components.SheetAction
import com.music.musicflame.ui.components.SheetStyle
import com.music.musicflame.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainTopBar() {
    with(activity) {
        if (showWrapped || (showTogether && togetherManager.chatScreenOpen)) {
            // El chat de En compañía es pantalla completa y trae su propia barra.
        } else if (isSongSelectionMode) {
            TopAppBar(
                title = { Text("${selectedSongs.size} / $totalSongsOnDevice", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { selectedSongs.clear(); manualSongSelectionMode = false }) { Icon(Icons.Filled.Close, stringResource(R.string.main_cancel_selection)) }
                },
                actions = {
                    IconButton(onClick = { showSelectionMenu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.main_options)) }

                    if (showSelectionMenu) {
                        val allSelectedAreFavorites = selectedSongs.isNotEmpty() && selectedSongs.all { favoriteIds.contains(it.id) }
                        val openPlaylist = selectedPlaylist
                        val inPlaylistDetail = openPlaylist != null &&
                            (selectedPlaylistKind == PlaylistKind.REGULAR || selectedPlaylistKind == PlaylistKind.FAVORITES)
                        val sheetPrimary = MaterialTheme.colorScheme.primary
                        val songActions = buildList {
                            add(SheetAction(Icons.Filled.SelectAll, stringResource(R.string.main_select_all), sheetPrimary, onClick = {
                                showSelectionMenu = false
                                val trashedIds = trashRepo.getTrash().map { it.song.id }
                                val allSongs = SongLibraryHolder.songs.filter { it.id !in trashedIds }
                                selectedSongs.clear()
                                selectedSongs.addAll(allSongs)
                            }))
                            add(SheetAction(Icons.Filled.PlaylistAdd, stringResource(R.string.main_add_to_playlist), sheetPrimary, onClick = { showSelectionMenu = false; showMultiPlaylistDialog = true }))
                            add(SheetAction(Icons.Filled.Share, stringResource(R.string.main_share_clip), sheetPrimary, onClick = {
                                showSelectionMenu = false
                                if (selectedSongs.size != 1) {
                                    Toast.makeText(context, context.getString(R.string.main_share_one_only), Toast.LENGTH_SHORT).show()
                                } else {
                                    val songToShare = selectedSongs.first()
                                    selectedSongs.clear(); manualSongSelectionMode = false
                                    Toast.makeText(context, context.getString(R.string.main_generating_video), Toast.LENGTH_SHORT).show()
                                    coroutineScope.launch(Dispatchers.IO) {
                                        val clipFile = com.music.musicflame.audio.MusicClipVideoGenerator.generate(context, songToShare.path)
                                        withContext(Dispatchers.Main) {
                                            if (clipFile != null) {
                                                val clipUri = androidx.core.content.FileProvider.getUriForFile(
                                                    context, "${context.packageName}.fileprovider", clipFile
                                                )
                                                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                    type = "video/mp4"
                                                    putExtra(android.content.Intent.EXTRA_STREAM, clipUri)
                                                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(android.content.Intent.createChooser(shareIntent, context.getString(R.string.main_share_song)))
                                            } else {
                                                Toast.makeText(context, context.getString(R.string.main_video_failed), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            }))
                            add(SheetAction(
                                if (allSelectedAreFavorites) Icons.Filled.HeartBroken else Icons.Filled.Favorite,
                                if (allSelectedAreFavorites) stringResource(R.string.main_remove_favorites) else stringResource(R.string.main_add_favorites),
                                Color(0xFFE91E63),
                                onClick = {
                                    showSelectionMenu = false
                                    if (allSelectedAreFavorites) {
                                        selectedSongs.forEach { song -> if (favoriteIds.contains(song.id)) favoritesRepo.toggleFavorite(song.id) }
                                    } else {
                                        selectedSongs.forEach { song -> if (!favoriteIds.contains(song.id)) favoritesRepo.toggleFavorite(song.id) }
                                    }
                                    favoriteIds = favoritesRepo.getAllFavoriteIds()
                                    val intent = android.content.Intent("com.music.musicflame.FAVORITES_CHANGED")
                                    intent.setPackage(packageName)
                                    sendBroadcast(intent)
                                    Toast.makeText(context, if (allSelectedAreFavorites) context.getString(R.string.main_n_removed_favorites, selectedSongs.size) else context.getString(R.string.main_n_added_favorites, selectedSongs.size), Toast.LENGTH_SHORT).show()
                                    selectedSongs.clear(); manualSongSelectionMode = false
                                }
                            ))
                            add(SheetAction(Icons.Filled.CloudUpload, stringResource(R.string.main_upload_drive), sheetPrimary, onClick = {
                                showSelectionMenu = false
                                val account = GoogleSignIn.getLastSignedInAccount(context)

                                if (account != null && isDriveLinked) {
                                    // Copia fija de la selección: la lista de estado se vacía/cambia
                                    // mientras sube, y eso cortaba el forEach y dejaba el contador en "1 de 0".
                                    val songsToUpload = selectedSongs.toList()
                                    selectedSongs.clear(); manualSongSelectionMode = false
                                    coroutineScope.launch {
                                        Toast.makeText(context, context.getString(R.string.main_uploading_n, songsToUpload.size), Toast.LENGTH_SHORT).show()

                                        val driveRepo = DriveRepository(context)
                                        val folderId = driveRepo.getOrCreateAppFolder(account)

                                        if (folderId != null) {
                                            var successCount = 0
                                            songsToUpload.forEach { song ->
                                                val success = driveRepo.uploadSong(account, folderId, song.path, song.id)
                                                if (success) successCount++
                                            }

                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(context, context.getString(R.string.main_uploaded_n_of_m, successCount, songsToUpload.size), Toast.LENGTH_LONG).show()
                                                // Actualizamos la lista visual instantáneamente
                                                val files = driveRepo.getSongsFromFolder(account, folderId)
                                                syncedFileNames = files.map { it.name }.toSet()
                                            }
                                        } else {
                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(context, context.getString(R.string.main_drive_folder_error), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                } else {
                                    Toast.makeText(context, context.getString(R.string.main_link_drive_first), Toast.LENGTH_LONG).show()
                                }
                            }))
                            if (selectedSongs.isNotEmpty()) {
                                add(SheetAction(
                                    Icons.Filled.Edit,
                                    if (selectedSongs.size == 1) stringResource(R.string.main_edit_cover_name) else stringResource(R.string.main_edit_cover_all),
                                    sheetPrimary,
                                    onClick = {
                                        showSelectionMenu = false
                                        showEditSongDialog = true
                                    }
                                ))
                            }
                            if (openPlaylist != null && selectedSongs.isNotEmpty() && inPlaylistDetail) {
                                add(SheetAction(Icons.Filled.PlaylistRemove, stringResource(R.string.main_remove_from_this_playlist), sheetPrimary, onClick = {
                                    showSelectionMenu = false
                                    val idsToRemove = selectedSongs.map { it.id }.toSet()
                                    val count = idsToRemove.size
                                    if (selectedPlaylistKind == PlaylistKind.FAVORITES) {
                                        idsToRemove.forEach { favoritesRepo.removeFavorite(it) }
                                        favoriteIds = favoritesRepo.getAllFavoriteIds()
                                        val intent = android.content.Intent("com.music.musicflame.FAVORITES_CHANGED")
                                        intent.setPackage(packageName)
                                        sendBroadcast(intent)
                                    } else {
                                        playlistRepo.removeSongsFromPlaylist(openPlaylist.id, idsToRemove)
                                    }
                                    // Cambiar songIds hace que PlaylistDetailScreen recargue su lista al instante
                                    selectedPlaylist = openPlaylist.copy(songIds = openPlaylist.songIds.filter { it !in idsToRemove })
                                    playlistsRefreshTrigger++
                                    Toast.makeText(context, context.getString(R.string.main_n_removed_from_playlist, count), Toast.LENGTH_SHORT).show()
                                    selectedSongs.clear(); manualSongSelectionMode = false
                                }))
                            }
                            add(SheetAction(Icons.Filled.Delete, stringResource(R.string.main_move_to_trash), MaterialTheme.colorScheme.error, onClick = { showSelectionMenu = false; showMultiDeleteDialog = true }))
                        }
                        SelectionActionsSheet(
                            title = if (openPlaylist != null && inPlaylistDetail) "${selectedSongs.size} · ${openPlaylist.name}" else "${selectedSongs.size} / $totalSongsOnDevice",
                            actions = songActions,
                            onDismiss = { showSelectionMenu = false },
                            style = SheetStyle.GRID,
                            columns = 4
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer, titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer, navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer, actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer)
            )
        } else if (isPlaylistSelectionMode) {
            TopAppBar(
                title = { Text(stringResource(R.string.main_n_selected, selectedPlaylists.size), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { selectedPlaylists.clear(); manualPlaylistSelectionMode = false }) { Icon(Icons.Filled.Close, stringResource(R.string.main_cancel_selection)) }
                },
                actions = {
                    IconButton(onClick = { showPlaylistSelectionMenu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.main_options)) }

                    if (showPlaylistSelectionMenu) {
                        val sheetPrimary = MaterialTheme.colorScheme.primary
                        val playlistActions = buildList {
                            add(SheetAction(Icons.Filled.SelectAll, stringResource(R.string.main_select_all), sheetPrimary, onClick = {
                                showPlaylistSelectionMenu = false
                                val favoritesPlaylist = Playlist("favorites", context.getString(R.string.pl_favorites), favoriteIds.toList())
                                val allPlaylists = listOf(favoritesPlaylist, buildMostPlayedPlaylist(context), buildNeverPlayedPlaylist(context)) + playlistRepo.getPlaylists()
                                selectedPlaylists.clear()
                                selectedPlaylists.addAll(allPlaylists)
                            }))
                            if (selectedPlaylists.size == 1 &&
                                selectedPlaylists.first().id != "favorites" &&
                                selectedPlaylists.first().id != SmartPlaylistIds.MOST_PLAYED &&
                                selectedPlaylists.first().id != SmartPlaylistIds.NEVER_PLAYED
                            ) {
                                add(SheetAction(Icons.Filled.Edit, stringResource(R.string.main_rename), sheetPrimary, onClick = {
                                    showPlaylistSelectionMenu = false
                                    renamePlaylistText = selectedPlaylists.first().name
                                    showRenamePlaylistDialog = true
                                }))
                            }
                            add(SheetAction(Icons.Filled.Download, stringResource(R.string.main_export_m3u), MaterialTheme.colorScheme.secondary, onClick = {
                                showPlaylistSelectionMenu = false
                                var successCount = 0
                                selectedPlaylists.forEach { playlist ->
                                    val exportable = when (playlist.id) {
                                        "favorites" -> playlist.copy(songIds = favoriteIds.toList())
                                        SmartPlaylistIds.MOST_PLAYED -> buildMostPlayedPlaylist(context)
                                        SmartPlaylistIds.NEVER_PLAYED -> buildNeverPlayedPlaylist(context)
                                        else -> playlist
                                    }
                                    if (playlistRepo.exportToM3U(context, exportable)) successCount++
                                }
                                Toast.makeText(context, context.getString(R.string.main_n_of_m_exported, successCount, selectedPlaylists.size), Toast.LENGTH_SHORT).show()
                                selectedPlaylists.clear(); manualPlaylistSelectionMode = false
                            }))
                            add(SheetAction(Icons.Filled.Delete, stringResource(R.string.main_move_to_trash), MaterialTheme.colorScheme.error, onClick = { showPlaylistSelectionMenu = false; showDeletePlaylistsDialog = true }))
                        }
                        SelectionActionsSheet(
                            title = stringResource(R.string.main_n_selected, selectedPlaylists.size),
                            actions = playlistActions,
                            onDismiss = { showPlaylistSelectionMenu = false },
                            style = SheetStyle.TILES,
                            columns = 4
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer, titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer, navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer, actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer)
            )
        } else {
            CenterAlignedTopAppBar(
                title = {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        AnimatedVisibility(visible = isSearchActive, enter = fadeIn(), exit = fadeOut()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(end = 8.dp).height(42.dp).clip(RoundedCornerShape(if (useRoundCornersState.value) 24.dp else 0.dp)).background(if (hasBackgroundImage) Color.Black.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {

                                Box {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable { showSearchModeMenu = true }
                                            .padding(end = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (searchMode == SearchMode.LOCAL) Icons.Filled.PhoneAndroid else Icons.Filled.OndemandVideo,
                                            contentDescription = stringResource(R.string.main_search_mode),
                                            modifier = Modifier.size(20.dp),
                                            tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary
                                        )
                                        Icon(
                                            Icons.Filled.ArrowDropDown,
                                            contentDescription = null,
                                            tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showSearchModeMenu,
                                        onDismissRequest = { showSearchModeMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.main_local_device)) },
                                            leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
                                            onClick = {
                                                searchMode = SearchMode.LOCAL
                                                showSearchModeMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("YouTube") },
                                            leadingIcon = { Icon(Icons.Filled.OndemandVideo, contentDescription = null) },
                                            onClick = {
                                                searchMode = SearchMode.YOUTUBE
                                                showSearchModeMenu = false
                                            }
                                        )
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                                    // Autocompletar de YouTube: debounce de 300 ms; no se muestra al elegir una sugerencia.
                                    var ytSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
                                    var searchFieldFocused by remember { mutableStateOf(false) }
                                    var pickedSuggestion by remember { mutableStateOf<String?>(null) }
                                    LaunchedEffect(searchQuery, searchMode) {
                                        if (searchMode != SearchMode.YOUTUBE || searchQuery.isBlank() || searchQuery == pickedSuggestion) {
                                            ytSuggestions = emptyList()
                                            return@LaunchedEffect
                                        }
                                        delay(300)
                                        ytSuggestions = com.music.musicflame.api.YouTubeSuggestRepository.suggest(searchQuery)
                                    }
                                    if (searchQuery.isEmpty()) {
                                        val hintText = if (searchMode == SearchMode.LOCAL) stringResource(R.string.main_search_device_hint) else stringResource(R.string.main_search_youtube_hint)
                                        Text(hintText, fontSize = 14.sp, color = LocalAppTextColor.current.copy(alpha = 0.5f))
                                    }
                                    BasicTextField(value = searchQuery, onValueChange = { searchQuery = it }, singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = LocalAppTextColor.current), cursorBrush = SolidColor(if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth().onFocusChanged { searchFieldFocused = it.isFocused })
                                    DropdownMenu(
                                        expanded = searchMode == SearchMode.YOUTUBE && searchFieldFocused && ytSuggestions.isNotEmpty(),
                                        onDismissRequest = { ytSuggestions = emptyList() },
                                        properties = PopupProperties(focusable = false) // no le quita el foco/teclado al campo
                                    ) {
                                        ytSuggestions.forEach { suggestion ->
                                            DropdownMenuItem(
                                                text = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                onClick = {
                                                    pickedSuggestion = suggestion
                                                    searchQuery = suggestion // dispara la búsqueda de SongScreen
                                                    ytSuggestions = emptyList()
                                                }
                                            )
                                        }
                                    }
                                }

                                IconButton(onClick = { if (searchQuery.isNotEmpty()) searchQuery = "" else isSearchActive = false }, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.Close, stringResource(R.string.main_close), modifier = Modifier.size(18.dp), tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }

                        AnimatedVisibility(visible = !isSearchActive, enter = fadeIn(), exit = fadeOut()) {
                            Text(
                                text = when {
                                    showTogether -> stringResource(R.string.main_together)
                                    showSettings -> stringResource(R.string.main_settings)
                                    selectedPlaylist != null -> selectedPlaylist!!.name
                                    selectedAlbum != null -> selectedAlbum!!.name
                                    selectedArtist != null -> selectedArtist!!.name
                                    selectedGenre != null -> selectedGenre!!.name
                                    else -> "MusicFlame"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (selectedPlaylist != null || selectedAlbum != null || selectedArtist != null || selectedGenre != null || showSettings || showTogether) IconButton(onClick = { selectedPlaylist = null; selectedAlbum = null; selectedArtist = null; selectedGenre = null; showSettings = false; showTogether = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.main_back)) }
                },
                actions = {
                    if (selectedPlaylist == null && selectedAlbum == null && selectedArtist == null && selectedGenre == null && !showSettings && !showTogether && !isSearchActive) {
                        IconButton(onClick = {
                            isSearchActive = true
                            youtubeVideoId = null
                        }) { Icon(Icons.Filled.Search, stringResource(R.string.main_search)) }

                        IconButton(onClick = { showTogether = true }) { Icon(Icons.Filled.Groups, stringResource(R.string.main_together)) }
                        IconButton(onClick = {
                            showSettings = true
                        }) { Icon(Icons.Filled.Settings, stringResource(R.string.main_settings)) }
                    }
                    if (selectedPlaylist != null) {
                        IconButton(onClick = {
                            val playlist = selectedPlaylist!!
                            val exportable = when (selectedPlaylistKind) {
                                PlaylistKind.FAVORITES -> playlist.copy(songIds = favoriteIds.toList())
                                PlaylistKind.MOST_PLAYED -> buildMostPlayedPlaylist(context)
                                PlaylistKind.NEVER_PLAYED -> buildNeverPlayedPlaylist(context)
                                PlaylistKind.REGULAR -> playlist
                            }
                            val success = playlistRepo.exportToM3U(context, exportable)
                            Toast.makeText(context, if (success) context.getString(R.string.main_playlist_exported) else context.getString(R.string.main_export_error), Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Filled.Download, stringResource(R.string.main_export_m3u)) }
                    }
                    if (selectedAlbum != null) {
                        IconButton(onClick = {
                            val ok = exportAlbumToM3U(context, selectedAlbum!!.name, selectedAlbum!!.songs)
                            Toast.makeText(context, if (ok) context.getString(R.string.main_album_exported) else context.getString(R.string.main_export_error), Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Filled.Download, stringResource(R.string.main_export_m3u)) }
                    }
                    if (selectedArtist != null) {
                        IconButton(onClick = {
                            val ok = exportSongsToM3U(context, selectedArtist!!.name, selectedArtist!!.songs)
                            Toast.makeText(context, if (ok) context.getString(R.string.main_artist_exported) else context.getString(R.string.main_export_error), Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Filled.Download, stringResource(R.string.main_export_m3u)) }
                    }
                    if (selectedGenre != null) {
                        IconButton(onClick = {
                            val ok = exportSongsToM3U(context, selectedGenre!!.name, selectedGenre!!.songs)
                            Toast.makeText(context, if (ok) context.getString(R.string.main_genre_exported) else context.getString(R.string.main_export_error), Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Filled.Download, stringResource(R.string.main_export_m3u)) }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = if (hasBackgroundImage) Color.Transparent else MaterialTheme.colorScheme.surface,
                    titleContentColor = LocalAppTextColor.current,
                    navigationIconContentColor = if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
