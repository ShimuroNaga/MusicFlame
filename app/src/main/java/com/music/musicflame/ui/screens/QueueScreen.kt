package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import com.music.musicflame.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import com.music.musicflame.data.loadSongsFromDevice
import com.music.musicflame.ui.components.AlbumArt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// --- Motor de arrastre/reordenamiento de la lista ---
// Patrón estándar para reorder con LazyColumn en Compose (no hay soporte nativo):
// el ítem que se arrastra se "levanta" visualmente con un translationY, y cuando su
// centro cruza el ítem vecino, se dispara onMove(from, to). draggingItemIndex se
// identifica por el índice que YA conocemos desde itemsIndexed (no hace falta
// adivinarlo tocando cualquier parte de la fila), así el arrastre solo puede
// empezar desde el propio icono de "3 puntitos".
private class QueueDragState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val onMove: (from: Int, to: Int) -> Unit,
    private val onSwap: () -> Unit = {}
) {
    var draggingItemIndex by mutableStateOf<Int?>(null)
        private set
    private var draggedDistance by mutableStateOf(0f)
    private var draggingItemInitialOffset by mutableStateOf(0)
    private var autoScrollJob: Job? = null

    private val draggingItemLayoutInfo
        get() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == draggingItemIndex }

    val draggingItemOffset: Float
        get() = draggingItemLayoutInfo?.let { item ->
            draggingItemInitialOffset + draggedDistance - item.offset
        } ?: 0f

    fun onDragStart(index: Int) {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
        draggingItemIndex = index
        draggingItemInitialOffset = item.offset
        draggedDistance = 0f
    }

    // El item sigue al dedo 1:1 (sin animación de por medio, se mueve exactamente
    // lo que se mueve el dedo): así se siente "libre" en vez de tironeado.
    fun onDrag(delta: Offset) {
        draggedDistance += delta.y
        val draggingItem = draggingItemLayoutInfo ?: return
        val startOffset = draggingItem.offset + draggingItemOffset
        val endOffset = startOffset + draggingItem.size
        val middleOffset = (startOffset + endOffset) / 2f

        val targetItem = listState.layoutInfo.visibleItemsInfo.find { item ->
            middleOffset.toInt() in item.offset..(item.offset + item.size) && item.index != draggingItem.index
        }

        if (targetItem != null) {
            onMove(draggingItem.index, targetItem.index)
            draggingItemIndex = targetItem.index
            onSwap()
        }

        checkForAutoScroll()
    }

    // --- Auto-scroll: si arrastro el item hasta cerca del borde superior/inferior
    // visible de la lista, esta se desplaza sola mientras siga ahí, como en
    // Spotify/YT Music. Antes, al llegar al borde, el arrastre simplemente se
    // "topaba" y no dejaba seguir moviendo la canción (sensación de "duro").
    private fun checkForAutoScroll() {
        val draggingItem = draggingItemLayoutInfo
        if (draggingItem == null) {
            autoScrollJob?.cancel()
            return
        }
        val startOffset = draggingItem.offset + draggingItemOffset
        val endOffset = startOffset + draggingItem.size
        val viewportStart = listState.layoutInfo.viewportStartOffset
        val viewportEnd = listState.layoutInfo.viewportEndOffset
        val edgeZone = 100f

        val speed = when {
            startOffset < viewportStart + edgeZone -> -18f
            endOffset > viewportEnd - edgeZone -> 18f
            else -> 0f
        }

        if (speed == 0f) {
            autoScrollJob?.cancel()
            return
        }

        if (autoScrollJob?.isActive == true) return

        autoScrollJob = scope.launch {
            while (isActive) {
                val item = draggingItemLayoutInfo ?: break
                val s = item.offset + draggingItemOffset
                val e = s + item.size
                val vs = listState.layoutInfo.viewportStartOffset
                val ve = listState.layoutInfo.viewportEndOffset
                val currentSpeed = when {
                    s < vs + edgeZone -> -18f
                    e > ve - edgeZone -> 18f
                    else -> 0f
                }
                if (currentSpeed == 0f) break
                val consumed = listState.scrollBy(currentSpeed)
                // Compensa el scroll para que el item se mantenga "pegado" al dedo.
                draggedDistance += consumed
                delay(16)
            }
        }
    }

    fun onDragEnd() {
        autoScrollJob?.cancel()
        draggingItemIndex = null
        draggedDistance = 0f
        draggingItemInitialOffset = 0
    }

    fun onDragCancel() = onDragEnd()
}

