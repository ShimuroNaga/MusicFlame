package com.music.musicflame.ui.screens

import com.music.musicflame.R
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.content.ContentUris
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.data.Playlist
import com.music.musicflame.data.PlaylistRepository
import com.music.musicflame.data.Song
import com.music.musicflame.data.TrashRepository
import com.music.musicflame.data.TrashedPlaylist
import com.music.musicflame.data.TrashedSong
import com.music.musicflame.ui.components.AlbumArt
import com.music.musicflame.ui.theme.LocalAppTextColor
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TrashScreen(
    modifier: Modifier = Modifier,
    onSongClick: (Song, List<Song>) -> Unit = { _, _ -> },
    hasBackgroundImage: Boolean = false,
    // --- NUEVOS PARÁMETROS PARA LA SELECCIÓN ---
    selectedSongs: List<Song> = emptyList(),
    onToggleSelection: (Song) -> Unit = {}
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val trashRepo = remember { TrashRepository(context) }
    val playlistRepo = remember { PlaylistRepository(context) }
    // Lista DERIVADA del estado observable del repositorio: se actualiza sola al mover canciones a la
    // papelera desde cualquier pantalla (el pager mantiene TrashScreen compuesta todo el tiempo).
    remember { trashRepo.ensureObservable(); true }
    val trashedItems = TrashRepository.trashedSongsState
    val trashedPlaylists = remember { mutableStateListOf<TrashedPlaylist>() }
    val showClearAllDialog = remember { mutableStateOf(false) }
    // Canciones que el usuario quiere borrar para siempre (null = diálogo cerrado) y las que están
    // esperando la confirmación del sistema (MediaStore.createDeleteRequest).
    val confirmDelete = remember { mutableStateOf<List<TrashedSong>?>(null) }
    val deleteWithPlaylists = remember { mutableStateOf(false) }
    val awaitingSystem = remember { mutableStateOf<List<TrashedSong>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    val isRounded = LocalUseRoundCorners.current
    val albumArtShape = LocalAlbumArtShape.current
    val cardRadius = if (isRounded) 12.dp else 0.dp
    val isSelectionMode = selectedSongs.isNotEmpty()
    val selectedIds = selectedSongs.mapTo(HashSet()) { it.id }

    // Quita de la papelera (y de la selección) lo que YA no existe en el dispositivo y refresca la librería.
    // La consulta a MediaStore va en IO (antes bloqueaba el hilo principal con cientos de canciones).
    fun finishDelete(items: List<TrashedSong>) {
        if (items.isEmpty()) return
        coroutineScope.launch {
            val ids = items.map { it.song.id }
            val stillThere = withContext(Dispatchers.IO) { trashRepo.existingMediaIds(ids) }
            val done = items.filter { it.song.id !in stillThere }
            trashRepo.forget(done.map { it.song.id })
            done.forEach { if (it.song.id in selectedIds) onToggleSelection(it.song) }
            if (done.size < items.size) {
                Toast.makeText(context, composeResources.getString(R.string.tr_delete_failed), Toast.LENGTH_LONG).show()
            }
            com.music.musicflame.data.SongLibraryHolder.refresh(context)
        }
    }

    // Respuesta del diálogo del sistema ("¿Permitir que MusicFlame elimine N archivos de audio?").
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val items = awaitingSystem.value
        awaitingSystem.value = emptyList()
        // Si canceló, no se toca nada: las canciones siguen en la papelera.
        if (result.resultCode == Activity.RESULT_OK && items.isNotEmpty()) {
            // El sistema ya borró los archivos: se quitan de la lista AL INSTANTE (una sola escritura) y la
            // comprobación contra MediaStore corre en segundo plano; si algo sobreviviera, se vuelve a meter.
            val ids = items.map { it.song.id }
            trashRepo.forget(ids)
            items.forEach { if (it.song.id in selectedIds) onToggleSelection(it.song) }
            coroutineScope.launch {
                val survivors = withContext(Dispatchers.IO) { trashRepo.existingMediaIds(ids) }
                if (survivors.isNotEmpty()) {
                    items.filter { it.song.id in survivors }.forEach { trashRepo.addToTrash(it.song) }
                    Toast.makeText(context, composeResources.getString(R.string.tr_delete_failed), Toast.LENGTH_LONG).show()
                }
                com.music.musicflame.data.SongLibraryHolder.refresh(context)
            }
        }
    }

    // ÚNICO camino de borrado definitivo: lo hace el sistema, así que funciona con scoped storage.
    fun deleteForever(items: List<TrashedSong>) {
        if (items.isEmpty()) return
        coroutineScope.launch {
            val existing = withContext(Dispatchers.IO) { trashRepo.existingMediaIds(items.map { it.song.id }) }
            // Las que ya no existen en el dispositivo solo se limpian de la papelera.
            val orphans = items.filter { it.song.id !in existing }
            if (orphans.isNotEmpty()) {
                trashRepo.forget(orphans.map { it.song.id })
                orphans.forEach { if (it.song.id in selectedIds) onToggleSelection(it.song) }
            }
            val real = items.filter { it.song.id in existing }
            if (real.isEmpty()) return@launch
            val uris = real.map { ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.song.id) }
            awaitingSystem.value = real
            try {
                val sender = MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
                deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                awaitingSystem.value = emptyList()
                Toast.makeText(context, composeResources.getString(R.string.tr_delete_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    // Cargamos los datos de forma segura
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { trashRepo.purgeExpired() }
        trashedPlaylists.clear()
        trashedPlaylists.addAll(trashRepo.getTrashedPlaylists())
        // purgeExpired() puede borrar archivos físicos (30+ días en la papelera);
        // refrescamos el cache para que esas canciones dejen de aparecer.
        com.music.musicflame.data.SongLibraryHolder.refresh(context)
    }

    val isEmpty = trashedItems.isEmpty() && trashedPlaylists.isEmpty()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        floatingActionButton = {
            // UN solo botón, y siempre hace lo mismo: borrar para siempre.
            // Sin selección vacía toda la papelera; con selección borra solo las elegidas.
            val selectedTrashed = trashedItems.filter { it.song.id in selectedIds }
            if (!isEmpty && (!isSelectionMode || selectedTrashed.isNotEmpty())) {
                ExtendedFloatingActionButton(
                    onClick = {
                        deleteWithPlaylists.value = !isSelectionMode
                        confirmDelete.value = if (isSelectionMode) selectedTrashed else trashedItems.toList()
                    },
                    icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null) },
                    text = {
                        Text(
                            if (isSelectionMode) "${stringResource(R.string.tr_delete_perm)} (${selectedTrashed.size})"
                            else stringResource(R.string.tr_empty_trash)
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        },
        // Ya vive dentro del Scaffold principal (que reserva status/nav bar); sin esto
        // reserva la status bar otra vez y deja un hueco vacío arriba de la lista.
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        if (isEmpty) {
            EmptyTrashView()
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Spacer(Modifier.height(8.dp)) }

                if (trashedPlaylists.isNotEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.nav_playlists),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = LocalAppTextColor.current.copy(alpha = 0.7f)
                        )
                    }

                    items(trashedPlaylists, key = { "playlist_${it.playlist.id}" }) { item ->
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            TrashedPlaylistCard(
                                trashedPlaylist = item,
                                onRestore = {
                                    playlistRepo.restorePlaylist(item.playlist)
                                    trashRepo.restorePlaylistFromTrash(item.playlist.id)
                                    trashedPlaylists.remove(item)
                                },
                                hasBackgroundImage = hasBackgroundImage,
                                cardRadius = cardRadius,
                                albumArtShape = albumArtShape
                            )
                        }
                    }

                    if (trashedItems.isNotEmpty()) {
                        item { Spacer(Modifier.height(8.dp)) }
                        item {
                            Text(
                                stringResource(R.string.nav_songs),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = LocalAppTextColor.current.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                items(trashedItems, key = { "song_${it.song.id}" }, contentType = { "trashed_song" }) { item ->
                    // Sin AnimatedVisibility por fila: con cientos de canciones frenaba el scroll y el borrado masivo.
                    TrashItemCard(
                        trashedSong = item,
                        trashRepo = trashRepo,
                        onRestore = { trashRepo.restoreSong(item.song.id) },
                        onPlay = { onSongClick(item.song, trashedItems.map { it.song }) },
                        hasBackgroundImage = hasBackgroundImage,
                        cardRadius = cardRadius,
                        albumArtShape = albumArtShape,
                        isSelected = item.song.id in selectedIds,
                        isSelectionMode = isSelectionMode,
                        onToggleSelection = { onToggleSelection(item.song) }
                    )
                }

                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    // DIÁLOGO ÚNICO DE CONFIRMACIÓN (vaciar todo o borrar las seleccionadas)
    val pendingConfirm = confirmDelete.value
    if (pendingConfirm != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete.value = null },
            icon = {
                Icon(
                    Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(48.dp)
                )
            },
            title = { Text(stringResource(R.string.tr_empty_trash_q), fontWeight = FontWeight.Bold) },
            text = {
                val songCount = pendingConfirm.size
                val playlistCount = if (deleteWithPlaylists.value) trashedPlaylists.size else 0
                val parts = mutableListOf<String>()
                if (songCount > 0) parts.add(if (songCount == 1) stringResource(R.string.tr_song_one, songCount) else stringResource(R.string.tr_song_many, songCount))
                if (playlistCount > 0) parts.add(if (playlistCount == 1) stringResource(R.string.tr_playlist_one, playlistCount) else stringResource(R.string.tr_playlist_many, playlistCount))
                Text(stringResource(R.string.tr_empty_confirm_msg, parts.joinToString(stringResource(R.string.tr_and))))
            },
            confirmButton = {
                Button(
                    onClick = {
                        val items = pendingConfirm
                        confirmDelete.value = null
                        // Las playlists en papelera solo pierden el contenedor (las canciones no se tocan).
                        if (deleteWithPlaylists.value) {
                            trashedPlaylists.forEach { trashRepo.deletePlaylistPermanently(it.playlist.id) }
                            trashedPlaylists.clear()
                        }
                        deleteForever(items)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.tr_delete_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete.value = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrashItemCard(
    trashedSong: TrashedSong,
    trashRepo: TrashRepository,
    onRestore: () -> Unit,
    onPlay: () -> Unit,
    hasBackgroundImage: Boolean = false,
    cardRadius: androidx.compose.ui.unit.Dp = 12.dp,
    albumArtShape: com.music.musicflame.AlbumArtShapeType = com.music.musicflame.AlbumArtShapeType.SQUARE,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onToggleSelection: () -> Unit = {}
) {
    val daysLeft = trashRepo.daysRemaining(trashedSong.deletedAt)

    // Color de fondo dinámico si está seleccionado
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        hasBackgroundImage -> Color.Black.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    // Color de texto normal: sigue la preferencia global elegida en Ajustes ("Color de texto").
    // Cuando la card está seleccionada, el fondo pasa a ser primaryContainer (un color sólido),
    // así que ahí seguimos usando onPrimaryContainer para garantizar contraste correcto.
    val normalTextColor = LocalAppTextColor.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .combinedClickable(
                onClick = { if (isSelectionMode) onToggleSelection() else onPlay() },
                onLongClick = { onToggleSelection() }
            ),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(cardRadius)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // CARÁTULA SIEMPRE VISIBLE, CON OVERLAY + CHECK AL SELECCIONAR (estilo unificado)
            Box(contentAlignment = Alignment.Center) {
                AlbumArt(trashedSong.song.albumArtUri, 50.dp, 8.dp, albumArtShape, filePath = trashedSong.song.path, isCustomCover = trashedSong.song.hasCustomCover)
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.tr_selected),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = trashedSong.song.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else normalTextColor
                )
                Text(
                    text = trashedSong.song.artist,
                    fontSize = 13.sp,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else normalTextColor.copy(alpha = 0.7f),
                    maxLines = 1
                )

                Spacer(Modifier.height(2.dp))

                Text(
                    text = if (daysLeft > 1) stringResource(R.string.tr_deletes_in_days, daysLeft) else stringResource(R.string.tr_deletes_today),
                    fontSize = 11.sp,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f) else (if (daysLeft <= 7) MaterialTheme.colorScheme.error else normalTextColor.copy(alpha = 0.7f)),
                    fontWeight = if (daysLeft <= 7) FontWeight.Bold else FontWeight.Normal
                )
            }

            // Ocultamos los botones de acción si estamos en modo selección para evitar líos
            if (!isSelectionMode) {
                IconButton(onClick = onRestore, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Restore, contentDescription = stringResource(R.string.tr_restore), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// Tarjeta para una playlist movida a la papelera. Restaurarla solo trae de vuelta el
// contenedor (nombre, orden, carátula) — las canciones nunca se tocaron ni se borraron.
@Composable
fun TrashedPlaylistCard(
    trashedPlaylist: TrashedPlaylist,
    onRestore: () -> Unit,
    hasBackgroundImage: Boolean = false,
    cardRadius: androidx.compose.ui.unit.Dp = 12.dp,
    albumArtShape: com.music.musicflame.AlbumArtShapeType = com.music.musicflame.AlbumArtShapeType.SQUARE
) {
    val context = LocalContext.current
    val trashRepo = remember { TrashRepository(context) }
    val daysLeft = trashRepo.daysRemaining(trashedPlaylist.deletedAt)
    val normalTextColor = LocalAppTextColor.current

    val containerColor = if (hasBackgroundImage) Color.Black.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainerHigh

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius)),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(cardRadius)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trashedPlaylist.playlist.customCoverUri != null) {
                AlbumArt(trashedPlaylist.playlist.customCoverUri, 50.dp, 8.dp, albumArtShape)
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = trashedPlaylist.playlist.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = normalTextColor
                )
                Text(
                    text = stringResource(R.string.tr_playlist_songs_safe, trashedPlaylist.playlist.songIds.size),
                    fontSize = 13.sp,
                    color = normalTextColor.copy(alpha = 0.7f),
                    maxLines = 1
                )

                Spacer(Modifier.height(2.dp))

                Text(
                    text = if (daysLeft > 1) stringResource(R.string.tr_deletes_in_days, daysLeft) else stringResource(R.string.tr_deletes_today),
                    fontSize = 11.sp,
                    color = if (daysLeft <= 7) MaterialTheme.colorScheme.error else normalTextColor.copy(alpha = 0.7f),
                    fontWeight = if (daysLeft <= 7) FontWeight.Bold else FontWeight.Normal
                )
            }

            IconButton(onClick = onRestore, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Restore, contentDescription = stringResource(R.string.tr_restore_playlist), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun EmptyTrashView() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.Delete,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.tr_empty_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = LocalAppTextColor.current
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.tr_empty_hint),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(0.8f),
            color = LocalAppTextColor.current.copy(alpha = 0.7f)
        )
    }
}