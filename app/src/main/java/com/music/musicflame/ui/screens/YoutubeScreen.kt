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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R
import com.music.musicflame.api.RetrofitClient
import com.music.musicflame.api.VideoDetailsItem
import com.music.musicflame.api.VideoItem
import com.music.musicflame.api.NetworkStatus
import com.music.musicflame.api.YouTubeRepository
import com.music.musicflame.api.YouTubeSuggestRepository
import com.music.musicflame.api.YoutubeAccountFeed
import com.music.musicflame.api.YoutubeFeedCache
import com.music.musicflame.api.bestUrl
import com.music.musicflame.api.isoDurationSeconds
import com.music.musicflame.api.isoToMillis
import com.music.musicflame.data.YoutubeDownloader
import com.music.musicflame.data.YoutubeDownloads
import com.music.musicflame.data.YoutubeSettings
import com.music.musicflame.ui.components.SongListSkeleton
import com.music.musicflame.ui.components.YoutubeLoginWebView
import com.music.musicflame.ui.components.YoutubePlayerScreen
import com.music.musicflame.ui.theme.LocalAppTextColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Video de YouTube tal como lo muestra esta pantalla (independiente de Song, que es de la biblioteca local). */
private data class YtVideo(
    val videoId: String,
    val title: String,
    val channel: String,
    val channelId: String?,
    val thumb: String,
    // Datos de la tarjeta. De la API de YouTube llegan crudos (se formatean al dibujar, según el idioma);
    // del feed de la cuenta llegan ya como texto localizado por YouTube.
    val durationSec: Long? = null,
    val views: Long? = null,
    val publishedMillis: Long? = null,
    val durationText: String? = null,
    val viewsText: String? = null,
    val publishedText: String? = null
)

private fun VideoItem.toYtVideo(untitled: String, unknown: String, details: Map<String, VideoDetailsItem>): YtVideo? {
    val vid = id?.videoId ?: return null
    val d = details[vid]
    return YtVideo(
        videoId = vid,
        title = snippet?.title ?: untitled,
        channel = snippet?.channelTitle ?: unknown,
        channelId = snippet?.channelId,
        thumb = snippet?.thumbnails?.bestUrl() ?: "",
        durationSec = d?.contentDetails?.duration.isoDurationSeconds(),
        views = d?.statistics?.viewCount?.toLongOrNull(),
        publishedMillis = d?.snippet?.publishedAt.isoToMillis()
    )
}

private fun VideoDetailsItem.toYtVideo(untitled: String, unknown: String): YtVideo? {
    val vid = id ?: return null
    return YtVideo(
        videoId = vid,
        title = snippet?.title ?: untitled,
        channel = snippet?.channelTitle ?: unknown,
        channelId = snippet?.channelId,
        thumb = snippet?.thumbnails?.bestUrl() ?: "",
        durationSec = contentDetails?.duration.isoDurationSeconds(),
        views = statistics?.viewCount?.toLongOrNull(),
        publishedMillis = snippet?.publishedAt.isoToMillis()
    )
}

private fun YoutubeAccountFeed.FeedVideo.toYt(untitled: String, unknown: String) = YtVideo(
    videoId = videoId,
    title = title.ifBlank { untitled },
    channel = channel.ifBlank { unknown },
    channelId = channelId,
    thumb = thumb,
    durationText = durationText.ifBlank { null },
    viewsText = viewsText.ifBlank { null },
    publishedText = publishedText.ifBlank { null }
)

/** Quita sufijos típicos de canales de música ("- Topic", "VEVO") para proponer un artista limpio. */
private fun cleanChannel(name: String): String =
    name.replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("VEVO$", RegexOption.IGNORE_CASE), "")
        .trim()

/** Quita "(Official Video)", "[Lyrics]", etc. del título propuesto. */
private fun cleanTitle(title: String): String =
    title.replace(Regex("\\s*[\\[(][^\\])]*(official|oficial|video|lyric|letra|audio|visualizer|hd|4k)[^\\])]*[\\])]", RegexOption.IGNORE_CASE), "")
        .trim()