@Composable
private fun rememberQueueDragState(
    listState: LazyListState,
    onMove: (from: Int, to: Int) -> Unit,
    onSwap: () -> Unit = {}
): QueueDragState {
    val scope = rememberCoroutineScope()
    return remember(listState) { QueueDragState(listState, scope, onMove, onSwap) }
}

// Botón cuadrado flotante, mismo estilo que el usado en SongScreen para la barra inferior.
@Composable
private fun QueueFab(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    hasBackgroundImage: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        shape = RoundedCornerShape(14.dp),
        color = when {
            highlighted -> MaterialTheme.colorScheme.primary
            hasBackgroundImage -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
            else -> MaterialTheme.colorScheme.secondaryContainer
        },
        contentColor = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 3.dp
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * Pantalla de COLA editable, accesible solo desde el reproductor a pantalla completa.
 * Muestra el orden REAL de reproducción (respeta el mezclar/mix si está activo) y
 * permite reordenarlo a mano en "modo reordenar".
 */
@Composable
fun QueueScreen(
    playerManager: MusicPlayerManager,
    currentSong: Song?,
    adaptiveContentColor: androidx.compose.ui.graphics.Color,
    hasBackgroundImage: Boolean,
    onClose: () -> Unit,
    onSongClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRounded = LocalUseRoundCorners.current
    val albumArtShape = LocalAlbumArtShape.current
    val cardRadius = if (isRounded) 16.dp else 0.dp
    val albumRadius = if (isRounded) 8.dp else 0.dp

    val queue = playerManager.queue
    val isShuffleOn = playerManager.shuffleEnabledState.value

    val reorderModeActiveState = remember { mutableStateOf<Boolean>(false) }
    var reorderModeActive by reorderModeActiveState
    val showAddSongsDialogState = remember { mutableStateOf<Boolean>(false) }
    var showAddSongsDialog by showAddSongsDialogState
    var bottomButtonsVisible by remember { mutableStateOf(true) }

    val listState = rememberLazyListState()

    // Mismo patrón que SongScreen: ocultar la barra inferior al bajar, mostrarla al subir.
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

    val haptics = LocalHapticFeedback.current

    val dragState = rememberQueueDragState(
        listState = listState,
        onMove = { from, to -> playerManager.moveQueueItem(from, to) },
        onSwap = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    )

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // --- Cabecera ---
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QueueScreenSeccion2(onClose, adaptiveContentColor)
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.q_title),
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = adaptiveContentColor
                    )
                    Text(
                        text = if (isShuffleOn) stringResource(R.string.q_songs_shuffled, queue.size) else stringResource(R.string.q_songs, queue.size),
                        fontSize = 12.sp,
                        color = adaptiveContentColor.copy(alpha = 0.6f)
                    )
                }
                QueueScreenSeccion3(playerManager)
            }

            if (queue.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.q_empty),
                        color = adaptiveContentColor.copy(alpha = 0.6f)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    itemsIndexed(queue, key = { _, song -> song.id }) { index, song ->
                        val isCurrent = currentSong?.id == song.id
                        val isBeingDragged = dragState.draggingItemIndex == index

                        val npColors = if (isCurrent) com.music.musicflame.ui.components.nowPlayingCardColors() else null
                        val containerColor = when {
                            npColors != null -> npColors.container
                            // Tono ligeramente más claro mientras se arrastra, para reforzar
                            // la sensación de que el item está "levantado" del resto.
                            isBeingDragged -> MaterialTheme.colorScheme.surfaceContainerHighest
                            hasBackgroundImage -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.70f)
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }

                        // shadowElevation de graphicsLayer trabaja en PÍXELES, no en dp.
                        // Antes se pasaba "12f" a secas (~4dp reales o menos según densidad),
                        // por eso la sombra casi no se notaba. Se convierte bien y se anima
                        // para que suba/baje suavemente en vez de aparecer de golpe.
                        val density = LocalDensity.current
                        val elevationPx by animateFloatAsState(
                            targetValue = with(density) { (if (isBeingDragged) 12.dp else 0.dp).toPx() },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessHigh
                            ),
                            label = "queueItemElevation"
                        )
                        // Pequeño "pop" de escala al levantar el item, como en Spotify/YT Music.
                        // StiffnessHigh para que reaccione casi al instante al tocar (nada de
                        // demora perceptible, que era parte de la sensación de "duro").
                        val scale by animateFloatAsState(
                            targetValue = if (isBeingDragged) 1.04f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessHigh
                            ),
                            label = "queueItemScale"
                        )

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                // El item arrastrado se dibuja por encima de los demás
                                // (si no, su sombra/escala quedarían tapadas al pasar sobre ellos).
                                .zIndex(if (isBeingDragged) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isBeingDragged) dragState.draggingItemOffset else 0f
                                    scaleX = scale
                                    scaleY = scale
                                    shadowElevation = elevationPx
                                    // OJO: sin .clip() aquí. Card ya recorta con su propio
                                    // "shape" más abajo; si se recorta también en este layer,
                                    // se corta la sombra que graphicsLayer dibuja hacia afuera.
                                }
                                // Solo los items que NO se están arrastrando animan su
                                // reacomodo automático (posición controlada por LazyColumn).
                                // El que se arrastra ya tiene su posición manual vía
                                // translationY, así que animateItem() lo pelearía.
                                .then(if (!isBeingDragged) Modifier.animateItem() else Modifier)
                                // --- Agarre libre: en modo reordenar, con mantener presionado
                                // en CUALQUIER parte de la fila (no solo el icono) se levanta la
                                // canción y se arrastra libremente seguiendo el dedo. El icono de
                                // "3 puntitos" se deja solo como pista visual de que se puede
                                // reordenar, ya no es el único punto que responde al gesto. ---
                                .then(
                                    if (reorderModeActive) {
                                        Modifier.pointerInput(index) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    dragState.onDragStart(index)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragState.onDrag(dragAmount)
                                                },
                                                onDragEnd = { dragState.onDragEnd() },
                                                onDragCancel = { dragState.onDragCancel() }
                                            )
                                        }
                                    } else Modifier
                                )
                                .clickable(enabled = !reorderModeActive) { onSongClick(song) },
                            colors = CardDefaults.cardColors(containerColor = containerColor),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (hasBackgroundImage || isBeingDragged) 0.dp else 4.dp),
                            shape = RoundedCornerShape(cardRadius)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                // --- Icono de "3 puntitos": ahora es solo una PISTA VISUAL de que
                                // la fila es arrastrable. El gesto real de arrastre ya no vive
                                // aquí (era un blanco muy chico y por eso costaba "agarrar" bien
                                // la canción); ahora se puede mantener presionado en cualquier
                                // parte de la fila (ver pointerInput en el Card de más arriba). ---
                                QueueScreenSeccion1(reorderModeActive, adaptiveContentColor)
                                AlbumArt(song.albumArtUri, 50.dp, albumRadius, albumArtShape, filePath = song.path, isCustomCover = song.hasCustomCover)

                                Column(modifier = Modifier.padding(start = 16.dp).weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = song.title,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = npColors?.content ?: adaptiveContentColor
                                        )
                                    }
                                    Text(
                                        text = song.artist,
                                        fontSize = 13.sp,
                                        color = (npColors?.content ?: adaptiveContentColor).copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }

        AnimatedVisibility(
            visible = bottomButtonsVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            QueueScreenSeccion4(reorderModeActiveState, hasBackgroundImage, showAddSongsDialogState)
        }
    }

    if (showAddSongsDialog) {
        AddSongsToQueueDialog(
            alreadyInQueue = queue.map { it.id }.toSet(),
            onDismiss = { showAddSongsDialog = false },
            onConfirm = { selected ->
                playerManager.addToQueue(selected)
                showAddSongsDialog = false
            }
        )
    }
}

