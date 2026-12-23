package com.music.musicflame.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.YoutubeDownloader
import com.music.musicflame.data.YoutubeDownloads
import com.music.musicflame.data.YoutubeLink
import com.music.musicflame.data.YoutubeSettings
import com.music.musicflame.ui.theme.LocalAppTextColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Contenido del enlace pegado, con descarga de una canción o de todas. */
@Composable
internal fun YoutubeLinkPanel(link: YoutubeLink.Parsed, hasBackgroundImage: Boolean) {
    val context = LocalContext.current
    val textColor = if (hasBackgroundImage) Color.White else LocalAppTextColor.current
    val cfg = remember { YoutubeSettings.get(context) }
    var quality by remember { mutableStateOf(cfg.quality) }
    var retry by remember { mutableStateOf(0) }
    var info by remember(link.url) { mutableStateOf<YoutubeDownloader.LinkInfo?>(null) }
    var failed by remember(link.url) { mutableStateOf(false) }
    val jobs by YoutubeDownloader.jobs.collectAsState()
    val downloaded by YoutubeDownloads.map.collectAsState()

    LaunchedEffect(link.url, retry) {
        info = null
        failed = false
        try {
            info = withContext(Dispatchers.IO) { YoutubeDownloader.resolveLink(context.applicationContext, link) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            com.music.musicflame.data.AppLog.e("YOUTUBE_LINK", "No se pudo leer el enlace", e)
            failed = true
        }
    }

    /** Devuelve false si la canción se omitió (ya en cola o con palabra excluida). */
    fun enqueue(data: YoutubeDownloader.LinkInfo, track: YoutubeDownloader.LinkTrack): Boolean {
        if (YoutubeDownloader.isBusy(track.videoId) || cfg.excludedWordIn(track.title) != null) return false
        val album = data.album ?: cfg.defaultAlbum.ifBlank { "YouTube" }
        YoutubeDownloader.enqueue(
            context,
            YoutubeDownloader.Request(track.videoId, track.title, track.artist, album, quality, data.coverUrl)
        )
        return true
    }

    val data = info
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (failed || (data != null && data.tracks.isEmpty())) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.yt_link_error), color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = { retry++ }) { Text(stringResource(R.string.ytm_retry)) }
                }
            }
        } else if (data == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        } else {
            item {
                Column {
                    data.album?.let { Text(it, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YoutubeSettings.QUALITIES.forEach { q ->
                            FilterChip(selected = quality == q, onClick = { quality = q }, label = { Text("$q kbps") })
                        }
                    }
                    if (data.tracks.size > 1) {
                        Button(
                            onClick = {
                                val started = data.tracks.count { it.videoId !in downloaded && enqueue(data, it) }
                                Toast.makeText(context, context.getString(R.string.ytm_album_started, started), Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.yt_link_download_all, data.tracks.size)) }
                    }
                }
            }
            items(data.tracks, key = { it.videoId }) { track ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = textColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, fontSize = 12.sp, color = textColor.copy(alpha = 0.7f), maxLines = 1)
                    }
                    when {
                        jobs.any { it.videoId == track.videoId && it.active } ->
                            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                        track.videoId in downloaded -> Icon(
                            Icons.Filled.CheckCircle, stringResource(R.string.yt_downloaded),
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp)
                        )
                        else -> IconButton(onClick = {
                            val hit = cfg.excludedWordIn(track.title)
                            if (hit != null) {
                                Toast.makeText(context, context.getString(R.string.yt_dl_excluded, hit), Toast.LENGTH_LONG).show()
                            } else {
                                enqueue(data, track)
                            }
                        }) { Icon(Icons.Filled.Download, stringResource(R.string.yt_dl_start), tint = textColor) }
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}
