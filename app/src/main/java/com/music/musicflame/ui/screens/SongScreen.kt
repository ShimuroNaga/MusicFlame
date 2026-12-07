package com.music.musicflame.ui.screens

import com.music.musicflame.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.music.musicflame.ui.components.FormatCodeText
import com.music.musicflame.ui.components.rawDisplayTitle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.SearchMode
import com.music.musicflame.data.*
import com.music.musicflame.ui.components.AlbumArt
import com.music.musicflame.ui.components.SongListSkeleton
import com.music.musicflame.ui.theme.LocalAppTextColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import com.music.musicflame.api.bestUrl
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// Botón cuadrado, con elevación, para la barra flotante de selección/orden.
@Composable
private fun MFIconButton(
    icon: ImageVector,
    contentDescription: String,
    hasBackgroundImage: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (hasBackgroundImage) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f) else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 3.dp
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, modifier = Modifier.size(22.dp))
        }
    }
}

// Barrita de scroll simple, tipo "scrollbar" de escritorio, que indica en qué parte
// de la lista estás. Solo se muestra si hay más canciones de las que caben en pantalla.
@Composable
private fun ListScrollbar(listState: LazyListState, modifier: Modifier = Modifier) {
    val layoutInfo = listState.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleItems = layoutInfo.visibleItemsInfo.size

    if (totalItems == 0 || visibleItems == 0 || visibleItems >= totalItems) return

    BoxWithConstraints(modifier = modifier.width(4.dp)) {
        val density = LocalDensity.current
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val thumbRatio = (visibleItems.toFloat() / totalItems.toFloat()).coerceIn(0.08f, 1f)
        val thumbHeightPx = trackHeightPx * thumbRatio
        val maxScrollableItems = (totalItems - visibleItems).coerceAtLeast(1)
        val scrollProgress = (listState.firstVisibleItemIndex.toFloat() / maxScrollableItems.toFloat()).coerceIn(0f, 1f)
        val offsetPx = (trackHeightPx - thumbHeightPx) * scrollProgress

        Box(
            modifier = Modifier
                .offset { IntOffset(0, offsetPx.roundToInt()) }
                .width(4.dp)
                .height(with(density) { thumbHeightPx.toDp() })
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
        )
    }
}

/** Filtros de la hoja (Artista / Álbum / Año / Género) agrupados en un solo valor comparable. */
private data class FilterState(
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val genre: String? = null
)

/** Todo lo que determina la lista local mostrada; snapshotFlow emite uno nuevo solo si algo cambia. */
private data class LocalListQuery(
    val sort: SortType,
    val songs: List<Song>,
    val text: String,
    val filters: FilterState
)