@Composable
private fun QueueScreenSeccion4(
    reorderModeActiveState: androidx.compose.runtime.MutableState<Boolean>,
    hasBackgroundImage: Boolean,
    showAddSongsDialogState: androidx.compose.runtime.MutableState<Boolean>,
) {
    var reorderModeActive by reorderModeActiveState
    var showAddSongsDialog by showAddSongsDialogState
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // El "+" se oculta mientras el modo reordenar está activo (no tiene
        // sentido agregar canciones a mitad de un reordenamiento). Se deja un
        // espacio del mismo tamaño para que el botón de reordenar no se mueva.
        if (reorderModeActive) {
            Spacer(modifier = Modifier.size(48.dp))
        } else {
            QueueFab(
                icon = Icons.Filled.Add,
                contentDescription = stringResource(R.string.q_add_songs),
                hasBackgroundImage = hasBackgroundImage,
                onClick = { showAddSongsDialog = true }
            )
        }

        QueueFab(
            icon = Icons.Filled.Reorder,
            contentDescription = stringResource(R.string.q_reorder),
            hasBackgroundImage = hasBackgroundImage,
            highlighted = reorderModeActive,
            onClick = { reorderModeActive = !reorderModeActive }
        )
    }
}

@Composable
private fun QueueScreenSeccion3(
    playerManager: MusicPlayerManager,
) {
    val isShuffleOn = playerManager.shuffleEnabledState.value
    if (isShuffleOn) {
        Icon(
            imageVector = Icons.Filled.Shuffle,
            contentDescription = stringResource(R.string.q_shuffled),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun QueueScreenSeccion2(
    onClose: () -> Unit,
    adaptiveContentColor: androidx.compose.ui.graphics.Color,
) {
    IconButton(onClick = onClose) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.q_back),
            tint = adaptiveContentColor
        )
    }
}

