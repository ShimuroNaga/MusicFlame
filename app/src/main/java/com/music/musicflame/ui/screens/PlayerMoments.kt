package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import com.music.musicflame.data.Moment
import com.music.musicflame.data.MomentsRepository
import com.music.musicflame.data.SongLibraryHolder
import com.music.musicflame.data.TrashRepository

/**
 * Lógica de Momentos (fragmentos favoritos de la canción) que antes vivía como funciones
 * locales dentro de FullScreenPlayer. Los estados se siguen creando con remember en
 * rememberPlayerMoments() y se leen/escriben igual que antes.
 */
@Stable
internal class PlayerMoments(
    private val context: Context,
    val repo: MomentsRepository,
    val momentsState: MutableState<List<Moment>>,
    val markStartState: MutableState<Long?>,
    val showMomentsDialogState: MutableState<Boolean>,
    val showAllMomentsDialogState: MutableState<Boolean>,
    private val playerManager: MusicPlayerManager,
    private val currentPositionMsState: MutableLongState,
    private val song: Song
) {
    private var moments by momentsState
    private var markStartMs by markStartState
    private val highlightsActive get() = playerManager.highlightsActive.value

    private fun toast(msg: String) = android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()

    private fun saveMoment(startMs: Long, endMs: Long) {
        if (repo.addMoment(song.path, startMs, endMs) != null) {
            moments = repo.getMoments(song.path)
            toast(context.getString(R.string.fp_moment_saved))
        } else {
            toast(context.getString(R.string.fp_too_short, MomentsRepository.MIN_DURATION_MS / 1000))
        }
    }

    // Un toque: marca inicio; segundo toque: marca fin y guarda.
    fun onMomentTap() {
        if (highlightsActive) { toast(context.getString(R.string.fp_exit_highlights)); return }
        val pos = currentPositionMsState.longValue
        val start = markStartMs
        if (start == null) {
            markStartMs = pos
            toast(context.getString(R.string.fp_start_marked))
        } else {
            markStartMs = null
            saveMoment(start, pos)
        }
    }

    // Mantener presionado: guarda los últimos 15 s (para cuando el coro ya pasó).
    fun onMomentLongPress() {
        if (highlightsActive) { toast(context.getString(R.string.fp_exit_highlights)); return }
        val pos = currentPositionMsState.longValue
        markStartMs = null
        saveMoment((pos - MomentsRepository.QUICK_DURATION_MS).coerceAtLeast(0L), pos)
    }

    fun jumpToMoment(forward: Boolean) {
        if (moments.isEmpty()) return
        val pos = currentPositionMsState.longValue
        val target = if (forward) {
            moments.firstOrNull { it.startMs > pos + 500L } ?: moments.first()
        } else {
            moments.lastOrNull { it.startMs < pos - 1500L } ?: moments.last()
        }
        playerManager.seekTo(target.startMs)
        currentPositionMsState.longValue = target.startMs
    }

    // Highlights: cola con UN momento (al azar) de cada canción que tenga, en orden aleatorio.
    fun toggleHighlights(effectiveSongList: List<Song>, onSongListChange: (List<Song>) -> Unit) {
        if (highlightsActive) {
            // Salir: sigue con esas mismas canciones completas.
            playerManager.playSongKeepingContext(song, effectiveSongList)
            toast(context.getString(R.string.fp_highlights_off))
            return
        }
        val all = repo.getAll()
        val trashedIds = try { TrashRepository(context).getTrash().map { it.song.id }.toSet() } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); emptySet() }
        val candidates = SongLibraryHolder.songs.filter { s ->
            s.id !in trashedIds && all[s.path].orEmpty().isNotEmpty()
        }
        if (candidates.isEmpty()) {
            toast(context.getString(R.string.fp_no_moments_toast))
            return
        }
        val shuffled = candidates.shuffled()
        val clips = shuffled.associate { s ->
            val m = requireNotNull(all[s.path]) { "all es null" }.random()
            s.id to (m.startMs to m.endMs)
        }
        onSongListChange(shuffled)
        playerManager.playHighlights(shuffled, clips)
        toast(context.getString(R.string.fp_highlights_n, shuffled.size))
    }
}

@Composable
internal fun rememberPlayerMoments(
    song: Song,
    context: Context,
    playerManager: MusicPlayerManager,
    currentPositionMsState: MutableLongState
): PlayerMoments {
    // --- MOMENTOS (fragmentos favoritos de la canción) ---
    val momentsRepo = remember { MomentsRepository(context) }
    val momentsState = remember(song.path) { mutableStateOf(momentsRepo.getMoments(song.path)) }
    val markStartState = remember(song.id) { mutableStateOf<Long?>(null) }
    val showMomentsDialogState = remember { mutableStateOf(false) }
    val showAllMomentsDialogState = remember { mutableStateOf(false) }
    return PlayerMoments(
        context, momentsRepo, momentsState, markStartState,
        showMomentsDialogState, showAllMomentsDialogState,
        playerManager, currentPositionMsState, song
    )
}