private fun sortAndFilterSongs(q: LocalListQuery): List<Song> {
    val titleOrder = compareBy(String.CASE_INSENSITIVE_ORDER) { s: Song -> s.title }
    val sortedBase = when (q.sort) {
        SortType.DATE_CREATED -> q.songs.sortedByDescending { it.dateAdded }
        SortType.A_Z -> q.songs.sortedWith(titleOrder)
        SortType.Z_A -> q.songs.sortedWith(titleOrder.reversed())
    }
    val textFiltered = if (q.text.isBlank()) {
        sortedBase
    } else {
        sortedBase.filter {
            it.title.contains(q.text, ignoreCase = true) || it.artist.contains(q.text, ignoreCase = true)
        }
    }
    val f = q.filters
    return textFiltered.filter { song ->
        (f.artist == null || song.artist == f.artist) &&
            (f.album == null || song.album == f.album) &&
            (f.year == null || song.year == f.year) &&
            (f.genre == null || song.genre == f.genre)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SongsScreen(
    modifier: Modifier = Modifier,
    onSongClick: (Song, List<Song>) -> Unit = { _, _ -> },
    hasBackgroundImage: Boolean = false,
    searchQuery: String = "",
    searchMode: SearchMode = SearchMode.LOCAL,
    selectedSongs: List<Song> = emptyList(),
    onToggleSelection: (Song) -> Unit = {},
    youtubeRecommendedSongs: List<Song> = emptyList(),
    // true mientras MainActivity descarga los videos en tendencia / recomendados de YouTube.
    youtubeRecommendedLoading: Boolean = false,
    isYoutubeLoggedIn: Boolean = false,
    // --- NUEVOS PARÁMETROS ---
    favoriteIds: Set<Long> = emptySet(),
    onToggleFavorite: (Song) -> Unit = {},
    syncedFileNames: Set<String> = emptySet(),
    // --- MODO DE SELECCIÓN POR TAP (sin necesidad de mantener presionado) ---
    selectionModeActive: Boolean = false,
    onToggleSelectionModeButton: () -> Unit = {},
    // --- Aplica cambios de carátula/nombre AL INSTANTE sobre la lista ya cargada,
    // sin releer todo el dispositivo. patchTrigger debe cambiar (ej. un contador
    // incremental) cada vez que hay nuevos pendingPatches que aplicar. ---
    patchTrigger: Int = 0,
    pendingPatches: List<SongEditPatch> = emptyList(),
    // Cambia (contador incremental) cada vez que la letra guardada de alguna
    // canción se modifica desde otra pantalla (ej. al borrarla o encontrarla
    // desde el reproductor a pantalla completa), para refrescar el icono de
    // "letra disponible" sin tener que recargar toda la lista.
    lyricsRefreshTrigger: Int = 0,
    // NUEVO: id de la canción sonando ahora (playerManager.currentSong?.id), para
    // pintar el icono de "sonando" al lado de su título en la lista.
    currentPlayingSongId: Long? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trashRepo = remember { TrashRepository(context) }

    // Listas INMUTABLES en un solo State: reemplazarlas es una sola escritura de snapshot (antes
    // clear()+addAll() sobre un SnapshotStateList con miles de canciones = miles de escrituras, una
    // invalidación intermedia con la lista vacía y parpadeo). LazyColumn lee una sola referencia.
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var displaySongs by remember { mutableStateOf<List<Song>>(emptyList()) }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    // true desde que el usuario escribe algo en modo YouTube hasta que llega la respuesta (o
    // falla). Sirve para mostrar el skeleton en vez de la lista vieja / el spinner.
    var isSearchingYoutube by remember { mutableStateOf(false) }

    val isRefreshing = remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    val sortType = remember { mutableStateOf(SortType.DATE_CREATED) }
    val showSortMenu = remember { mutableStateOf(false) }

    // --- NUEVO: Filtros del buscador (Artista / Álbum / Año / Género) ---
    // Complementan la búsqueda por texto que ya existía; no la reemplazan.
    var showFilterSheet by remember { mutableStateOf(false) }
    var filterArtist by remember { mutableStateOf<String?>(null) }
    var filterAlbum by remember { mutableStateOf<String?>(null) }
    var filterYear by remember { mutableStateOf<Int?>(null) }
    var filterGenre by remember { mutableStateOf<String?>(null) }
    val activeFilterCount = listOfNotNull(filterArtist, filterAlbum, filterYear, filterGenre).size
    val listState = rememberLazyListState()

    // --- Mostrar/ocultar los botones inferiores según la dirección del scroll ---
    // Scroll down (hacia abajo) = se ocultan. Scroll up (hacia arriba) = reaparecen.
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

    val isSelectionMode = selectedSongs.isNotEmpty() || selectionModeActive

    val isRounded = LocalUseRoundCorners.current
    val albumArtShape = LocalAlbumArtShape.current
    val cardRadius = if (isRounded) 16.dp else 0.dp
    val albumRadius = if (isRounded) 8.dp else 0.dp

    // Color de texto normal para toda la pantalla, controlado desde Ajustes > Color de texto.
    val normalTextColor = LocalAppTextColor.current

    // Sube cada vez que la lista local se vuelve a copiar de la librería, para que el
    // efecto de orden/filtros se reejecute aunque el tamaño no cambie (ej. llegan los géneros).
    val songsVersion = remember { mutableStateOf(0) }
    val refreshSongs = {
        val trashedIds = trashRepo.getTrash().map { it.song.id }
        val loaded = com.music.musicflame.data.SongLibraryHolder.songs
        val trashedSet = trashedIds.toHashSet()
        songs = loaded.filter { it.id !in trashedSet }
        songsVersion.value = songsVersion.value + 1
    }

    // NUEVO: la lista de esta pantalla ahora SIGUE a SongLibraryHolder. Antes se copiaba
    // una sola vez al entrar (y al hacer pull-to-refresh), por eso una canción nueva solo
    // aparecía saliendo y volviendo a entrar. Ahora cada vez que la librería cambia
    // (ContentObserver de MediaStore / onResume / ediciones) se vuelve a copiar sola.
    val libraryDeviceSongs = com.music.musicflame.data.SongLibraryHolder.songs
    LaunchedEffect(libraryDeviceSongs) {
        refreshSongs()
    }

    val lyricsRepo = remember { LyricsRepository(context) }
    // IDs de canciones que sabemos tienen letra disponible (guardada de antes o
    // encontrada por el escaneo automático). Vive en memoria para no releer el
    // JSON guardado en cada recomposición de cada fila de la lista.
    val lyricsAvailableIds = remember { mutableStateOf(setOf<Long>()) }

    LaunchedEffect(Unit) {
        com.music.musicflame.data.SongLibraryHolder.ensureLoaded(context)
        refreshSongs()
        // ANTES: songs.filter { lyricsRepo.hasLyrics(it.id) } releía y parseaba el JSON
        // completo de letras guardadas una vez POR CADA canción de la librería, todo
        // en el hilo principal dentro de este LaunchedEffect(Unit) -> con librerías
        // grandes eso se sentía como un freeze de ~1-2s la primera vez que se entraba
        // a esta pantalla (después ya no, porque LaunchedEffect(Unit) no se repite).
        // AHORA: un solo parseo del JSON (availableLyricsIds) y además corre en
        // Dispatchers.IO para no bloquear el hilo principal.
        val songIds = songs.map { it.id }
        lyricsAvailableIds.value = withContext(Dispatchers.IO) {
            lyricsRepo.availableLyricsIds(songIds)
        }
        // Busca en segundo plano (sin bloquear la UI ni pedir nada al usuario)
        // qué canciones de la biblioteca tienen letra disponible. Se guía por
        // el nombre de la canción aunque el mp3 no tenga el artista en sus
        // etiquetas, y no repite canciones ya revisadas en una corrida anterior.
        scope.launch {
            lyricsRepo.scanLibrary(songs, onFound = { found ->
                lyricsAvailableIds.value = lyricsAvailableIds.value + found.id
            })
        }
    }

    // Aplica los cambios de carátula/nombre/artista/álbum directo sobre la lista en memoria
    // (instantáneo, sin volver a consultar MediaStore). Se dispara solo cuando patchTrigger cambia.
    LaunchedEffect(patchTrigger) {
        if (patchTrigger > 0 && pendingPatches.isNotEmpty()) {
            val working = songs.toMutableList()
            pendingPatches.forEach { patch ->
                val idx = working.indexOfFirst { it.id == patch.songId }
                if (idx != -1) {
                    var updated = working[idx]
                    if (patch.newTitle != null) updated = updated.copy(title = patch.newTitle)
                    if (patch.newCoverUri != null) updated = updated.copy(
                        albumArtUri = patch.newCoverUri,
                        hasCustomCover = true  // indica a AlbumArt que esta URI es manual, no de MediaStore
                    )
                    // --- NUEVO: editor de etiquetas/metadata (artista y álbum) ---
                    if (patch.newArtist != null) updated = updated.copy(artist = patch.newArtist)
                    if (patch.newAlbum != null) updated = updated.copy(album = patch.newAlbum)
                    // NUEVO: título de visualización con códigos §. Vacío = se borró el formato.
                    if (patch.newDisplayTitleFormatted != null) {
                        updated = updated.copy(
                            displayTitleFormatted = patch.newDisplayTitleFormatted.takeIf { it.isNotBlank() }
                        )
                    }
                    working[idx] = updated
                }
            }
            songs = working
        }
    }

    // Vuelve a leer qué canciones tienen letra guardada cuando algo cambió desde
    // otra pantalla (letra borrada, encontrada, o insertada a mano en el reproductor
    // a pantalla completa). No repite el escaneo online, solo relee lo ya guardado.
    LaunchedEffect(lyricsRefreshTrigger) {
        if (lyricsRefreshTrigger > 0) {
            val songIds = songs.map { it.id }
            lyricsAvailableIds.value = withContext(Dispatchers.IO) {
                lyricsRepo.availableLyricsIds(songIds)
            }
        }
    }

    // searchQuery llega como parámetro (no es State): lo envolvemos para que snapshotFlow lo observe.
    val searchQueryState = rememberUpdatedState(searchQuery)

    // MODO LOCAL: un solo flujo con TODOS los insumos agrupados (orden, lista, texto y FilterState).
    // snapshotFlow solo emite cuando algo cambia de verdad y collectLatest cancela el cálculo anterior,
    // en vez de relanzar un LaunchedEffect de 11 claves (incluidos songs.size y youtubeRecommendedSongs).
    LaunchedEffect(searchMode) {
        if (searchMode == SearchMode.LOCAL) {
            isSearchingYoutube = false
            snapshotFlow {
                LocalListQuery(
                    sort = sortType.value,
                    songs = songs,
                    text = searchQueryState.value,
                    filters = FilterState(filterArtist, filterAlbum, filterYear, filterGenre)
                )
            }.collectLatest { q ->
                // Debounce: cada tecla cancela el cálculo anterior (collectLatest).
                if (q.text.isNotBlank()) delay(150)
                displaySongs = withContext(Dispatchers.Default) { sortAndFilterSongs(q) }
            }
        }
    }

    // MODO YOUTUBE: depende solo del texto y de los recomendados.
    LaunchedEffect(searchMode, searchQuery, youtubeRecommendedSongs) {
        if (searchMode != SearchMode.LOCAL) {
            // --- BÚSQUEDA EN YOUTUBE ---
            if (searchQuery.isNotBlank()) {
                isSearchingYoutube = true
                delay(500) // Debounce para no saturar la API
                try {
                    errorMessage = null
                    val response = com.music.musicflame.api.YouTubeRepository.search(searchQuery)

                    if (isActive) {
                        val youtubeSongs = response.items.mapNotNull { item ->
                            val realVideoId = item.id?.videoId ?: return@mapNotNull null
                            Song(
                                id = realVideoId.hashCode().toLong(),
                                title = item.snippet?.title ?: context.getString(R.string.yt_untitled),
                                artist = item.snippet?.channelTitle ?: context.getString(R.string.common_unknown),
                                albumArtUri = item.snippet?.thumbnails?.bestUrl() ?: "",
                                path = "",
                                dateAdded = 0L,
                                duration = 0L,
                                youtubeVideoId = realVideoId
                            )
                        }
                        displaySongs = youtubeSongs
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e

                    errorMessage = context.getString(R.string.song_youtube_error_type, e.javaClass.simpleName)
                    android.util.Log.e("YOUTUBE_DEBUG", "Error: ", e)
                }
                // Solo se llega aquí si NO se canceló (la cancelación relanza arriba).
                isSearchingYoutube = false
            } else {
                isSearchingYoutube = false
                // Si la barra de búsqueda está vacía, mostramos los videos base (likes o tendencias)
                displaySongs = youtubeRecommendedSongs
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(), containerColor = Color.Transparent,
        // Este Scaffold vive DENTRO del Scaffold principal (que ya reserva status bar
        // y nav bar). Sin esto, por defecto reserva la status bar OTRA VEZ y deja un
        // hueco vacío arriba de las cards.
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {

            if (searchMode == SearchMode.YOUTUBE) {
                Box(modifier = Modifier.fillMaxSize()) {

                    // Skeleton de videos: mientras se busca lo que escribió el usuario, o mientras
                    // llegan las tendencias y todavía no hay nada que mostrar.
                    val showYoutubeSkeleton = isSearchingYoutube ||
                        (searchQuery.isBlank() && youtubeRecommendedLoading && displaySongs.isEmpty())
                    if (showYoutubeSkeleton) {
                        SongListSkeleton(
                            cardRadius = cardRadius,
                            artRadius = albumRadius,
                            hasBackgroundImage = hasBackgroundImage
                        )
                    }

                    // La "TV" de fondo solo aparece si NO hay videos que mostrar (o hay un error visual)
                    if (!showYoutubeSkeleton && (displaySongs.isEmpty() || errorMessage != null)) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.OndemandVideo,
                                    contentDescription = "YouTube Mode",
                                    modifier = Modifier.size(64.dp),
                                    tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                if (errorMessage != null) {
                                    Text(
                                        text = errorMessage!!,
                                        color = Color.Red,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                } else if (searchQuery.isBlank()) {
                                    Text(
                                        // El texto cambia dependiendo de si el usuario vinculó su cuenta o no
                                        text = if (isYoutubeLoggedIn) stringResource(R.string.sg_yt_logged) else stringResource(R.string.sg_yt_trends),
                                        color = normalTextColor,
                                        fontWeight = FontWeight.Medium
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.sg_searching, searchQuery),
                                        color = normalTextColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    CircularProgressIndicator(
                                        color = if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Lista de resultados de YouTube
                    if (!showYoutubeSkeleton && displaySongs.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item { Spacer(modifier = Modifier.height(8.dp)) }
                            items(displaySongs, key = { it.id }, contentType = { "song" }) { song ->
                                val npColors = if (currentPlayingSongId != null && currentPlayingSongId == song.id) com.music.musicflame.ui.components.nowPlayingCardColors() else null
                                val rowTextColor = npColors?.content ?: normalTextColor
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(cardRadius))
                                        .combinedClickable(
                                            onClick = { onSongClick(song, displaySongs) },
                                            onLongClick = {}
                                        ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = npColors?.container ?: (if (hasBackgroundImage) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.70f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    ),
                                    shape = RoundedCornerShape(cardRadius)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AlbumArt(song.albumArtUri, 50.dp, albumRadius, albumArtShape, filePath = song.path, isCustomCover = song.hasCustomCover)
                                        Column(modifier = Modifier.padding(start = 16.dp).weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                FormatCodeText(
                                                    rawTitle = song.rawDisplayTitle(),
                                                    style = TextStyle(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 16.sp,
                                                        color = rowTextColor
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = song.artist,
                                                fontSize = 13.sp,
                                                color = rowTextColor.copy(alpha = 0.7f),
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
            } else {
                // INTERFAZ LOCAL ORIGINAL
                PullToRefreshBox(
                    isRefreshing = isRefreshing.value,
                    onRefresh = {
                        scope.launch {
                            isRefreshing.value = true
                            delay(800)
                            refreshSongs()
                            isRefreshing.value = false
                        }
                    },
                    state = pullState,
                    modifier = Modifier.fillMaxSize(),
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
                    if (displaySongs.isEmpty() && !com.music.musicflame.data.SongLibraryHolder.isLoaded) {
                        // Primer escaneo de MediaStore en curso: lista vacía NO significa "sin canciones".
                        SongListSkeleton(
                            cardRadius = cardRadius,
                            artRadius = albumRadius,
                            hasBackgroundImage = hasBackgroundImage
                        )
                    } else if (displaySongs.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = normalTextColor.copy(alpha = 0.6f)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.sg_empty),
                                    color = normalTextColor,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 32.dp)
                                )
                            }
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item { Spacer(modifier = Modifier.height(8.dp)) }

                        items(displaySongs, key = { it.id }, contentType = { "song" }) { song ->
                            val isSelected = selectedSongs.contains(song)

                            val npColors = if (!isSelected && currentPlayingSongId != null && currentPlayingSongId == song.id) com.music.musicflame.ui.components.nowPlayingCardColors() else null
                            val rowTextColor = npColors?.content ?: normalTextColor
                            val containerColor = when {
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                npColors != null -> npColors.container
                                hasBackgroundImage -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.70f)
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(cardRadius))
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) onToggleSelection(song)
                                            else onSongClick(song, displaySongs)
                                        },
                                        onLongClick = {
                                            onToggleSelection(song)
                                        }
                                    ),
                                colors = CardDefaults.cardColors(containerColor = containerColor),
                                elevation = CardDefaults.cardElevation(defaultElevation = if (hasBackgroundImage || isSelected || npColors != null) 0.dp else 4.dp),
                                shape = RoundedCornerShape(cardRadius)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    // Carátula siempre visible; la selección se nota por el color de la card.
                                    Box(contentAlignment = Alignment.Center) {
                                        AlbumArt(song.albumArtUri, 50.dp, albumRadius, albumArtShape, filePath = song.path, isCustomCover = song.hasCustomCover)
                                    }

                                    // --- COLUMNA ACTUALIZADA CON ÍCONO DE DRIVE ---
                                    Column(modifier = Modifier.padding(start = 16.dp).weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            FormatCodeText(
                                                rawTitle = song.rawDisplayTitle(),
                                                style = TextStyle(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else rowTextColor
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )

                                            // Muestra la nube si el nombre de la canción está en Drive
                                            // Drive guarda el archivo con su nombre real (file.name, con cualquier
                                            // extensión); antes solo se comparaba por título / "título.mp3", así que
                                            // las canciones ya subidas con otro nombre/extensión no mostraban la nube.
                                            val driveName = remember(song.path) { song.path.substringAfterLast('/') }
                                            if (syncedFileNames.contains(driveName) || syncedFileNames.contains(song.title) || syncedFileNames.contains("${song.title}.mp3")) {
                                                Spacer(Modifier.width(8.dp))
                                                Icon(
                                                    imageVector = Icons.Filled.CloudDone,
                                                    contentDescription = stringResource(R.string.sg_synced),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = song.artist,
                                                fontSize = 13.sp,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else rowTextColor.copy(alpha = 0.7f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            // Letra disponible (encontrada por el escaneo automático o insertada a mano).
                                            if (lyricsAvailableIds.value.contains(song.id)) {
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Filled.Subject,
                                                    contentDescription = stringResource(R.string.sg_lyrics_available),
                                                    tint = (if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else rowTextColor).copy(alpha = 0.5f),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }

                                    // --- NUEVO BOTÓN DE FAVORITOS ---
                                    IconButton(onClick = { onToggleFavorite(song) }) {
                                        Icon(
                                            imageVector = if (favoriteIds.contains(song.id)) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = stringResource(R.string.fp_favorite),
                                            tint = if (favoriteIds.contains(song.id)) Color(0xFFE91E63) else rowTextColor.copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                    ListScrollbar(
                        listState = listState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(vertical = 8.dp, horizontal = 2.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = !isSelectionMode && searchMode == SearchMode.LOCAL && bottomButtonsVisible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    MFIconButton(
                        icon = Icons.Filled.Checklist,
                        contentDescription = stringResource(R.string.sg_select_songs),
                        hasBackgroundImage = hasBackgroundImage,
                        onClick = onToggleSelectionModeButton
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // --- NUEVO: botón de filtros, ARRIBA del de ordenar ---
                        Box {
                            MFIconButton(
                                icon = Icons.Filled.FilterList,
                                contentDescription = stringResource(R.string.sg_filter),
                                hasBackgroundImage = hasBackgroundImage,
                                onClick = { showFilterSheet = true }
                            )
                            if (activeFilterCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.error),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = activeFilterCount.toString(),
                                        color = MaterialTheme.colorScheme.onError,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Box {
                            MFIconButton(
                                icon = Icons.Filled.Sort,
                                contentDescription = stringResource(R.string.sg_sort),
                                hasBackgroundImage = hasBackgroundImage,
                                onClick = { showSortMenu.value = true }
                            )
                            DropdownMenu(expanded = showSortMenu.value, onDismissRequest = { showSortMenu.value = false }) {
                                listOf(stringResource(R.string.sg_date_created) to SortType.DATE_CREATED, "A - Z" to SortType.A_Z, "Z - A" to SortType.Z_A).forEach { (label, type) -> DropdownMenuItem(text = { Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = sortType.value == type, onClick = null); Spacer(Modifier.width(8.dp)); Text(label) } }, onClick = { sortType.value = type; showSortMenu.value = false }) }
                            }
                        }
                    }
                }
            }

            // --- NUEVO: hoja inferior con los filtros de Artista / Álbum / Año / Género ---
            if (showFilterSheet) {
                val allArtists = remember(songs, songsVersion.value) { songs.map { it.artist }.filter { it.isNotBlank() }.distinct().sorted() }
                val allAlbums = remember(songs, songsVersion.value) { songs.map { it.album }.filter { it.isNotBlank() }.distinct().sorted() }
                val allYears = remember(songs, songsVersion.value) { songs.mapNotNull { it.year }.distinct().sortedDescending() }
                val allGenres = remember(songs, songsVersion.value) { songs.mapNotNull { it.genre }.filter { it.isNotBlank() }.distinct().sorted() }

                ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.sg_filters), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            if (activeFilterCount > 0) {
                                TextButton(onClick = {
                                    filterArtist = null; filterAlbum = null; filterYear = null; filterGenre = null
                                }) { Text(stringResource(R.string.sg_clear)) }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        FilterCategorySection(
                            title = stringResource(R.string.es_artist),
                            options = allArtists,
                            selected = filterArtist,
                            onSelect = { filterArtist = if (filterArtist == it) null else it }
                        )
                        FilterCategorySection(
                            title = stringResource(R.string.es_album),
                            options = allAlbums,
                            selected = filterAlbum,
                            onSelect = { filterAlbum = if (filterAlbum == it) null else it }
                        )
                        FilterCategorySection(
                            title = stringResource(R.string.sg_year),
                            options = allYears.map { it.toString() },
                            selected = filterYear?.toString(),
                            onSelect = { picked -> filterYear = if (filterYear?.toString() == picked) null else picked.toIntOrNull() }
                        )
                        FilterCategorySection(
                            title = stringResource(R.string.sg_genre),
                            options = allGenres,
                            selected = filterGenre,
                            onSelect = { filterGenre = if (filterGenre == it) null else it }
                        )

                        if (allArtists.isEmpty() && allAlbums.isEmpty() && allYears.isEmpty() && allGenres.isEmpty()) {
                            Text(
                                stringResource(R.string.sg_no_filter_data),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

// --- NUEVO: una sección de chips seleccionables para una categoría de filtro
// (Artista/Álbum/Año/Género). Si la categoría no tiene opciones (ej. ninguna
// canción tiene género etiquetado), no se muestra nada para esa categoría.
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterCategorySection(
    title: String,
    options: List<String>,
    selected: String?,
    onSelect: (String) -> Unit
) {
    if (options.isEmpty()) return
    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    label = { Text(option, fontSize = 13.sp) }
                )
            }
        }
    }
}