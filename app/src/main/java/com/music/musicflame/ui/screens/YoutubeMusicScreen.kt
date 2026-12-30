package com.music.musicflame.ui.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import com.music.musicflame.ui.icons.Icon
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R
import com.music.musicflame.api.NetworkStatus
import com.music.musicflame.api.YouTubeMusicRepository
import com.music.musicflame.api.YouTubeMusicRepository.Item
import com.music.musicflame.api.YouTubeMusicRepository.Kind
import com.music.musicflame.api.YouTubeSuggestRepository
import com.music.musicflame.data.YoutubeDownloader
import com.music.musicflame.data.YoutubeDownloads
import com.music.musicflame.data.YoutubeSettings
import com.music.musicflame.ui.components.SongListSkeleton
import com.music.musicflame.ui.components.YoutubePlayerScreen
import com.music.musicflame.ui.theme.LocalAppTextColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Qué se va a descargar: una canción, o todas las pistas de un álbum. */
private sealed interface MusicDownloadTarget {
    data class Single(val item: Item) : MusicDownloadTarget
    data class Album(val album: Item, val tracks: List<Item>) : MusicDownloadTarget
}

/** Estado de YoutubeMusicScreen: sobrevive a cambios de configuración. */
private class YoutubeMusicViewModel : ViewModel() {
    var results by mutableStateOf<List<Item>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var suggestions by mutableStateOf<List<String>>(emptyList())
    var fieldFocused by mutableStateOf(false)
    var pickedSuggestion by mutableStateOf<String?>(null)
    var home by mutableStateOf<List<YouTubeMusicRepository.Shelf>>(emptyList())
    var homeError by mutableStateOf<String?>(null)
    var homeRetry by mutableStateOf(0)
    var popularAlbums by mutableStateOf<List<Item>>(emptyList())
    var openAlbum by mutableStateOf<Item?>(null)
    var albumTracks by mutableStateOf<List<Item>>(emptyList())
    var albumError by mutableStateOf<String?>(null)
    var target by mutableStateOf<MusicDownloadTarget?>(null)
    var preview by mutableStateOf<Item?>(null)

    suspend fun refresh(
        queryState: androidx.compose.runtime.MutableState<String>,
        kindIndexState: androidx.compose.runtime.MutableState<Int>,
    ): Boolean = try {
        val query by queryState
        val kind = if (kindIndexState.value == 0) Kind.SONG else Kind.ALBUM
        var popularAlbums by this::popularAlbums
        var home by this::home
        var homeError by this::homeError
        var results by this::results
        var error by this::error
        if (query.isBlank()) {
            val fresh = YouTubeMusicRepository.home(force = true)
            if (kind == Kind.ALBUM) {
                popularAlbums = YouTubeMusicRepository.search("best albums", Kind.ALBUM, force = true).take(20)
            }
            if (fresh.isEmpty() && popularAlbums.isEmpty()) false else { if (fresh.isNotEmpty()) home = fresh; homeError = null; true }
        } else {
            val q = query
            val k = kind
            val fresh = YouTubeMusicRepository.search(q, k, force = true)
            if (q == query && k == (if (kindIndexState.value == 0) Kind.SONG else Kind.ALBUM)) { results = fresh; error = null }
            true
        }
    } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
        if (e is kotlinx.coroutines.CancellationException) throw e
        com.music.musicflame.data.AppLog.e("YOUTUBE_MUSIC", com.music.musicflame.data.LogText.of("e_refresh"), e)
        false
    }

    suspend fun loadHome(resources: android.content.res.Resources) {
        homeError = null
        try {
            home = YouTubeMusicRepository.home(force = homeRetry > 0)
            if (home.isEmpty()) homeError = resources.getString(R.string.ytm_no_results)
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            homeError = resources.getString(R.string.ytm_error, e.message ?: e.javaClass.simpleName)
            com.music.musicflame.data.AppLog.e("YOUTUBE_MUSIC", com.music.musicflame.data.LogText.of("e_home"), e)
        }
    }

    suspend fun loadPopularAlbums() {
        try {
            popularAlbums = YouTubeMusicRepository.search("best albums", Kind.ALBUM, force = homeRetry > 0).take(20)
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            com.music.musicflame.data.AppLog.e("YOUTUBE_MUSIC", com.music.musicflame.data.LogText.of("e_popular"), e)
        }
    }

    suspend fun loadAlbumTracks(album: Item, resources: android.content.res.Resources) {
        albumTracks = emptyList(); albumError = null
        try {
            albumTracks = YouTubeMusicRepository.albumTracks(album)
            if (albumTracks.isEmpty()) albumError = resources.getString(R.string.ytm_album_empty)
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            albumError = resources.getString(R.string.ytm_error, e.message ?: e.javaClass.simpleName)
            com.music.musicflame.data.AppLog.e("YOUTUBE_MUSIC", com.music.musicflame.data.LogText.of("e_album"), e)
        }
    }

    /** Búsqueda con debounce: el LaunchedEffect de la pantalla la cancela al cambiar el texto. */
    suspend fun searchAsTyped(query: String, hasLink: Boolean, kind: Kind, searchingState: androidx.compose.runtime.MutableState<Boolean>, resources: android.content.res.Resources) {
        var searching by searchingState
        if (query.isBlank() || hasLink) {
            searching = false; error = null; results = emptyList()
            return
        }
        searching = true
        delay(500)
        try {
            error = null
            results = YouTubeMusicRepository.search(query, kind)
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            results = emptyList()
            error = resources.getString(R.string.ytm_error, e.message ?: e.javaClass.simpleName)
            com.music.musicflame.data.AppLog.e("YOUTUBE_MUSIC", com.music.musicflame.data.LogText.of("e_search"), e)
        }
        searching = false
    }

    suspend fun suggestAsTyped(query: String, hasLink: Boolean) {
        if (query.isBlank() || hasLink || query == pickedSuggestion) {
            suggestions = emptyList()
            return
        }
        delay(300)
        suggestions = YouTubeSuggestRepository.suggest(query)
    }
}