/** Estado de YoutubeScreen: sobrevive a cambios de configuración. */
private class YoutubeViewModel : ViewModel() {
    var trending by mutableStateOf<List<YtVideo>>(emptyList())
    var results by mutableStateOf<List<YtVideo>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var suggestions by mutableStateOf<List<String>>(emptyList())
    var fieldFocused by mutableStateOf(false)
    var pickedSuggestion by mutableStateOf<String?>(null)
    var feedContinuation by mutableStateOf<String?>(null)
    var feedFailed by mutableStateOf(false)
    var showLogin by mutableStateOf(false)
    var accountMenu by mutableStateOf(false)
    var selected by mutableStateOf<YtVideo?>(null)
    var downloadTarget by mutableStateOf<YtVideo?>(null)
    var channel by mutableStateOf<Pair<String, String>?>(null)

    val trendingLoadingState = mutableStateOf(false)

    suspend fun loadFeed(
        context: android.content.Context,
        loggedInState: androidx.compose.runtime.MutableState<Boolean>,
        feedState: androidx.compose.runtime.MutableState<List<YtVideo>>,
        feedStaleState: androidx.compose.runtime.MutableState<Boolean>,
        feedLoadingState: androidx.compose.runtime.MutableState<Boolean>,
        avatarUrlState: androidx.compose.runtime.MutableState<String?>,
        untitled: String,
        unknown: String,
    ): Boolean {
        var loggedIn by loggedInState
        var feed by feedState
        var feedStale by feedStaleState
        var feedLoading by feedLoadingState
        var avatarUrl by avatarUrlState
        var feedContinuation by this::feedContinuation
        var feedFailed by this::feedFailed
        // Ya hay una carga en curso (p. ej. la de al entrar a la pestaña): se espera su resultado en vez de
        // devolver false, que mostraba el aviso de "revisa tu conexión" aunque todo estuviera bien.
        if (feedLoading) {
            while (feedLoading) delay(100)
            return feed.isNotEmpty()
        }
        feedLoading = true
        val hadFeed = feed.isNotEmpty()
        if (!hadFeed) feedFailed = false
        try {
            val page = YoutubeAccountFeed.fetch()
            if (page.videos.isEmpty()) {
                if (!hadFeed) feedFailed = true
                return false
            }
            feed = page.videos.map { it.toYt(untitled, unknown) }
            feedContinuation = page.continuation
            avatarUrl = page.avatar ?: avatarUrl
            feedFailed = false
            feedStale = false
            YoutubeFeedCache.save(context, page.videos, avatarUrl)
            return true
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (!com.music.musicflame.data.AppLog.isNoNetwork(e)) com.music.musicflame.data.AppLog.e("YOUTUBE_FEED", com.music.musicflame.data.LogText.of("e_yt_account"), e)
            if (e is YoutubeAccountFeed.NotLoggedInException) {
                loggedIn = false
                feed = emptyList()
                feedContinuation = null
                YoutubeFeedCache.clear(context)
            } else if (!hadFeed) {
                feedFailed = true
            }
            return false
        } finally {
            feedLoading = false
        }
    }

    /** Tendencias. true si hubo contenido nuevo; si falla conserva lo que había. */
    suspend fun loadTrending(
        untitled: String,
        unknown: String,
    ): Boolean {
        var trendingLoading by trendingLoadingState
        var trending by this::trending
        if (trendingLoading) {
            while (trendingLoading) delay(100)
            return trending.isNotEmpty()
        }
        trendingLoading = true
        try {
            val response = RetrofitClient.instance.getPopularMusicVideos()
            val fresh = response.items.mapNotNull { it.toYtVideo(untitled, unknown) }
            if (fresh.isEmpty()) return false
            trending = fresh
            return true
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            com.music.musicflame.data.AppLog.e("YOUTUBE_API", com.music.musicflame.data.LogText.of("e_yt_trending"), e)
            return false
        } finally {
            trendingLoading = false
        }
    }

    /** Repite la búsqueda actual sin esqueleto ni debounce. */
    suspend fun refreshSearch(
        queryState: androidx.compose.runtime.MutableState<String>,
        untitled: String,
        unknown: String,
    ): Boolean {
        val query by queryState
        var results by this::results
        var error by this::error
        val q = query
        return try {
            val response = YouTubeRepository.search(q)
            val details = YouTubeRepository.details(response.items.mapNotNull { it.id?.videoId })
            if (q == query) {
                results = response.items.mapNotNull { it.toYtVideo(untitled, unknown, details) }
                error = null
            }
            true
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            com.music.musicflame.data.AppLog.e("YOUTUBE_DEBUG", com.music.musicflame.data.LogText.of("e_refresh_search"), e)
            false
        }
    }

