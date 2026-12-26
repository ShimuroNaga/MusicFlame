package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import com.music.musicflame.ui.components.YoutubeVerifyWebView
import com.music.musicflame.ui.utils.safeScreenPadding
import com.music.musicflame.ui.components.LyricsState

/** Cabecera de la vista normal: ocultar reproductor, "Reproduciendo desde", Letra y Cola. */
@Composable
internal fun PlayerHeader(
    adaptiveContentColor: Color,
    onCollapse: () -> Unit,
    showLyricsState: MutableState<Boolean>,
    showQueueScreenState: MutableState<Boolean>
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        IconButton(
            onClick = onCollapse,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = (-12).dp)
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.fp_hide_player),
                modifier = Modifier.size(36.dp),
                tint = adaptiveContentColor
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center)
        ) {
            Text(
                text = stringResource(R.string.fp_playing_from),
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Bold,
                color = adaptiveContentColor.copy(alpha = 0.5f)
            )
            Text(
                text = "MusicFlame",
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = adaptiveContentColor
            )
        }

        // NUEVO: botón de Cola — único punto de entrada a QueueScreen.
        // "Queue" solo existe dentro del reproductor a pantalla completa.
    // También hay un botón de Letra a su lado (equivale al swipe derecha).
        Row(
            modifier = Modifier.align(Alignment.CenterEnd).offset(x = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showLyricsState.value = true }) {
                Icon(
                    imageVector = Icons.Filled.Lyrics,
                    contentDescription = stringResource(R.string.fp_lyrics),
                    tint = adaptiveContentColor
                )
            }
            IconButton(onClick = { showQueueScreenState.value = true }) {
                Icon(
                    imageVector = Icons.Filled.QueueMusic,
                    contentDescription = stringResource(R.string.q_title),
                    tint = adaptiveContentColor
                )
            }
        }
    }
}

/** Vista de Letra (barra superior con título/artista + LyricsWithLivePosition). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerLyricsPage(
    song: Song,
    adaptiveContentColor: Color,
    currentPositionMsState: MutableLongState,
    lyricsState: LyricsState,
    displaySettings: PlayerDisplaySettings,
    showLyricsState: MutableState<Boolean>,
    showYoutubeVerifyState: MutableState<Boolean>,
    onLyricsChanged: () -> Unit,
    isPlaying: Boolean = true,
    livePositionMs: (() -> Long)? = null
) {
    val lyricsSpeed = displaySettings.lyricsSpeed
    val lyricsAnimType = displaySettings.lyricsAnimType
    val lyricsColorMode = displaySettings.lyricsColorMode
    val lyricsCustomColorHex = displaySettings.lyricsCustomColorHex
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showLyricsState.value = false }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.q_back),
                    tint = adaptiveContentColor
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            // .weight(1f) para que la Column quede acotada al ancho
            // disponible de la fila; sin esto, el marquee del título no
            // tiene un límite de ancho contra el cual deslizarse.
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = adaptiveContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(velocity = (-30).dp)
                )
                Text(
                    text = song.artist,
                    fontSize = 12.sp,
                    color = adaptiveContentColor.copy(alpha = 0.7f),
                    maxLines = 1
                )
            }
        }
        // Ver comentario en currentPositionMsState más arriba: usamos el wrapper
        // LyricsWithLivePosition (definido al final del archivo) en vez de leer
        // currentPositionMsState.longValue acá directamente, para que el tick de
        // posición solo recomponga ese wrapper chico y no toda esta rama.
        LyricsWithLivePosition(
            positionState = currentPositionMsState,
            song = song,
            lyrics = lyricsState.lyrics,
            speed = lyricsSpeed,
            animationType = lyricsAnimType,
            textColorMode = lyricsColorMode,
            textColorCustomHex = lyricsCustomColorHex,
            isLoading = lyricsState.isLoading,
            searchFailed = lyricsState.searchFailed,
            onSearchOnline = lyricsState.onSearchOnline,
            onInsertManual = { raw ->
                lyricsState.onInsertManual(raw)
                onLyricsChanged()
            },
            onSearchYoutube = { showYoutubeVerifyState.value = true },
            onDeleteLyrics = {
                lyricsState.onDeleteLyrics()
                onLyricsChanged()
            },
            onResearch = lyricsState.onResearch,
            isResearching = lyricsState.isResearching,
            isPlaying = isPlaying,
            livePositionMs = livePositionMs,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Overlay de la Cola editable (entra deslizando desde la derecha). */
@Composable
internal fun PlayerQueueOverlay(
    playerManager: MusicPlayerManager,
    song: Song,
    adaptiveContentColor: Color,
    effectiveHasBg: Boolean,
    bgColor: Color,
    showQueueScreenState: MutableState<Boolean>
) {
    // Misma animación que la Letra (slide + fade, 280ms): entra deslizando desde la
    // derecha -tal como se abre, con swipe izquierda- y sale deslizando hacia la derecha.
    AnimatedVisibility(
        visible = showQueueScreenState.value,
        enter = slideInHorizontally(tween(280)) { it } + fadeIn(tween(280)),
        exit = slideOutHorizontally(tween(280)) { it } + fadeOut(tween(280))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .safeScreenPadding()
                // Escudo: igual que el resto de la pantalla, no deja pasar toques
                // hacia lo que esté detrás (mini-reproductor, lista, etc.)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            QueueScreen(
                playerManager = playerManager,
                currentSong = song,
                adaptiveContentColor = adaptiveContentColor,
                hasBackgroundImage = effectiveHasBg,
                onClose = { showQueueScreenState.value = false },
                onSongClick = { clickedSong ->
                    playerManager.playSongKeepingContext(clickedSong, playerManager.queue)
                }
            )
        }
    }
}

/** Overlay de verificación de YouTube para buscar el título de la letra. */
@Composable
internal fun PlayerYoutubeVerifyOverlay(
    song: Song,
    lyricsState: LyricsState,
    showYoutubeVerifyState: MutableState<Boolean>
) {
    if (showYoutubeVerifyState.value) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            YoutubeVerifyWebView(
                query = "${song.artist} ${song.title}",
                onTitleExtracted = { extractedTitle ->
                    lyricsState.onYoutubeTitleFound(extractedTitle)
                    showYoutubeVerifyState.value = false
                },
                onClose = { showYoutubeVerifyState.value = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