/** Diálogos de Momentos (lista de la canción actual y administrador global). */
@Composable
internal fun PlayerMomentsDialogs(
    song: Song,
    playerManager: MusicPlayerManager,
    momentsCtl: PlayerMoments,
    currentPositionMsState: MutableLongState
) {
    val momentsRepo = momentsCtl.repo
    var moments by momentsCtl.momentsState
    var showMomentsDialog by momentsCtl.showMomentsDialogState
    var showAllMomentsDialog by momentsCtl.showAllMomentsDialogState
    if (showAllMomentsDialog) {
        AllMomentsDialog(
            repo = momentsRepo,
            onDismiss = { showAllMomentsDialog = false },
            onChanged = { moments = momentsRepo.getMoments(song.path) }
        )
    }

    if (showMomentsDialog) {
        MomentsDialog(
            moments = moments,
            durationMs = if (playerManager.duration > 0) playerManager.duration else song.duration,
            onDismiss = { showMomentsDialog = false },
            onSeek = { ms -> playerManager.seekTo(ms); currentPositionMsState.longValue = ms },
            onDelete = { m ->
                momentsRepo.deleteMoment(song.path, m.id)
                moments = momentsRepo.getMoments(song.path)
                if (moments.isEmpty()) showMomentsDialog = false
            },
            onUpdate = { m, s2, e2 ->
                val ok = momentsRepo.updateMoment(song.path, m.id, s2, e2)
                moments = momentsRepo.getMoments(song.path)
                ok
            },
            onDeleteAll = {
                moments.forEach { momentsRepo.deleteMoment(song.path, it.id) }
                moments = momentsRepo.getMoments(song.path)
                showMomentsDialog = false
            }
        )
    }
}

/** Lista de Momentos de la canción actual: ir al inicio, ajustar inicio/fin o borrar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MomentsDialog(
    moments: List<Moment>,
    durationMs: Long,
    onDismiss: () -> Unit,
    onSeek: (Long) -> Unit,
    onDelete: (Moment) -> Unit,
    onUpdate: (Moment, Long, Long) -> Boolean,
    onDeleteAll: () -> Unit
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    var confirmDeleteAll by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fp_song_moments)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                moments.forEach { m ->
                    key(m.id) {
                        var range by remember(m.id, m.startMs, m.endMs) {
                            mutableStateOf(m.startMs.toFloat()..m.endMs.toFloat())
                        }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${formatDuration(range.start.toLong())} – ${formatDuration(range.endInclusive.toLong())}",
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onSeek(m.startMs) }) {
                                    Icon(Icons.Filled.PlayArrow, stringResource(R.string.fp_go_to_moment))
                                }
                                IconButton(onClick = { onDelete(m) }) {
                                    Icon(Icons.Filled.Delete, stringResource(R.string.fp_delete_moment), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (durationMs > 0) {
                                RangeSlider(
                                    value = range,
                                    onValueChange = { range = it },
                                    valueRange = 0f..durationMs.toFloat(),
                                    onValueChangeFinished = {
                                        val ok = onUpdate(m, range.start.toLong(), range.endInclusive.toLong())
                                        if (!ok) {
                                            range = m.startMs.toFloat()..m.endMs.toFloat()
                                            android.widget.Toast.makeText(
                                                context,
                                                composeResources.getString(R.string.fp_min_duration, MomentsRepository.MIN_DURATION_MS / 1000),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_close)) } },
        dismissButton = {
            TextButton(onClick = {
                if (confirmDeleteAll) onDeleteAll() else confirmDeleteAll = true
            }) {
                Text(
                    if (confirmDeleteAll) stringResource(R.string.fp_sure) else stringResource(R.string.fp_delete_all),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    )
}

/** Administrador global: todos los momentos de la biblioteca, para borrar los que no quieras. */
@Composable
internal fun AllMomentsDialog(
    repo: MomentsRepository,
    onDismiss: () -> Unit,
    onChanged: () -> Unit
) {
    var all by remember { mutableStateOf(repo.getAll()) }
    var confirmWipe by remember { mutableStateOf(false) }
    // Ruta -> canción de la biblioteca (para mostrar título/artista). Si ya no existe el
    // archivo se muestra el nombre del archivo.
    val songsByPath = remember { SongLibraryHolder.songs.associateBy { it.path } }
    val entries = all.entries
        .filter { it.value.isNotEmpty() }
        .sortedBy { (songsByPath[it.key]?.title ?: it.key).lowercase() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fp_all_moments)) },
        text = {
            if (entries.isEmpty()) {
                Text(stringResource(R.string.fp_no_moments))
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    entries.forEach { (path, list) ->
                        val s = songsByPath[path]
                        Column {
                            Text(
                                text = s?.title ?: path.substringAfterLast('/'),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (s != null) {
                                Text(
                                    text = s.artist,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            list.sortedBy { it.startMs }.forEach { m ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${formatDuration(m.startMs)} – ${formatDuration(m.endMs)}",
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        repo.deleteMoment(path, m.id)
                                        all = repo.getAll()
                                        onChanged()
                                    }) {
                                        Icon(Icons.Filled.Delete, stringResource(R.string.fp_delete_moment), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.main_close)) } },
        dismissButton = {
            if (entries.isNotEmpty()) {
                TextButton(onClick = {
                    if (confirmWipe) {
                        all.forEach { (path, list) -> list.forEach { repo.deleteMoment(path, it.id) } }
                        all = repo.getAll()
                        confirmWipe = false
                        onChanged()
                    } else {
                        confirmWipe = true
                    }
                }) {
                    Text(
                        if (confirmWipe) stringResource(R.string.fp_sure) else stringResource(R.string.fp_delete_all),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    )
}