/**
 * Pestaña YouTube en modo "YouTube Music" (se elige con pulsación larga en la pestaña YouTube): buscador de
 * canciones y álbumes de YouTube Music con metadatos oficiales y descarga a MP3 (mismo descargador, misma
 * calidad/carpeta/etiquetas de Ajustes > YouTube). Al descargar, la portada del MP3 es la del álbum.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YoutubeMusicScreen(
    hasBackgroundImage: Boolean,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    /** Reproduce el MP3 ya descargado con el reproductor de la app: (título, artista, duración en ms, uri). */
    onPlayDownloaded: (title: String, artist: String, durationMs: Long, uri: String) -> Unit = { _, _, _, _ -> }
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val vm = viewModel { YoutubeMusicViewModel() }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    remember { YoutubeDownloads.init(context); true }
    val downloaded by YoutubeDownloads.map.collectAsState()
    val jobs by YoutubeDownloader.jobs.collectAsState()
    val textColor = LocalAppTextColor.current
    val cardRadius = if (LocalUseRoundCorners.current) 16.dp else 0.dp

    val queryState = rememberSaveable { mutableStateOf<String>("") }
    var query by queryState
    val link = remember(query) { com.music.musicflame.data.YoutubeLink.parse(query) }
    val kindIndexState = rememberSaveable { mutableStateOf<Int>(0) }
    var kindIndex by kindIndexState
    val kind = if (kindIndex == 0) Kind.SONG else Kind.ALBUM
    var results by vm::results
    val searchingState = remember { mutableStateOf(false) }
    val searching by searchingState
    var error by vm::error

    var suggestions by vm::suggestions
    var fieldFocused by vm::fieldFocused
    var pickedSuggestion by vm::pickedSuggestion
    val recentState = remember { mutableStateOf(YouTubeMusicRepository.recent(context)) }
    var recent by recentState

    // Portada sin cuenta (canciones y álbumes populares) cuando no hay búsqueda
    var home by vm::home
    val homeLoadingState = remember { mutableStateOf(false) }
    val homeLoading by homeLoadingState
    var homeError by vm::homeError
    var homeRetry by vm::homeRetry
    // Álbumes populares para la pestaña Álbumes cuando no hay búsqueda (además de los que traiga la portada)
    var popularAlbums by vm::popularAlbums
    val albumsLoadingState = remember { mutableStateOf(false) }
    val albumsLoading by albumsLoadingState

    var openAlbum by vm::openAlbum
    var albumTracks by vm::albumTracks
    val albumLoadingState = remember { mutableStateOf(false) }
    val albumLoading by albumLoadingState
    var albumError by vm::albumError

    var target by vm::target
    val listState = remember(query.isBlank(), kindIndex) { LazyListState() }

    val playDownloaded: (Item) -> Unit = { playMusicDownload(context, downloaded, it, onPlayDownloaded) }

    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    // Ficha con reproductor embebido de YouTube (como la pestaña YouTube): escuchar sin descargar.
    var preview by vm::preview
    val streamItem: (Item) -> Unit = { item -> if (item.videoId != null) preview = item }

    fun rememberSearch(q: String) {
        YouTubeMusicRepository.addRecent(context, q)
        recent = YouTubeMusicRepository.recent(context)
    }

    YoutubeMusicEffects(vm, queryState, kindIndex, link != null, isActive, searchingState, homeLoadingState, albumsLoadingState, albumLoadingState)

    BackHandler(enabled = isActive && preview != null) { preview = null }
    BackHandler(enabled = isActive && openAlbum != null && preview == null) { openAlbum = null }

    val row: @Composable (Item) -> Unit = { item ->
        MusicRow(
            item = item,
            cardRadius = cardRadius,
            hasBackgroundImage = hasBackgroundImage,
            downloading = item.videoId != null && jobs.any { it.videoId == item.videoId && it.active },
            downloaded = item.videoId != null && downloaded.containsKey(item.videoId),
            onClick = {
                if (item.kind == Kind.ALBUM) openAlbum = item
                else if (item.videoId != null && downloaded.containsKey(item.videoId)) playDownloaded(item)
                else streamItem(item)
            },
            onDownload = { target = MusicDownloadTarget.Single(item) },
            onPlay = { playDownloaded(item) },
            onStream = { streamItem(item) }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {

            // --- Buscador ---
            YoutubeMusicSearchBar(vm, queryState, link != null, cardRadius, hasBackgroundImage, ::rememberSearch)

            // --- Canciones / Álbumes ---
            YoutubeMusicScreenSeccion2(kindIndexState)
            // --- Descargas en curso / recientes ---
            YoutubeMusicScreenSeccion1(cardRadius, hasBackgroundImage)
            Spacer(Modifier.height(6.dp))

            // --- Contenido (tirar hacia abajo para refrescar) ---
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    if (!refreshing) scope.launch {
                        refreshing = true
                        try {
                            val ok = vm.refresh(queryState, kindIndexState)
                            if (ok) {
                                if (listState.layoutInfo.totalItemsCount > 0) listState.animateScrollToItem(0)
                            } else {
                                val msg = if (NetworkStatus.isOnline(context)) R.string.yt_refresh_failed else R.string.yt_refresh_error
                                Toast.makeText(context, composeResources.getString(msg), Toast.LENGTH_SHORT).show()
                            }
                        } finally {
                            refreshing = false
                        }
                    }
                },
                state = pullState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullState,
                        isRefreshing = refreshing,
                        color = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            ) {
                YoutubeMusicContent(vm, queryState, recentState, listState, row, link, searching, homeLoading, albumsLoading, kind, cardRadius, hasBackgroundImage)
            }
        }

        // --- Detalle del álbum ---
        YoutubeMusicOverlays(vm, jobs, downloaded, albumLoading, cardRadius, hasBackgroundImage, playDownloaded, streamItem)
    }

    target?.let { MusicDownloadDialog(target = it, onDismiss = { target = null }) }
}