    /** Búsqueda con debounce: el LaunchedEffect de la pantalla la cancela al cambiar el texto. */
    suspend fun searchAsTyped(query: String, hasLink: Boolean, untitled: String, unknown: String, searchingState: androidx.compose.runtime.MutableState<Boolean>, resources: android.content.res.Resources) {
        var searching by searchingState
        if (query.isBlank() || hasLink) {
            searching = false; error = null; results = emptyList()
            return
        }
        searching = true
        delay(500)
        try {
            error = null
            val response = YouTubeRepository.search(query)
            // search.list no trae duración ni vistas: se piden aparte (1 sola llamada, 1 unidad de cuota).
            val details = YouTubeRepository.details(response.items.mapNotNull { it.id?.videoId })
            results = response.items.mapNotNull { it.toYtVideo(untitled, unknown, details) }
        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
            if (e is kotlinx.coroutines.CancellationException) throw e
            error = resources.getString(R.string.song_youtube_error_type, e.javaClass.simpleName)
            com.music.musicflame.data.AppLog.e("YOUTUBE_DEBUG", com.music.musicflame.data.LogText.of("e_generic"), e)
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
 * Pestaña YouTube (a la derecha de Álbumes): buscador propio con autocompletado, recomendaciones de la
 * cuenta real de YouTube del usuario (o tendencias si no hay sesión), ficha del video y descarga a MP3.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YoutubeScreen(
    hasBackgroundImage: Boolean,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    /** Reproduce el MP3 ya descargado con el reproductor de la app: (título, artista, duración en ms, uri). */
    onPlayDownloaded: (title: String, artist: String, durationMs: Long, uri: String) -> Unit = { _, _, _, _ -> }
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val vm = viewModel { YoutubeViewModel() }
    val context = LocalContext.current
    remember { YoutubeDownloads.init(context); true }
    val downloaded by YoutubeDownloads.map.collectAsState()
    val playDownloaded: (YtVideo) -> Unit = { v ->
        val uri = downloaded[v.videoId]
        if (uri != null) {
            if (YoutubeDownloads.isAvailable(context, uri)) {
                onPlayDownloaded(cleanTitle(v.title), cleanChannel(v.channel), (v.durationSec ?: 0L) * 1000L, uri)
            } else {
                YoutubeDownloads.forget(context, v.videoId)
                Toast.makeText(context, composeResources.getString(R.string.yt_downloaded_missing), Toast.LENGTH_LONG).show()
            }
        }
    }
    val untitled = stringResource(R.string.yt_untitled)
    val unknown = stringResource(R.string.common_unknown)
    val textColor = LocalAppTextColor.current
    val cardRadius = if (LocalUseRoundCorners.current) 16.dp else 0.dp

    val queryState = rememberSaveable { mutableStateOf("") }
    val query by queryState
    val link = remember(query) { com.music.musicflame.data.YoutubeLink.parse(query) }
    var trending by vm::trending
    val trendingLoadingState = vm.trendingLoadingState
    val trendingLoading by trendingLoadingState
    var results by vm::results
    val searchingState = remember { mutableStateOf(false) }
    val searching by searchingState
    var error by vm::error

    var suggestions by vm::suggestions
    var fieldFocused by vm::fieldFocused
    var pickedSuggestion by vm::pickedSuggestion

    // Cuenta de YouTube: la sesión vive en las cookies del WebView (ver YoutubeAccountFeed).
    val loggedInState = remember { mutableStateOf<Boolean>(YoutubeAccountFeed.isLoggedIn()) }
    var loggedIn by loggedInState
    // Última primera página guardada: la pestaña abre al instante con esto y se refresca en segundo plano.
    val cachedFeed = remember { if (YoutubeAccountFeed.isLoggedIn()) YoutubeFeedCache.load(context) else null }
    val feedState = remember { mutableStateOf<List<YtVideo>>(cachedFeed?.videos?.map { it.toYt(untitled, unknown) }.orEmpty()) }
    var feed by feedState
    val feedStaleState = remember { mutableStateOf<Boolean>(cachedFeed != null) }
    var feedStale by feedStaleState
    var feedContinuation by vm::feedContinuation
    val feedLoadingState = remember { mutableStateOf(false) }
    var feedLoading by feedLoadingState
    var feedFailed by vm::feedFailed
    var showLogin by vm::showLogin
    val avatarUrlState = remember { mutableStateOf<String?>(cachedFeed?.avatar) }
    var avatarUrl by avatarUrlState
    var accountMenu by vm::accountMenu

    var selected by vm::selected
    var downloadTarget by vm::downloadTarget
    var channel by vm::channel // id, nombre

    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    val listState = remember(query.isBlank()) { LazyListState() }

    YoutubeFeedEffects(vm, query, link != null, isActive, loggedInState, feedState, feedStaleState, searchingState, untitled, unknown, { vm.loadFeed(context, loggedInState, feedState, feedStaleState, feedLoadingState, avatarUrlState, untitled, unknown) }, { vm.loadTrending(untitled, unknown) })

    BackHandler(enabled = isActive && selected != null) { selected = null }
    BackHandler(enabled = isActive && channel != null && selected == null) { channel = null }

    val showingFeed = query.isBlank() && loggedIn && feed.isNotEmpty()
    val list = if (query.isBlank()) (if (showingFeed) feed else trending) else results
    val showSkeleton = searching || (query.isBlank() && (feedLoading || trendingLoading) && list.isEmpty())
    val jobs by YoutubeDownloader.jobs.collectAsState()

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {

            // --- Buscador propio ---
            YoutubeSearchBar(vm, queryState, loggedInState, avatarUrlState, feedStaleState, feedState, jobs, cardRadius, hasBackgroundImage)

            // --- Contenido (tirar hacia abajo para refrescar) ---
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    if (!refreshing) scope.launch {
                        refreshing = true
                        try {
                            val ok = when {
                                query.isNotBlank() -> vm.refreshSearch(queryState, untitled, unknown)
                                loggedIn -> vm.loadFeed(context, loggedInState, feedState, feedStaleState, feedLoadingState, avatarUrlState, untitled, unknown)
                                else -> vm.loadTrending(untitled, unknown)
                            }
                            if (ok) {
                                // Solo si la lista está en pantalla: animar sobre un LazyColumn sin componer se quedaría esperando.
                                if (listState.layoutInfo.totalItemsCount > 0) listState.animateScrollToItem(0)
                            } else {
                                // Solo se culpa a la conexión si el sistema realmente no tiene internet.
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
                YoutubeContent(vm, query, link, showSkeleton, showingFeed, list, listState, loggedInState, feedState, feedLoadingState, jobs, downloaded, playDownloaded, untitled, unknown, cardRadius, hasBackgroundImage)
            }
        }

        // --- Ficha del video ---
        YoutubeOverlays(vm, loggedInState, feedState, feedStaleState, jobs, downloaded, playDownloaded, hasBackgroundImage)
    }

    downloadTarget?.let { video ->
        DownloadDialog(video = video, onDismiss = { downloadTarget = null })
    }
}

@Composable
private fun cleanChannelSeccion1(
    loggedInState: androidx.compose.runtime.MutableState<Boolean>,
    vm: YoutubeViewModel,
    avatarUrlState: androidx.compose.runtime.MutableState<String?>,
    feedStaleState: androidx.compose.runtime.MutableState<Boolean>,
    feedState: androidx.compose.runtime.MutableState<List<YtVideo>>,
    hasBackgroundImage: Boolean,
) {
    var loggedIn by loggedInState
    var accountMenu by vm::accountMenu
    var showLogin by vm::showLogin
    var avatarUrl by avatarUrlState
    val context = LocalContext.current
    var feedStale by feedStaleState
    var feed by feedState
    var feedContinuation by vm::feedContinuation
    var feedFailed by vm::feedFailed
    Box {
        IconButton(
            onClick = { if (loggedIn) accountMenu = true else showLogin = true },
            modifier = Modifier.size(32.dp)
        ) {
            if (loggedIn && avatarUrl != null) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = stringResource(R.string.yt_account_logout),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(26.dp).clip(CircleShape)
                )
            } else {
                Icon(
                    Icons.Filled.AccountCircle,
                    stringResource(if (loggedIn) R.string.yt_account_logout else R.string.yt_account_login),
                    modifier = Modifier.size(24.dp),
                    tint = if (loggedIn) MaterialTheme.colorScheme.primary
                    else if (hasBackgroundImage) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        DropdownMenu(expanded = accountMenu, onDismissRequest = { accountMenu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.yt_account_logout)) },
                onClick = {
                    accountMenu = false
                    YoutubeAccountFeed.logout()
                    YoutubeFeedCache.clear(context)
                    loggedIn = false
                    feedStale = false
                    feed = emptyList()
                    feedContinuation = null
                    feedFailed = false
                    avatarUrl = null
                }
            )
        }
    }
}

@Composable
private fun VideoRow(
    video: YtVideo,
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
    downloading: Boolean,
    downloaded: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onPlay: () -> Unit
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
            val thumbShape = RoundedCornerShape(if (cardRadius > 0.dp) 10.dp else 0.dp)
            val durationLabel = video.durationText ?: video.durationSec?.let { formatVideoDuration(it) }
            Box(modifier = Modifier.width(96.dp).height(54.dp).clip(thumbShape)) {
                AsyncImage(
                    model = video.thumb,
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
                if (!durationLabel.isNullOrBlank()) {
                    Text(
                        durationLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(video.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = textColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(video.channel, fontSize = 13.sp, color = textColor.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val viewsPart = video.viewsText
                    ?: video.views?.let { stringResource(R.string.yt_views, formatCompactCount(it)) }
                val timePart = video.publishedText
                    ?: video.publishedMillis?.let { formatTimeAgo(it) }
                val meta = listOfNotNull(viewsPart, timePart).joinToString(" · ")
                if (downloaded) {
                    Text(
                        stringResource(R.string.yt_downloaded),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1
                    )
                } else if (meta.isNotBlank()) {
                    Text(meta, fontSize = 12.sp, color = textColor.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (downloading) {
                CircularProgressIndicator(modifier = Modifier.padding(8.dp).size(22.dp), strokeWidth = 2.dp)
            } else if (downloaded) {
                FilledIconButton(onClick = onPlay) {
                    Icon(Icons.Filled.PlayArrow, stringResource(R.string.yt_play_downloaded))
                }
            } else {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Filled.Download, stringResource(R.string.yt_download), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun DownloadJobCard(job: YoutubeDownloader.Job, cardRadius: androidx.compose.ui.unit.Dp, hasBackgroundImage: Boolean) {
    val status = when (job.phase) {
        YoutubeDownloader.Phase.QUEUED -> stringResource(R.string.yt_dl_queued)
        YoutubeDownloader.Phase.PREPARING -> stringResource(R.string.yt_dl_preparing)
        YoutubeDownloader.Phase.DOWNLOADING -> stringResource(R.string.yt_dl_downloading, (job.progress * 100).toInt())
        YoutubeDownloader.Phase.CONVERTING -> stringResource(R.string.yt_dl_converting)
        YoutubeDownloader.Phase.SAVING -> stringResource(R.string.yt_dl_saving)
        YoutubeDownloader.Phase.DONE -> stringResource(R.string.yt_dl_done, job.message ?: "")
        YoutubeDownloader.Phase.ERROR ->
            if (job.blocked) stringResource(R.string.yt_dl_blocked) else stringResource(R.string.yt_dl_error, job.message ?: "")
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cardRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (job.phase == YoutubeDownloader.Phase.ERROR) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (hasBackgroundImage) 0.85f else 1f)
        )
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(job.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(status, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (job.active) {
                    Spacer(Modifier.height(4.dp))
                    if (job.phase == YoutubeDownloader.Phase.DOWNLOADING) {
                        LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (!job.active) {
                IconButton(onClick = { YoutubeDownloader.dismiss(job.videoId) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Close, stringResource(R.string.main_close), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun VideoDetail(
    video: YtVideo,
    hasBackgroundImage: Boolean,
    jobs: List<YoutubeDownloader.Job>,
    downloaded: Boolean,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onPlay: () -> Unit,
    onChannel: () -> Unit
) {
    val textColor = LocalAppTextColor.current
    val job = jobs.firstOrNull { it.videoId == video.videoId }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (hasBackgroundImage) Color.Black.copy(alpha = 0.95f) else MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, stringResource(R.string.main_close), tint = if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.onSurface)
                }
            }
            YoutubePlayerScreen(videoId = video.videoId, modifier = Modifier.fillMaxWidth(), showSeekBar = true,
                tint = if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.onSurface)

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    video.title, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = if (hasBackgroundImage) Color.White else textColor
                )
                Text(video.channel, fontSize = 14.sp, color = (if (hasBackgroundImage) Color.White else textColor).copy(alpha = 0.7f))
                if (video.channelId?.startsWith("UC") == true) {
                    OutlinedButton(onClick = onChannel) { Text(stringResource(R.string.yt_view_channel)) }
                }

                if (downloaded) {
                    Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.yt_play_downloaded))
                    }
                    OutlinedButton(
                        onClick = onDownload,
                        enabled = job?.active != true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Download, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.yt_download))
                    }
                } else {
                    Button(
                        onClick = onDownload,
                        enabled = job?.active != true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Download, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.yt_download))
                    }
                }
                job?.let { DownloadJobCard(it, 16.dp, hasBackgroundImage) }
            }
        }
    }
}

@Composable
private fun DownloadDialog(video: YtVideo, onDismiss: () -> Unit) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    val cfg = remember { YoutubeSettings.get(context) }
    var title by remember { mutableStateOf(cleanTitle(video.title)) }
    var artist by remember { mutableStateOf(cleanChannel(video.channel)) }
    var album by remember { mutableStateOf(cfg.defaultAlbum.ifBlank { "YouTube" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.yt_dl_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.yt_dl_field_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(artist, { artist = it }, label = { Text(stringResource(R.string.yt_dl_field_artist)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(album, { album = it }, label = { Text(stringResource(R.string.yt_dl_field_album)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val hit = cfg.excludedWordIn(video.title)
                if (hit != null) {
                    Toast.makeText(context, composeResources.getString(R.string.yt_dl_excluded, hit), Toast.LENGTH_LONG).show()
                } else {
                    YoutubeDownloader.enqueue(
                        context,
                        YoutubeDownloader.Request(video.videoId, title.ifBlank { video.title }, artist, album)
                    )
                    onDismiss()
                }
            }) { Text(stringResource(R.string.yt_dl_start)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.yt_cancel)) } }
    )
}

@Composable
private fun YoutubeFeedEffects(
    vm: YoutubeViewModel,
    query: String,
    hasLink: Boolean,
    isActive: Boolean,
    loggedInState: androidx.compose.runtime.MutableState<Boolean>,
    feedState: androidx.compose.runtime.MutableState<List<YtVideo>>,
    feedStaleState: androidx.compose.runtime.MutableState<Boolean>,
    searchingState: androidx.compose.runtime.MutableState<Boolean>,
    untitled: String,
    unknown: String,
    loadFeed: suspend () -> Unit,
    loadTrending: suspend () -> Unit,
) {
    val composeResources = androidx.compose.ui.platform.LocalResources.current
    val context = LocalContext.current
    var loggedIn by loggedInState
    val feed by feedState
    val feedStale by feedStaleState
    val trending by vm::trending
    // Recomendaciones de la cuenta: se cargan al ENTRAR a la pestaña. Si se abrió con la caché, se
    // refrescan en segundo plano (la lista vieja se queda visible hasta que llega la nueva).
    LaunchedEffect(isActive, loggedIn) {
        if (!isActive) return@LaunchedEffect
        loggedIn = YoutubeAccountFeed.isLoggedIn()
        if (loggedIn && (feed.isEmpty() || feedStale)) loadFeed()
    }

    // Tendencias: se cargan al ENTRAR a la pestaña (el pager mantiene las pantallas compuestas).
    LaunchedEffect(isActive) {
        if (isActive && trending.isEmpty()) loadTrending()
    }

    // Búsqueda con debounce (no satura la cuota de la API).
    LaunchedEffect(query) {
        vm.searchAsTyped(query, hasLink, untitled, unknown, searchingState, composeResources)
    }

    // Autocompletar: debounce de 300 ms; no se muestra justo después de elegir una sugerencia.
    LaunchedEffect(query) {
        vm.suggestAsTyped(query, hasLink)
    }
}

@Composable
private fun YoutubeSearchBar(
    vm: YoutubeViewModel,
    queryState: androidx.compose.runtime.MutableState<String>,
    loggedInState: androidx.compose.runtime.MutableState<Boolean>,
    avatarUrlState: androidx.compose.runtime.MutableState<String?>,
    feedStaleState: androidx.compose.runtime.MutableState<Boolean>,
    feedState: androidx.compose.runtime.MutableState<List<YtVideo>>,
    jobs: List<YoutubeDownloader.Job>,
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
) {
    var query by queryState
    var suggestions by vm::suggestions
    var fieldFocused by vm::fieldFocused
    var pickedSuggestion by vm::pickedSuggestion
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
                Text(stringResource(R.string.yt_search_hint), fontSize = 14.sp, color = textColor.copy(alpha = 0.5f))
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 15.sp, color = textColor),
                cursorBrush = SolidColor(if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().onFocusChanged { fieldFocused = it.isFocused }
            )
            DropdownMenu(
                expanded = fieldFocused && suggestions.isNotEmpty(),
                onDismissRequest = { suggestions = emptyList() },
                properties = PopupProperties(focusable = false) // no le quita el foco/teclado al campo
            ) {
                suggestions.forEach { suggestion ->
                    DropdownMenuItem(
                        text = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = {
                            pickedSuggestion = suggestion
                            query = suggestion
                            suggestions = emptyList()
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
        cleanChannelSeccion1(loggedInState, vm, avatarUrlState, feedStaleState, feedState, hasBackgroundImage)
    }

    // --- Descargas en curso / recientes ---
    if (jobs.isNotEmpty()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            jobs.takeLast(3).forEach { job -> DownloadJobCard(job, cardRadius, hasBackgroundImage) }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun YoutubeContent(
    vm: YoutubeViewModel,
    query: String,
    link: com.music.musicflame.data.YoutubeLink.Parsed?,
    showSkeleton: Boolean,
    showingFeed: Boolean,
    list: List<YtVideo>,
    listState: LazyListState,
    loggedInState: androidx.compose.runtime.MutableState<Boolean>,
    feedState: androidx.compose.runtime.MutableState<List<YtVideo>>,
    feedLoadingState: androidx.compose.runtime.MutableState<Boolean>,
    jobs: List<YoutubeDownloader.Job>,
    downloaded: Map<String, String>,
    playDownloaded: (YtVideo) -> Unit,
    untitled: String,
    unknown: String,
    cardRadius: androidx.compose.ui.unit.Dp,
    hasBackgroundImage: Boolean,
) {
    val loggedIn by loggedInState
    var feed by feedState
    var feedLoading by feedLoadingState
    val error by vm::error
    var feedContinuation by vm::feedContinuation
    val feedFailed by vm::feedFailed
    var showLogin by vm::showLogin
    var selected by vm::selected
    var downloadTarget by vm::downloadTarget
    val textColor = LocalAppTextColor.current
    when {
        link != null -> YoutubeLinkPanel(link, hasBackgroundImage)

        showSkeleton -> SongListSkeleton(cardRadius = cardRadius, artRadius = cardRadius, hasBackgroundImage = hasBackgroundImage)
        error != null && query.isNotBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(requireNotNull(error) { "error es null" }, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
        }
        list.isEmpty() -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val minHeight = maxHeight
            // Desplazable (aunque no haya nada que mover) para que el gesto de refrescar también funcione aquí.
            Box(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minHeight),
                contentAlignment = Alignment.Center
            ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.OndemandVideo, contentDescription = null, modifier = Modifier.size(64.dp),
                    tint = if (hasBackgroundImage) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    if (query.isBlank()) stringResource(R.string.yt_empty) else stringResource(R.string.yt_no_results),
                    color = textColor, fontWeight = FontWeight.Medium
                )
                if (query.isBlank() && (!loggedIn || feedFailed)) {
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { showLogin = true }) {
                        Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(if (loggedIn && feedFailed) R.string.yt_feed_error else R.string.yt_login_hint),
                            fontSize = 13.sp, textAlign = TextAlign.Center
                        )
                    }
                }
            }
            }
        }
        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (query.isBlank() && !showingFeed) {
                item {
                    FilledTonalButton(
                        onClick = { showLogin = true },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(if (loggedIn && feedFailed) R.string.yt_feed_error else R.string.yt_login_hint),
                            fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            item {
                Text(
                    when {
                        query.isNotBlank() -> stringResource(R.string.yt_results)
                        showingFeed -> stringResource(R.string.yt_for_you)
                        else -> stringResource(R.string.yt_trending)
                    },
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = textColor.copy(alpha = 0.7f), modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }
            items(list, key = { it.videoId }) { video ->
                VideoRow(
                    video = video,
                    cardRadius = cardRadius,
                    hasBackgroundImage = hasBackgroundImage,
                    downloading = jobs.any { it.videoId == video.videoId && it.active },
                    downloaded = downloaded.containsKey(video.videoId),
                    onClick = { selected = video },
                    onDownload = { downloadTarget = video },
                    onPlay = { playDownloaded(video) }
                )
            }
            if (showingFeed && feedContinuation != null) {
                item(key = "feed_more") {
                    LaunchedEffect(feedContinuation) {
                        val token = feedContinuation ?: return@LaunchedEffect
                        if (feedLoading) return@LaunchedEffect
                        feedLoading = true
                        try {
                            val page = YoutubeAccountFeed.fetch(token)
                            val known = feed.map { it.videoId }.toHashSet()
                            feed = feed + page.videos
                                .filter { it.videoId !in known }
                                .map { it.toYt(untitled, unknown) }
                            feedContinuation = page.continuation
                        } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            if (!com.music.musicflame.data.AppLog.isNoNetwork(e)) com.music.musicflame.data.AppLog.e("YOUTUBE_FEED", com.music.musicflame.data.LogText.of("e_more"), e)
                            feedContinuation = null
                        } finally {
                            feedLoading = false
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun YoutubeOverlays(
    vm: YoutubeViewModel,
    loggedInState: androidx.compose.runtime.MutableState<Boolean>,
    feedState: androidx.compose.runtime.MutableState<List<YtVideo>>,
    feedStaleState: androidx.compose.runtime.MutableState<Boolean>,
    jobs: List<YoutubeDownloader.Job>,
    downloaded: Map<String, String>,
    playDownloaded: (YtVideo) -> Unit,
    hasBackgroundImage: Boolean,
) {
    val context = LocalContext.current
    var loggedIn by loggedInState
    var feed by feedState
    var feedStale by feedStaleState
    var feedContinuation by vm::feedContinuation
    var showLogin by vm::showLogin
    var channel by vm::channel
    var selected by vm::selected
    var downloadTarget by vm::downloadTarget
    if (showLogin) {
        YoutubeLoginWebView(
            onLoggedIn = {
                showLogin = false
                feed = emptyList()
                feedContinuation = null
                feedStale = false
                YoutubeFeedCache.clear(context)
                loggedIn = true
            },
            onClose = { showLogin = false }
        )
    }

    channel?.let { (channelId, name) ->
        if (selected == null) YoutubeChannelScreen(
            channelId = channelId,
            name = name,
            hasBackgroundImage = hasBackgroundImage,
            onClose = { channel = null },
            onOpen = { id, title, thumb -> selected = YtVideo(id, title, name, channelId, thumb) },
            onDownload = { id, title, thumb -> downloadTarget = YtVideo(id, title, name, channelId, thumb) }
        )
    }

    selected?.let { video ->
        VideoDetail(
            onChannel = {
                video.channelId?.let { channel = it to video.channel; selected = null }
            },
            video = video,
            hasBackgroundImage = hasBackgroundImage,
            jobs = jobs,
            downloaded = downloaded.containsKey(video.videoId),
            onClose = { selected = null },
            onDownload = { downloadTarget = video },
            onPlay = { playDownloaded(video) }
        )
    }
}

/** Pide la primera página del feed. Devuelve true si hubo contenido nuevo; si falla conserva lo que había. */


