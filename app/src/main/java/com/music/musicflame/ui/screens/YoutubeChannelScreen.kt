package com.music.musicflame.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.music.musicflame.R
import com.music.musicflame.api.ChannelPageItem
import com.music.musicflame.api.RetrofitClient
import com.music.musicflame.api.bestUrl
import com.music.musicflame.data.YoutubeLink
import com.music.musicflame.ui.theme.LocalAppTextColor
import kotlinx.coroutines.launch

/** Videos y playlists de un canal, con descarga. */
@Composable
internal fun YoutubeChannelScreen(
    channelId: String,
    name: String,
    hasBackgroundImage: Boolean,
    onClose: () -> Unit,
    onOpen: (id: String, title: String, thumb: String) -> Unit,
    onDownload: (id: String, title: String, thumb: String) -> Unit
) {
    val textColor = if (hasBackgroundImage) Color.White else LocalAppTextColor.current
    var tab by remember(channelId) { mutableStateOf(0) }
    var playlist by remember(channelId) { mutableStateOf<String?>(null) }
    var items by remember(channelId, tab) { mutableStateOf<List<ChannelPageItem>>(emptyList()) }
    var next by remember(channelId, tab) { mutableStateOf<String?>(null) }
    var loading by remember(channelId, tab) { mutableStateOf(false) }
    var failed by remember(channelId, tab) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Los canales "- Topic" son automáticos y no listan videos: se usa el canal real del artista.
    val isTopic = name.endsWith(" - Topic")
    var realId by remember(channelId) { mutableStateOf(if (isTopic) null else channelId) }
    var notFound by remember(channelId) { mutableStateOf(false) }

    suspend fun load(token: String?) {
        loading = true
        failed = false
        try {
            val api = RetrofitClient.instance
            val target = realId ?: run {
                fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
                val artist = name.removeSuffix(" - Topic")
                val wanted = setOf(key(artist), key(artist) + "official", key(artist) + "oficial")
                api.searchChannels(artist).items.firstOrNull {
                    val title = it.snippet?.title.orEmpty()
                    !title.endsWith(" - Topic") && key(title) in wanted
                }?.id?.channelId?.also { realId = it }
            }
            if (target == null) {
                notFound = true
            } else {
                val page = if (tab == 0) api.getPlaylistPage("UU" + target.removePrefix("UC"), token)
                else api.getChannelPlaylists(target, token)
                items = items + page.items
                next = page.nextPageToken
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            com.music.musicflame.data.AppLog.caught(e)
            failed = true
        }
        loading = false
    }

    LaunchedEffect(channelId, tab) { load(null) }
    BackHandler(enabled = playlist != null) { playlist = null }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (hasBackgroundImage) Color.Black.copy(alpha = 0.95f) else MaterialTheme.colorScheme.surface
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { if (playlist != null) playlist = null else onClose() }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.main_close), tint = textColor)
                }
            }
            val open = playlist
            if (open != null) {
                YoutubeLinkPanel(YoutubeLink.Parsed("https://www.youtube.com/playlist?list=$open", true), hasBackgroundImage)
                return@Column
            }
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                listOf(R.string.yt_channel_videos, R.string.yt_channel_playlists).forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(label)) })
                }
            }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                items(items) { item ->
                    val id = if (tab == 0) item.snippet?.resourceId?.videoId else item.id
                    val thumb = item.snippet?.thumbnails?.bestUrl()
                    // Sin miniatura = video privado o borrado.
                    if (id != null && (tab == 1 || thumb != null)) {
                        val title = item.snippet?.title.orEmpty()
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { if (tab == 0) onOpen(id, title, thumb.orEmpty()) else playlist = id }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(thumb, null, Modifier.width(96.dp).height(54.dp), contentScale = ContentScale.Crop)
                            Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), color = textColor,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (tab == 0) IconButton(onClick = { onDownload(id, title, thumb.orEmpty()) }) {
                                Icon(Icons.Filled.Download, stringResource(R.string.yt_download), tint = textColor)
                            }
                        }
                    }
                }
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 80.dp), contentAlignment = Alignment.Center) {
                        when {
                            loading -> CircularProgressIndicator()
                            notFound -> Text(stringResource(R.string.yt_channel_not_found), color = textColor)
                            failed -> FilledTonalButton(onClick = { scope.launch { load(next) } }) { Text(stringResource(R.string.ytm_retry)) }
                            next != null -> FilledTonalButton(onClick = { scope.launch { load(next) } }) { Text(stringResource(R.string.yt_load_more)) }
                        }
                    }
                }
            }
        }
    }
}