@Composable
private fun YoutubeMusicScreenSeccion3(
    vm: YoutubeMusicViewModel,
    queryState: androidx.compose.runtime.MutableState<String>,
    q: String,
) {
    var pickedSuggestion by vm::pickedSuggestion
    var query by queryState
    val textColor = LocalAppTextColor.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable {
            pickedSuggestion = q
            query = q
        }.padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.History, null, modifier = Modifier.size(20.dp), tint = textColor.copy(alpha = 0.6f))
        Spacer(Modifier.width(12.dp))
        Text(q, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun YoutubeMusicScreenSeccion2(
    kindIndexState: androidx.compose.runtime.MutableState<Int>,
) {
    var kindIndex by kindIndexState
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = kindIndex == 0, onClick = { kindIndex = 0 },
            label = { Text(stringResource(R.string.ytm_songs)) },
            leadingIcon = { Icon(Icons.Filled.MusicNote, null, modifier = Modifier.size(18.dp)) }
        )
        FilterChip(
            selected = kindIndex == 1, onClick = { kindIndex = 1 },
            label = { Text(stringResource(R.string.ytm_albums)) },
            leadingIcon = { Icon(Icons.Filled.Album, null, modifier = Modifier.size(18.dp)) }
        )
    }

}

@Composable
private fun YoutubeMusicScreenSeccion1(
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
) {
    val jobs by YoutubeDownloader.jobs.collectAsState()
    if (jobs.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            jobs.takeLast(3).forEach { job -> DownloadJobCard(job, cardRadius, hasBackgroundImage) }
        }
    }
}

