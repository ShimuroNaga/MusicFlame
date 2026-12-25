package com.music.musicflame.ui.components

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.Song
import com.music.musicflame.data.mediaUriFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date
import java.util.Locale

/** Metadatos y calidad de una canción. Lo que el archivo no traiga no se muestra. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongInfoSheet(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val rows by produceState(emptyList<Pair<Int, String>>(), song.path) {
        value = withContext(Dispatchers.IO) { readInfo(context, song) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SelectionContainer {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AlbumArt(albumArtUri = song.albumArtUri, size = 88.dp, cornerRadius = 12.dp,
                        filePath = song.path, isCustomCover = song.hasCustomCover)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(song.title, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // Lo técnico, de un vistazo.
                val quick = listOf(R.string.info_format, R.string.info_bitrate, R.string.info_sample_rate, R.string.info_duration)
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.forEach { key ->
                        rows.firstOrNull { it.first == key }?.let { (_, value) ->
                            Surface(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(12.dp), MaterialTheme.colorScheme.secondaryContainer) {
                                Box(Modifier.padding(vertical = 10.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                    Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                val fileKeys = listOf(R.string.info_channels, R.string.info_size, R.string.info_date_added, R.string.info_file, R.string.info_path)
                val skip = quick + listOf(R.string.info_song_title, R.string.info_artist)
                InfoSection(R.string.info_section_tags, rows.filter { it.first !in fileKeys && it.first !in skip })
                InfoSection(R.string.info_section_file, rows.filter { it.first in fileKeys })
            }
        }
    }
}

@Composable
private fun InfoSection(title: Int, rows: List<Pair<Int, String>>) {
    if (rows.isEmpty()) return
    Column {
        Text(stringResource(title), fontSize = 14.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Surface(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), MaterialTheme.colorScheme.surfaceContainerHighest) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                rows.forEachIndexed { i, (label, value) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(label), Modifier.weight(0.4f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, Modifier.weight(0.6f), fontSize = 14.sp, textAlign = TextAlign.End)
                    }
                }
            }
        }
    }
}

private fun readInfo(context: Context, song: Song): List<Pair<Int, String>> {
    val uri = mediaUriFor(song.path)
    val tags = mutableMapOf<Int, String>()
    var sampleRate: Int? = null
    var channels: Int? = null
    var mime: String? = null
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        listOf(
            MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST, MediaMetadataRetriever.METADATA_KEY_COMPOSER,
            MediaMetadataRetriever.METADATA_KEY_GENRE, MediaMetadataRetriever.METADATA_KEY_YEAR,
            MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER, MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER,
            MediaMetadataRetriever.METADATA_KEY_BITRATE
        ).forEach { key -> retriever.extractMetadata(key)?.takeIf { it.isNotBlank() }?.let { tags[key] = it } }
    } catch (e: Exception) {
        com.music.musicflame.data.AppLog.caught(e)
    } finally {
        retriever.release()
    }
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val type = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (!type.startsWith("audio/")) continue
            mime = type
            if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            break
        }
    } catch (e: Exception) {
        com.music.musicflame.data.AppLog.caught(e)
    } finally {
        extractor.release()
    }

    var fileName = File(song.path).name
    var size = File(song.path).length()
    if (uri.scheme == "content") {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) { fileName = it.getString(0).orEmpty(); size = it.getLong(1) }
            }
        } catch (e: Exception) {
            com.music.musicflame.data.AppLog.caught(e)
        }
    }

    fun tag(key: Int) = tags[key]
    return listOf(
        R.string.info_song_title to song.title,
        R.string.info_artist to song.artist,
        R.string.info_album to song.album,
        R.string.info_album_artist to tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
        R.string.info_composer to tag(MediaMetadataRetriever.METADATA_KEY_COMPOSER),
        R.string.info_genre to (song.genre ?: tag(MediaMetadataRetriever.METADATA_KEY_GENRE)),
        R.string.info_year to (song.year?.takeIf { it > 0 }?.toString() ?: tag(MediaMetadataRetriever.METADATA_KEY_YEAR)),
        R.string.info_track to tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER),
        R.string.info_disc to tag(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER),
        R.string.info_duration to DateUtils.formatElapsedTime(song.duration / 1000),
        R.string.info_format to (fileName.substringAfterLast('.', "").uppercase(Locale.ROOT).ifEmpty { null } ?: mime),
        R.string.info_bitrate to tag(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let { "${it / 1000} kbps" },
        R.string.info_sample_rate to sampleRate?.let { "${it / 1000.0} kHz" },
        R.string.info_channels to channels?.toString(),
        R.string.info_size to size.takeIf { it > 0 }?.let { Formatter.formatFileSize(context, it) },
        R.string.info_date_added to song.dateAdded.takeIf { it > 0 }?.let {
            // MediaStore la da en segundos.
            DateFormat.getMediumDateFormat(context).format(Date(if (it < 100_000_000_000L) it * 1000 else it))
        },
        R.string.info_file to fileName,
        R.string.info_path to song.path
    ).mapNotNull { (label, value) -> value?.takeIf { it.isNotBlank() }?.let { label to it } }
}
