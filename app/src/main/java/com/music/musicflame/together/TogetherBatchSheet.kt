package com.music.musicflame.together

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.R
import com.music.musicflame.data.Song
import com.music.musicflame.ui.components.AlbumArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private fun mbText(bytes: Long): String = String.format(Locale.getDefault(), "%.1f", bytes / (1024.0 * 1024.0))

@Composable
private fun SongCover(song: Song, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(modifier) {
        AlbumArt(
            albumArtUri = song.albumArtUri,
            size = size,
            cornerRadius = 10.dp,
            shape = LocalAlbumArtShape.current,
            filePath = song.path,
            isCustomCover = song.hasCustomCover
        )
    }
}

/**
 * Hoja inferior de "En compañía" al tocar una canción de un álbum, artista o género:
 * 1) elegir entre reproducir solo esa canción o seleccionar varias (que sumen <= 25 MB);
 * 2) si elige seleccionar, lista con casillas, barra de MB, buscador y botón para pasarlas a la sala.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogetherBatchFlow(
    offer: TogetherBatchOffer,
    onJustThis: () -> Unit,
    onSend: (List<Song>) -> Unit,
    onDismiss: () -> Unit
) {
    var picking by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        if (!picking) {
            ChoiceContent(offer, onJustThis = onJustThis, onPick = { picking = true })
        } else {
            PickContent(offer, onSend = onSend)
        }
    }
}

@Composable
private fun ChoiceContent(offer: TogetherBatchOffer, onJustThis: () -> Unit, onPick: () -> Unit) {
    // Las carátulas de "cartas": la tocada y las que le siguen en la lista.
    val preview = remember(offer) { (listOf(offer.song) + offer.list.filter { it.id != offer.song.id }).take(3) }
    val outline = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                .border(BorderStroke(1.dp, outline), RoundedCornerShape(16.dp))
                .clickable(onClick = onJustThis).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            SongCover(offer.song, 64.dp)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.tgq_batch_one), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        Text(
            stringResource(R.string.tgq_batch_or),
            modifier = Modifier.padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            Modifier.weight(1.25f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                .border(BorderStroke(2.dp, accent), RoundedCornerShape(16.dp))
                .clickable(onClick = onPick).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(Modifier.width(120.dp).height(84.dp)) {
                // La tocada va al frente y al centro; las otras detrás, ladeadas. Se dibujan de atrás hacia delante.
                val spots = listOf(Triple(30.dp, 4.dp, 0f), Triple(0.dp, 16.dp, -12f), Triple(60.dp, 16.dp, 12f))
                for (i in preview.indices.reversed()) {
                    val (x, y, rot) = spots[i]
                    SongCover(preview[i], 56.dp, Modifier.offset(x, y).graphicsLayer { rotationZ = rot })
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.tgq_batch_pick), style = MaterialTheme.typography.labelLarge, color = accent, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.tgq_batch_pick_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun PickContent(offer: TogetherBatchOffer, onSend: (List<Song>) -> Unit) {
    // Los tamaños se leen fuera del hilo principal (un artista puede tener decenas de canciones).
    val sizes by produceState<Map<Long, Long?>>(emptyMap(), offer) {
        value = withContext(Dispatchers.IO) { offer.list.associate { it.id to shareableSize(it) } }
    }
    val loaded = sizes.isNotEmpty()
    var chosen by remember(offer) { mutableStateOf(setOf(offer.song.id)) }
    var query by remember { mutableStateOf("") }
    val used = chosen.sumOf { sizes[it] ?: 0L }
    val shown = remember(query, offer) {
        val q = query.trim()
        if (q.isEmpty()) offer.list
        else offer.list.filter { it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true) }
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tgq_batch_pick_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.tgq_batch_used, mbText(used), TogetherBatchLogic.BUDGET_BYTES / (1024 * 1024)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (used.toFloat() / TogetherBatchLogic.BUDGET_BYTES).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.tgq_batch_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
        )
        LazyColumn(Modifier.weight(1f).padding(top = 4.dp)) {
            items(shown, key = { it.id }) { s ->
                val size = sizes[s.id]
                val isChosen = s.id in chosen
                val canAdd = size != null && TogetherBatchLogic.fits(used, size)
                val enabled = loaded && (isChosen || canAdd)
                Row(
                    Modifier.fillMaxWidth()
                        .alpha(if (!loaded || enabled) 1f else 0.4f)
                        .clickable(enabled = enabled) { chosen = if (isChosen) chosen - s.id else chosen + s.id }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = isChosen, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    SongCover(s, 40.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        val sub = when {
                            !loaded -> s.artist
                            size == null -> stringResource(R.string.tgq_batch_cant_share)
                            !enabled -> stringResource(R.string.tgq_batch_size_nofit, mbText(size))
                            else -> stringResource(R.string.tgq_batch_size, mbText(size))
                        }
                        Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Button(
            onClick = { onSend(TogetherBatchLogic.orderFor(offer.song, offer.list, chosen)) },
            enabled = chosen.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
        ) {
            Text(stringResource(R.string.tgq_batch_send, chosen.size))
        }
    }
}