/** Ficha de una canción de YouTube Music con el reproductor embebido (escuchar sin descargar). */
@Composable
private fun MusicPreview(
    item: Item,
    hasBackgroundImage: Boolean,
    downloaded: Boolean,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onPlayDownloaded: () -> Unit
) {
    val textColor = if (hasBackgroundImage) Color.White else LocalAppTextColor.current
    val context = LocalContext.current
    // Algunas canciones (de disqueras/VEVO) tienen bloqueada la reproducción incrustada: ahí se ofrece abrirla en YouTube Music.
    var blocked by remember(item.videoId) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (hasBackgroundImage) Color.Black.copy(alpha = 0.95f) else MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, stringResource(R.string.main_close), tint = textColor)
                }
            }
            YoutubePlayerScreen(
                videoId = item.videoId.orEmpty(),
                modifier = Modifier.fillMaxWidth(),
                showSeekBar = true,
                tint = textColor,
                onPlayerError = { blocked = true }
            )
            if (blocked) {
                Button(
                    onClick = {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://music.youtube.com/watch?v=${item.videoId}")
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_err: Exception) { com.music.musicflame.data.AppLog.caught(_err); }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.OpenInNew, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ytm_open_external))
                }
            }
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(item.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
                val sub = listOf(item.artist, item.album).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, fontSize = 14.sp, color = textColor.copy(alpha = 0.7f))
                if (downloaded) {
                    Button(onClick = onPlayDownloaded, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.yt_play_downloaded))
                    }
                }
                OutlinedButton(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Download, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.yt_download))
                }
            }
        }
    }
}