@Composable
private fun QueueScreenSeccion1(
    reorderModeActive: Boolean,
    adaptiveContentColor: androidx.compose.ui.graphics.Color,
) {
    AnimatedVisibility(visible = reorderModeActive) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.DragIndicator,
                contentDescription = stringResource(R.string.q_hold_reorder),
                tint = adaptiveContentColor.copy(alpha = 0.6f)
            )
        }
    }

}

// Selector simple de canciones del dispositivo para agregar a la cola actual.
@Composable
private fun AddSongsToQueueDialog(
    alreadyInQueue: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (List<Song>) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { com.music.musicflame.data.SongLibraryHolder.ensureLoaded(context) }
    val allSongs = com.music.musicflame.data.SongLibraryHolder.songs
    var query by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<Long>() }

    val filtered = remember(query, allSongs) {
        if (query.isBlank()) allSongs
        else allSongs.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.q_add_to_queue), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.q_search_hint)) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) }
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    itemsIndexed(filtered, key = { _, s -> s.id }) { _, song ->
                        val isSelected = selectedIds.contains(song.id)
                        val alreadyQueued = alreadyInQueue.contains(song.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !alreadyQueued) {
                                    if (isSelected) selectedIds.remove(song.id) else selectedIds.add(song.id)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = isSelected || alreadyQueued, onCheckedChange = null, enabled = !alreadyQueued)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (alreadyQueued) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (alreadyQueued) stringResource(R.string.q_already) else song.artist,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedIds.isNotEmpty(),
                onClick = {
                    val songsToAdd = allSongs.filter { selectedIds.contains(it.id) }
                    onConfirm(songsToAdd)
                }
            ) { Text(stringResource(R.string.q_add_n, selectedIds.size)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}