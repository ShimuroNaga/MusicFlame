package com.music.musicflame

import com.music.musicflame.ui.icons.Icon
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.data.*
import com.music.musicflame.ui.screens.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.music.musicflame.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MainState.MainDialogs() {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    with(activity) {
        if (showYoutubeModeSheet) {
            com.music.musicflame.ui.components.YoutubeModeSheet(
                onDismiss = { showYoutubeModeSheet = false },
                onSelect = {
                    // Ir a la pestaña YouTube para ver el modo recién elegido
                    val idx = com.music.musicflame.navigation.bottomNavItems.indexOf(com.music.musicflame.navigation.Screen.Youtube)
                    if (idx >= 0 && pagerState.currentPage != idx) coroutineScope.launch { pagerState.animateScrollToPage(idx) }
                }
            )
        }

        if (showAddToPlaylist && songToAddToPlaylist != null) AddToPlaylistDialog(song = requireNotNull(songToAddToPlaylist) { "songToAddToPlaylist es null" }, onDismiss = { showAddToPlaylist = false; songToAddToPlaylist = null })

        if (showMultiPlaylistDialog) {
            val playlists = playlistRepo.getPlaylists()
            AlertDialog(
                onDismissRequest = { showMultiPlaylistDialog = false },
                title = { Text(stringResource(R.string.main_add_to_playlist), fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showMultiPlaylistDialog = false
                                    newPlaylistNameFromSelection = ""
                                    showCreatePlaylistFromSelection = true
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.main_create_new_playlist), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        if (playlists.isEmpty()) {
                            Text(stringResource(R.string.main_no_playlists), modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                items(playlists) { playlist ->
                                    Text(
                                        text = playlist.name,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedSongs.forEach { playlistRepo.addSongToPlaylist(playlist.id, it.id) }
                                                Toast.makeText(context, composeResources.getString(R.string.main_songs_added_to, selectedSongs.size, playlist.name), Toast.LENGTH_SHORT).show()
                                                showMultiPlaylistDialog = false
                                                selectedSongs.clear(); manualSongSelectionMode = false
                                            }
                                            .padding(vertical = 12.dp, horizontal = 8.dp),
                                        fontSize = 16.sp
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showMultiPlaylistDialog = false }) { Text(stringResource(R.string.action_cancel)) } }
            )
        }

        if (showRenamePlaylistDialog) {
            val targetPlaylist = selectedPlaylists.firstOrNull()
            AlertDialog(
                onDismissRequest = { showRenamePlaylistDialog = false },
                title = { Text(stringResource(R.string.main_rename_playlist), fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = renamePlaylistText,
                        onValueChange = { renamePlaylistText = it },
                        label = { Text(stringResource(R.string.ce_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val trimmedName = renamePlaylistText.trim()
                            if (trimmedName.isNotEmpty() && targetPlaylist != null) {
                                playlistRepo.renamePlaylist(targetPlaylist.id, trimmedName)
                                playlistsRefreshTrigger++
                                showRenamePlaylistDialog = false
                                selectedPlaylists.clear(); manualPlaylistSelectionMode = false
                            }
                        }
                    ) { Text(stringResource(R.string.action_save)) }
                },
                dismissButton = {
                    TextButton(onClick = { showRenamePlaylistDialog = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            )
        }

        if (showCreatePlaylistFromSelection) {
            AlertDialog(
                onDismissRequest = { showCreatePlaylistFromSelection = false },
                title = { Text(stringResource(R.string.pl_new_playlist), fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newPlaylistNameFromSelection,
                        onValueChange = { newPlaylistNameFromSelection = it },
                        label = { Text(stringResource(R.string.ce_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val trimmedName = newPlaylistNameFromSelection.trim()
                            if (trimmedName.isNotEmpty()) {
                                playlistRepo.createPlaylist(trimmedName)
                                val newPlaylist = playlistRepo.getAllPlaylists()
                                    .filter { it.name == trimmedName }
                                    .maxByOrNull { it.id.toLongOrNull() ?: 0L }
                                if (newPlaylist != null) {
                                    selectedSongs.forEach { playlistRepo.addSongToPlaylist(newPlaylist.id, it.id) }
                                    Toast.makeText(context, composeResources.getString(R.string.main_songs_added_to, selectedSongs.size, trimmedName), Toast.LENGTH_SHORT).show()
                                }
                                showCreatePlaylistFromSelection = false
                                selectedSongs.clear(); manualSongSelectionMode = false
                            }
                        }
                    ) { Text(stringResource(R.string.main_create_and_add)) }
                },
                dismissButton = {
                    TextButton(onClick = { showCreatePlaylistFromSelection = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            )
        }

        // --- Diálogo: Editar carátula (imagen/GIF) y nombre de canción(es) ---
        if (showEditSongDialog && selectedSongs.isNotEmpty()) {
            EditSongDialog(
                selectedSongs = selectedSongs.toList(),
                customizationRepo = songCustomizationRepo,
                settingsRepo = settingsRepo,
                onDismiss = { showEditSongDialog = false },
                onSaved = { patches ->
                    showEditSongDialog = false
                    pendingSongPatches = patches
                    songsPatchTrigger++
                    // Regenera LibraryIndex para que AlbumScreen/ArtistScreen
                    // reflejen el nuevo artista/álbum/carátula al instante,
                    // sin esperar al onResume.
                    coroutineScope.launch(Dispatchers.IO) {
                        SongLibraryHolder.refresh(context)
                    }
                    val count = selectedSongs.size
                    selectedSongs.clear(); manualSongSelectionMode = false
                    Toast.makeText(
                        context,
                        if (count == 1) composeResources.getString(R.string.main_song_updated) else composeResources.getString(R.string.main_songs_updated, count),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }

        if (showMultiDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showMultiDeleteDialog = false },
                icon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text(stringResource(R.string.main_move_to_trash), fontWeight = FontWeight.Bold) },
                text = { Text(stringResource(R.string.main_trash_songs_message, selectedSongs.size)) },
                confirmButton = {
                    Button(
                        onClick = {
                            trashRepo.moveToTrash(selectedSongs.toList())
                            showMultiDeleteDialog = false
                            selectedSongs.clear(); manualSongSelectionMode = false
                        }
                    ) { Text(stringResource(R.string.main_move)) }
                },
                dismissButton = { TextButton(onClick = { showMultiDeleteDialog = false }) { Text(stringResource(R.string.action_cancel)) } }
            )
        }

        if (showDeletePlaylistsDialog) {
            val deletablePlaylists = selectedPlaylists.filter {
                it.id != "favorites" && it.id != SmartPlaylistIds.MOST_PLAYED && it.id != SmartPlaylistIds.NEVER_PLAYED
            }
            AlertDialog(
                onDismissRequest = { showDeletePlaylistsDialog = false },
                title = { Text(stringResource(R.string.main_move_to_trash), fontWeight = FontWeight.Bold) },
                text = {
                    if (deletablePlaylists.isEmpty()) {
                        Text(stringResource(R.string.main_trash_not_allowed))
                    } else {
                        Text(stringResource(R.string.main_trash_playlists_message, deletablePlaylists.size))
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            deletablePlaylists.forEach { playlist ->
                                trashRepo.trashPlaylist(playlist)
                                playlistRepo.deletePlaylist(playlist.id)
                            }
                            Toast.makeText(context, composeResources.getString(R.string.main_playlists_trashed, deletablePlaylists.size), Toast.LENGTH_SHORT).show()
                            selectedPlaylists.clear(); manualPlaylistSelectionMode = false
                            showDeletePlaylistsDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text(stringResource(R.string.main_move_to_trash)) }
                },
                dismissButton = { TextButton(onClick = { showDeletePlaylistsDialog = false }) { Text(stringResource(R.string.action_cancel)) } }
            )
        }
    }
}