/** Álbum como tarjeta con portada grande (pestaña Álbumes). */
@Composable
private fun AlbumCard(album: Item, cardRadius: Dp, onClick: () -> Unit) {
    val textColor = LocalAppTextColor.current
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(cardRadius)).clickable(onClick = onClick)) {
        AsyncImage(
            model = album.coverHd.ifBlank { album.thumb },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(if (cardRadius > 0.dp) 14.dp else 0.dp))
        )
        Spacer(Modifier.height(6.dp))
        Text(album.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = textColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val sub = listOfNotNull(album.artist.ifBlank { null }, album.year).joinToString(" · ")
        if (sub.isNotBlank()) {
            Text(sub, fontSize = 12.sp, color = textColor.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MusicRow(
    item: Item,
    cardRadius: Dp,
    hasBackgroundImage: Boolean,
    downloading: Boolean,
    downloaded: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onPlay: () -> Unit,
    onStream: () -> Unit = {}
) {
    val textColor = LocalAppTextColor.current
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(cardRadius)).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (hasBackgroundImage) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.70f)
            else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = RoundedCornerShape(cardRadius)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(56.dp).clip(RoundedCornerShape(if (cardRadius > 0.dp) 10.dp else 0.dp))) {
                AsyncImage(
                    model = item.thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                if (downloaded) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = stringResource(R.string.yt_downloaded),
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(3.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(1.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(item.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = textColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = if (item.kind == Kind.ALBUM) listOfNotNull(item.artist.ifBlank { null }, item.year).joinToString(" · ")
                else listOf(item.artist, item.album).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(sub, fontSize = 13.sp, color = textColor.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (downloaded) {
                    Text(
                        stringResource(R.string.yt_downloaded),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1
                    )
                } else item.durationSec?.let {
                    Text(formatVideoDuration(it), fontSize = 12.sp, color = textColor.copy(alpha = 0.6f), maxLines = 1)
                }
            }
            when {
                item.kind == Kind.ALBUM -> Icon(Icons.Filled.ChevronRight, null, tint = textColor.copy(alpha = 0.6f))
                downloading -> CircularProgressIndicator(modifier = Modifier.padding(8.dp).size(22.dp), strokeWidth = 2.dp)
                downloaded -> FilledIconButton(onClick = onPlay) {
                    Icon(Icons.Filled.PlayArrow, stringResource(R.string.yt_play_downloaded))
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onStream) {
                        Icon(Icons.Filled.PlayArrow, stringResource(R.string.ytm_stream_play), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDownload) {
                        Icon(Icons.Filled.Download, stringResource(R.string.yt_download), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumDetail(
    album: Item,
    tracks: List<Item>,
    loading: Boolean,
    error: String?,
    jobs: List<YoutubeDownloader.Job>,
    downloaded: Map<String, String>,
    cardRadius: Dp,
    hasBackgroundImage: Boolean,
    onBack: () -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadTrack: (Item) -> Unit,
    onPlay: (Item) -> Unit,
    onStream: (Item) -> Unit
) {
    val textColor = if (hasBackgroundImage) Color.White else LocalAppTextColor.current
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (hasBackgroundImage) Color.Black.copy(alpha = 0.95f) else MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.main_close), tint = textColor)
                }
            }
            if (jobs.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    jobs.takeLast(3).forEach { job -> DownloadJobCard(job, cardRadius, hasBackgroundImage) }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(
                            model = album.coverHd,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(180.dp).clip(RoundedCornerShape(if (cardRadius > 0.dp) 14.dp else 0.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(album.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = textColor, textAlign = TextAlign.Center)
                        val meta = listOfNotNull(
                            album.artist.ifBlank { null },
                            album.year,
                            if (tracks.isNotEmpty()) stringResource(R.string.ytm_album_tracks, tracks.size) else null
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, fontSize = 13.sp, color = textColor.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onDownloadAll, enabled = tracks.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Download, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.ytm_download_album))
                        }
                    }
                }
                when {
                    loading -> item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                    error != null -> item {
                        Text(error, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
                    }
                    else -> items(tracks, key = { it.key }) { track ->
                        MusicRow(
                            item = track,
                            cardRadius = cardRadius,
                            hasBackgroundImage = hasBackgroundImage,
                            downloading = track.videoId != null && jobs.any { it.videoId == track.videoId && it.active },
                            downloaded = track.videoId != null && downloaded.containsKey(track.videoId),
                            onClick = {
                                if (track.videoId != null && downloaded.containsKey(track.videoId)) onPlay(track) else onStream(track)
                            },
                            onDownload = { onDownloadTrack(track) },
                            onPlay = { onPlay(track) },
                            onStream = { onStream(track) }
                        )
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }
}

@Composable
private fun MusicDownloadDialog(target: MusicDownloadTarget, onDismiss: () -> Unit) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val cfg = remember { YoutubeSettings.get(context) }
    val fallbackAlbum = cfg.defaultAlbum.ifBlank { "YouTube Music" }

    val single = (target as? MusicDownloadTarget.Single)?.item
    val albumTarget = target as? MusicDownloadTarget.Album

    var title by remember { mutableStateOf(single?.title.orEmpty()) }
    var artist by remember { mutableStateOf(single?.artist ?: albumTarget?.album?.artist.orEmpty()) }
    var album by remember {
        mutableStateOf(single?.album?.ifBlank { null } ?: albumTarget?.album?.title ?: fallbackAlbum)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (albumTarget != null) R.string.ytm_download_album else R.string.yt_dl_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (albumTarget != null) {
                    Text(stringResource(R.string.ytm_album_tracks, albumTarget.tracks.size), fontSize = 13.sp)
                }
                if (single != null) {
                    OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.yt_dl_field_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(artist, { artist = it }, label = { Text(stringResource(R.string.yt_dl_field_artist)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(album, { album = it }, label = { Text(stringResource(R.string.yt_dl_field_album)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (single != null) {
                    val id = single.videoId ?: return@TextButton
                    val hit = cfg.excludedWordIn(single.title)
                    if (hit != null) {
                        Toast.makeText(context, composeResources.getString(R.string.yt_dl_excluded, hit), Toast.LENGTH_LONG).show()
                    } else {
                        YoutubeDownloader.enqueue(
                            context,
                            YoutubeDownloader.Request(id, title.ifBlank { single.title }, artist, album, single.coverHd)
                        )
                        onDismiss()
                    }
                } else if (albumTarget != null) {
                    var started = 0
                    albumTarget.tracks.forEach { t ->
                        val id = t.videoId ?: return@forEach
                        if (cfg.excludedWordIn(t.title) != null) return@forEach
                        if (YoutubeDownloader.isBusy(id)) return@forEach
                        YoutubeDownloader.enqueue(
                            context,
                            YoutubeDownloader.Request(id, t.title, artist, album, t.coverHd)
                        )
                        started++
                    }
                    Toast.makeText(context, composeResources.getString(R.string.ytm_album_started, started), Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            }) { Text(stringResource(R.string.yt_dl_start)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.yt_cancel)) } }
    )
}

@Composable
private fun YoutubeMusicEffects(
    vm: YoutubeMusicViewModel,
    queryState: androidx.compose.runtime.MutableState<String>,
    kindIndex: Int,
    hasLink: Boolean,
    isActive: Boolean,
    searchingState: androidx.compose.runtime.MutableState<Boolean>,
    homeLoadingState: androidx.compose.runtime.MutableState<Boolean>,
    albumsLoadingState: androidx.compose.runtime.MutableState<Boolean>,
    albumLoadingState: androidx.compose.runtime.MutableState<Boolean>,
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val query by queryState
    val kind = if (kindIndex == 0) Kind.SONG else Kind.ALBUM
    var home by vm::home
    var homeError by vm::homeError
    val homeRetry by vm::homeRetry
    var popularAlbums by vm::popularAlbums
    val openAlbum by vm::openAlbum
    var albumTracks by vm::albumTracks
    var albumError by vm::albumError
    var homeLoading by homeLoadingState
    var albumsLoading by albumsLoadingState
    var albumLoading by albumLoadingState
    // Búsqueda con debounce.
    LaunchedEffect(query, kindIndex) {
        vm.searchAsTyped(query, hasLink, kind, searchingState, composeResources)
    }

    // Portada: se carga al entrar a la pestaña (y al reintentar).
    LaunchedEffect(isActive, homeRetry) {
        if (!isActive || (home.isNotEmpty() && homeRetry == 0)) return@LaunchedEffect
        homeLoading = true
        vm.loadHome(composeResources)
        homeLoading = false
    }

    // Pestaña Álbumes sin búsqueda: álbumes populares como tarjetas.
    LaunchedEffect(isActive, kindIndex, homeRetry) {
        if (!isActive || kindIndex != 1 || (popularAlbums.isNotEmpty() && homeRetry == 0)) return@LaunchedEffect
        albumsLoading = true
        vm.loadPopularAlbums()
        albumsLoading = false
    }

    // Autocompletar (mismo endpoint de sugerencias que la pestaña YouTube).
    LaunchedEffect(query) {
        vm.suggestAsTyped(query, hasLink)
    }

    // Pistas del álbum abierto.
    LaunchedEffect(openAlbum) {
        val album = openAlbum ?: return@LaunchedEffect
        albumLoading = true
        vm.loadAlbumTracks(album, composeResources)
        albumLoading = false
    }
}

@Composable
private fun YoutubeMusicSearchBar(
    vm: YoutubeMusicViewModel,
    queryState: androidx.compose.runtime.MutableState<String>,
    hasLink: Boolean,
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
    rememberSearch: (String) -> Unit,
) {
    var query by queryState
    var suggestions by vm::suggestions
    var fieldFocused by vm::fieldFocused
    var pickedSuggestion by vm::pickedSuggestion
    val focusManager = LocalFocusManager.current
    val textColor = LocalAppTextColor.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(if (cardRadius > 0.dp) 24.dp else 0.dp))
            .background(if (hasBackgroundImage) Color.Black.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp),
            tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary
        )
        Box(modifier = Modifier.weight(1f).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(stringResource(R.string.ytm_search_hint), fontSize = 14.sp, color = textColor.copy(alpha = 0.5f))
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 15.sp, color = textColor),
                cursorBrush = SolidColor(if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (!hasLink) rememberSearch(query)
                    suggestions = emptyList()
                    focusManager.clearFocus()
                }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { fieldFocused = it.isFocused }
            )
            DropdownMenu(
                expanded = fieldFocused && suggestions.isNotEmpty(),
                onDismissRequest = { suggestions = emptyList() },
                properties = PopupProperties(focusable = false)
            ) {
                suggestions.forEach { suggestion ->
                    DropdownMenuItem(
                        text = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = {
                            pickedSuggestion = suggestion
                            query = suggestion
                            suggestions = emptyList()
                            rememberSearch(suggestion)
                        }
                    )
                }
            }
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Filled.Close, stringResource(R.string.main_close), modifier = Modifier.size(18.dp),
                    tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        YoutubeOptionsButton(if (hasBackgroundImage) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun YoutubeMusicAlbumsTab(
    vm: YoutubeMusicViewModel,
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
    homeLoading: Boolean,
    albumsLoading: Boolean,
) {
    val home by vm::home
    val popularAlbums by vm::popularAlbums
    var homeRetry by vm::homeRetry
    var openAlbum by vm::openAlbum
    val textColor = LocalAppTextColor.current
    val albums = (home.flatMap { it.items }.filter { it.kind == Kind.ALBUM } + popularAlbums).distinctBy { it.key }
    when {
        albums.isEmpty() && (homeLoading || albumsLoading) ->
            SongListSkeleton(cardRadius = cardRadius, artRadius = cardRadius, hasBackgroundImage = hasBackgroundImage)
        albums.isEmpty() -> Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.Album, contentDescription = null, modifier = Modifier.size(64.dp),
                tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.ytm_empty), color = textColor, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = { homeRetry++ }) { Text(stringResource(R.string.ytm_retry)) }
        }
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            gridItems(albums, key = { it.key }) { album ->
                AlbumCard(album, cardRadius) { openAlbum = album }
            }
        }
    }
}

@Composable
private fun YoutubeMusicHomeEmpty(
    vm: YoutubeMusicViewModel,
    hasBackgroundImage: Boolean,
) {
    val homeError by vm::homeError
    var homeRetry by vm::homeRetry
    val textColor = LocalAppTextColor.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Filled.LibraryMusic, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.ytm_empty), color = textColor, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        homeError?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = { homeRetry++ }) { Text(stringResource(R.string.ytm_retry)) }
    }
}

@Composable
private fun YoutubeMusicHomeList(
    vm: YoutubeMusicViewModel,
    queryState: androidx.compose.runtime.MutableState<String>,
    recentState: androidx.compose.runtime.MutableState<List<String>>,
    listState: LazyListState,
    row: @Composable (Item) -> Unit,
) {
    val context = LocalContext.current
    var recent by recentState
    val home by vm::home
    val textColor = LocalAppTextColor.current
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (recent.isNotEmpty()) {
            item(key = "recent_header") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.ytm_recent), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = textColor.copy(alpha = 0.7f), modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                    TextButton(onClick = {
                        YouTubeMusicRepository.clearRecent(context)
                        recent = emptyList()
                    }) { Text(stringResource(R.string.ytm_clear_recent), fontSize = 12.sp) }
                }
            }
            items(recent, key = { "recent_$it" }) { q ->
                YoutubeMusicScreenSeccion3(vm, queryState, q)
            }
        }
        home.forEachIndexed { si, shelf ->
            item(key = "shelf_$si") {
                Text(
                    shelf.title.ifBlank { stringResource(if (si == 0) R.string.ytm_popular_songs else R.string.ytm_popular_albums) },
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = textColor.copy(alpha = 0.7f), modifier = Modifier.padding(start = 4.dp, top = 10.dp)
                )
            }
            items(shelf.items, key = { "s${si}_${it.key}" }) { item -> row(item) }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun YoutubeMusicContent(
    vm: YoutubeMusicViewModel,
    queryState: androidx.compose.runtime.MutableState<String>,
    recentState: androidx.compose.runtime.MutableState<List<String>>,
    listState: LazyListState,
    row: @Composable (Item) -> Unit,
    link: com.music.musicflame.data.YoutubeLink.Parsed?,
    searching: Boolean,
    homeLoading: Boolean,
    albumsLoading: Boolean,
    kind: Kind,
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
) {
    val query by queryState
    val home by vm::home
    val popularAlbums by vm::popularAlbums
    val error by vm::error
    val results by vm::results
    var openAlbum by vm::openAlbum
    val textColor = LocalAppTextColor.current
    when {
        link != null -> YoutubeLinkPanel(link, hasBackgroundImage)

        searching -> SongListSkeleton(cardRadius = cardRadius, artRadius = cardRadius, hasBackgroundImage = hasBackgroundImage)

        query.isBlank() && kind == Kind.ALBUM -> {
            YoutubeMusicAlbumsTab(vm, cardRadius, hasBackgroundImage, homeLoading, albumsLoading)
        }

        query.isBlank() -> when {
            homeLoading && home.isEmpty() ->
                SongListSkeleton(cardRadius = cardRadius, artRadius = cardRadius, hasBackgroundImage = hasBackgroundImage)
            home.isEmpty() -> YoutubeMusicHomeEmpty(vm, hasBackgroundImage)
            else -> YoutubeMusicHomeList(vm, queryState, recentState, listState, row)
        }

        error != null -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val minHeight = maxHeight
            Box(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(requireNotNull(error) { "error es null" }, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
            }
        }

        results.isEmpty() -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val minHeight = maxHeight
            Box(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.ytm_no_results), color = textColor, fontWeight = FontWeight.Medium)
            }
        }

        kind == Kind.ALBUM -> LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            gridItems(results, key = { it.key }) { album ->
                AlbumCard(album, cardRadius) { openAlbum = album }
            }
        }

        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(results, key = { it.key }) { item -> row(item) }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun YoutubeMusicOverlays(
    vm: YoutubeMusicViewModel,
    jobs: List<YoutubeDownloader.Job>,
    downloaded: Map<String, String>,
    albumLoading: Boolean,
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
    playDownloaded: (Item) -> Unit,
    streamItem: (Item) -> Unit,
) {
    var openAlbum by vm::openAlbum
    val albumTracks by vm::albumTracks
    val albumError by vm::albumError
    var target by vm::target
    var preview by vm::preview
    openAlbum?.let { album ->
        AlbumDetail(
            album = album,
            tracks = albumTracks,
            loading = albumLoading,
            error = albumError,
            jobs = jobs,
            downloaded = downloaded,
            cardRadius = cardRadius,
            hasBackgroundImage = hasBackgroundImage,
            onBack = { openAlbum = null },
            onDownloadAll = { target = MusicDownloadTarget.Album(album, albumTracks) },
            onDownloadTrack = { target = MusicDownloadTarget.Single(it) },
            onPlay = playDownloaded,
            onStream = streamItem
        )
    }

    preview?.let { p ->
        MusicPreview(
            item = p,
            hasBackgroundImage = hasBackgroundImage,
            downloaded = p.videoId != null && downloaded.containsKey(p.videoId),
            onClose = { preview = null },
            onDownload = { target = MusicDownloadTarget.Single(p) },
            onPlayDownloaded = { playDownloaded(p) }
        )
    }
}

/** Pull to refresh: portada (sin búsqueda) o la búsqueda actual sin usar la caché. Si falla conserva lo que había. */

private fun playMusicDownload(
    context: android.content.Context,
    downloaded: Map<String, String>,
    item: Item,
    onPlayDownloaded: (title: String, artist: String, durationMs: Long, uri: String) -> Unit,
) {
    val vid = item.videoId ?: return
    val uri = downloaded[vid] ?: return
    if (YoutubeDownloads.isAvailable(context, uri)) {
        onPlayDownloaded(item.title, item.artist, (item.durationSec ?: 0L) * 1000L, uri)
    } else {
        YoutubeDownloads.forget(context, vid)
        Toast.makeText(context, context.getString(R.string.yt_downloaded_missing), Toast.LENGTH_LONG).show()
    }
}
