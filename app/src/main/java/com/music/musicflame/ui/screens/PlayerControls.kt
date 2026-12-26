package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song

/** Barra de progreso + tira de Momentos (vista normal). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerProgressSection(
    playerManager: MusicPlayerManager,
    song: Song,
    currentPositionMsState: MutableLongState,
    adaptiveContentColor: Color,
    highlightsActive: Boolean,
    momentsCtl: PlayerMoments,
    displaySettings: PlayerDisplaySettings,
    isDraggingState: MutableState<Boolean>,
    // --- Opciones para los estilos nuevos (con los valores por defecto queda IGUAL que siempre) ---
    showTimes: Boolean = true,
    thin: Boolean = false,
    remainingMode: Boolean = false,
    accentColor: Color? = null,
    bottomSpacing: Dp? = null
) {
    val moments by momentsCtl.momentsState
    val momentsColorMode = displaySettings.momentsColorMode
    val momentsCustomColorHex = displaySettings.momentsCustomColorHex

    val totalDuration = if (playerManager.duration > 0) playerManager.duration else song.duration

    // Ver comentario en currentPositionMsState más arriba: PlaybackSeekBar
    // (definido al final del archivo) es quien lee currentPositionMsState.longValue,
    // así que es el único que se recompone cada 500ms, no toda esta rama de la pantalla.
    PlaybackSeekBar(
        positionState = currentPositionMsState,
        totalDuration = totalDuration,
        adaptiveContentColor = adaptiveContentColor,
        moments = if (highlightsActive) emptyList() else moments,
        momentsColorMode = momentsColorMode,
        momentsCustomColorHex = momentsCustomColorHex,
        showTimes = showTimes,
        thin = thin,
        remainingMode = remainingMode,
        accentColor = accentColor,
        onDragStart = { isDraggingState.value = true },
        onDragChange = { newPositionMs -> currentPositionMsState.longValue = newPositionMs },
        onDragEnd = { finalPositionMs ->
            isDraggingState.value = false
            playerManager.seekTo(finalPositionMs)
        }
    )

    // Tira de momentos: solo aparece si la canción tiene al menos uno (y no en Highlights).
    if (moments.isNotEmpty() && !highlightsActive) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { momentsCtl.jumpToMoment(false) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.KeyboardArrowLeft, stringResource(R.string.fp_prev_moment), tint = adaptiveContentColor)
            }
            Text(
                text = if (moments.size == 1) stringResource(R.string.fp_one_moment) else stringResource(R.string.fp_n_moments, moments.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { momentsCtl.showMomentsDialogState.value = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
            IconButton(onClick = { momentsCtl.jumpToMoment(true) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.KeyboardArrowRight, stringResource(R.string.fp_next_moment), tint = adaptiveContentColor)
            }
        }
    }

    Spacer(modifier = Modifier.height(bottomSpacing ?: if (moments.isNotEmpty() && !highlightsActive) 12.dp else 32.dp))
}

/** Fila de acciones: modo de reproducción, playlist, Momento, Highlights, favorito y ecualizador. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerActionRow(
    playerManager: MusicPlayerManager,
    highlightsActive: Boolean,
    adaptiveContentColor: Color,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    isFavorite: Boolean,
    momentsCtl: PlayerMoments,
    effectiveSongList: List<Song>,
    onSongListChange: (List<Song>) -> Unit,
    showEqChooserState: MutableState<Boolean>
) {
    val moments by momentsCtl.momentsState
    val markStartMs by momentsCtl.markStartState

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { playerManager.toggleCycleMode() }) {
            Icon(
                painter = painterResource(id = com.music.musicflame.ui.icons.styledRes(androidx.compose.ui.platform.LocalContext.current, playerManager.cycleIconRes)), // ¡Aquí se actualiza solo!
                contentDescription = stringResource(R.string.fp_play_mode),
                // Pinta de color primario solo si NO es el modo 0 (Normal)
                tint = if (playerManager.cycleMode.value != 0)
                    MaterialTheme.colorScheme.primary
                else
                    adaptiveContentColor
            )
        }

        IconButton(onClick = onAddToPlaylist) {
            Icon(Icons.Filled.PlaylistAdd, contentDescription = stringResource(R.string.fp_add_playlist), tint = adaptiveContentColor)
        }

        // MOMENTO: toque = marcar inicio/fin; mantener = guardar los últimos 15 s.
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = { momentsCtl.onMomentTap() },
                    onLongClick = { momentsCtl.onMomentLongPress() }
                ),
            contentAlignment = Alignment.Center
        ) {
            val marking = markStartMs != null
            Icon(
                imageVector = if (marking || moments.isNotEmpty()) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                contentDescription = stringResource(R.string.fp_moment),
                tint = if (marking) MaterialTheme.colorScheme.primary
                else adaptiveContentColor.copy(alpha = if (highlightsActive) 0.38f else 1f)
            )
        }

        // HIGHLIGHTS: reproduce solo los momentos de toda la biblioteca.
        // Toque = activar/desactivar. Mantener presionado = administrar (borrar) TODOS los momentos.
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = { momentsCtl.toggleHighlights(effectiveSongList, onSongListChange) },
                    onLongClick = { momentsCtl.showAllMomentsDialogState.value = true }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = stringResource(R.string.fp_highlights),
                tint = if (highlightsActive) MaterialTheme.colorScheme.primary else adaptiveContentColor
            )
        }

        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = stringResource(R.string.fp_favorite),
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else adaptiveContentColor,
                modifier = Modifier.size(28.dp)
            )
        }

        // ECUALIZADOR: abre el selector con Studio Pro EQ (5 bandas) y EQ PRO (10 bandas).
        IconButton(onClick = { showEqChooserState.value = true }) {
            Icon(
                imageVector = Icons.Filled.Equalizer,
                contentDescription = stringResource(R.string.fp_equalizer),
                tint = adaptiveContentColor
            )
        }
    }
}

/** Fila de transporte: anterior, Play/Pause (con aro/ondas del ecualizador) y siguiente. */
@Composable
internal fun PlayerTransportRow(
    onSkipPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    isPlaying: Boolean,
    hasRecordAudioPermission: Boolean,
    playerManager: MusicPlayerManager,
    eq: PlayerEqualizerSettings,
    adaptiveContentColor: Color
) {
    val equalizerStyle = eq.style
    val equalizerColorMode = eq.colorMode
    val equalizerCustomColorHex = eq.customColorHex
    val equalizerAdaptiveColor = eq.adaptiveColor
    val equalizerBarCount = eq.barCount

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onSkipPrevious) {
            Icon(Icons.Filled.SkipPrevious, stringResource(R.string.fp_previous), modifier = Modifier.size(44.dp), tint = adaptiveContentColor)
        }

        // El Box de afuera solo crece cuando el estilo elegido necesita aire
        // extra alrededor del botón: PULSE_CIRCLE_RING_SIZE (118dp) para el
        // aro del círculo pulsante, CONCENTRIC_RIPPLES_SIZE (160dp) para que
        // las ondas concéntricas tengan espacio real donde expandirse; con
        // cualquier otro estilo queda en 76dp como siempre (no le cambia el
        // tamaño ni el espaciado de la fila a nadie más).
        // FIX (ondas concéntricas deformaban el reproductor): antes este Box
        // crecía a 160dp para CONCENTRIC_RIPPLES, o sea la fila de transporte
        // pasaba de 76dp a 160dp de alto y empujaba/encogía todo lo de arriba
        // (carátula, barra de progreso, acciones). Los demás estilos NUNCA tocan
        // el layout: se dibujan como capa. Ahora las ondas hacen lo mismo — el
        // Box se queda en 76dp y las ondas se dibujan desbordando (ver abajo).
        // El aro del círculo pulsante y las ondas concéntricas viven ahora en PlayerPlayPauseHalo
        // (más abajo) para que los demás estilos del reproductor también los usen.
        PlayerPlayPauseHalo(
            isPlaying = isPlaying,
            hasRecordAudioPermission = hasRecordAudioPermission,
            playerManager = playerManager,
            eq = eq
        ) {
            Surface(
                onClick = onPlayPause,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(76.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) stringResource(R.string.fp_pause) else stringResource(R.string.fp_play),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
        }

        IconButton(onClick = onSkipNext) {
            Icon(Icons.Filled.SkipNext, stringResource(R.string.fp_next), modifier = Modifier.size(44.dp), tint = adaptiveContentColor)
        }
    }
}

/**
 * Botón de play/pausa con el efecto del ecualizador elegido (Ajustes > Apariencia): aro del círculo
 * pulsante u ondas concéntricas, dibujados DETRÁS de [content] y centrados en él.
 *
 * [baseSize] es el diámetro del botón. Con ringOverflows = false (vista clásica) el Box crece a
 * PULSE_CIRCLE_RING_SIZE con el círculo pulsante, igual que siempre. Con ringOverflows = true
 * (los demás estilos) el Box se queda en baseSize y los aros se dibujan desbordando, así no
 * empujan ni aprietan los botones de alrededor. Los aros escalan con baseSize.
 */
@Composable
internal fun PlayerPlayPauseHalo(
    isPlaying: Boolean,
    hasRecordAudioPermission: Boolean,
    playerManager: MusicPlayerManager,
    eq: PlayerEqualizerSettings,
    modifier: Modifier = Modifier,
    baseSize: androidx.compose.ui.unit.Dp = 76.dp,
    ringOverflows: Boolean = false,
    // Botón NO circular (píldora de Pulso): los aros siguen su forma en vez de ser círculos.
    pillSize: androidx.compose.ui.unit.DpSize? = null,
    content: @Composable () -> Unit
) {
    val equalizerStyle = eq.style
    val pulseSize = baseSize * (PULSE_CIRCLE_RING_SIZE / 76.dp)
    val ripplesSize = baseSize * (CONCENTRIC_RIPPLES_SIZE / 76.dp)
    val pillOverflow = (pillSize?.height ?: 0.dp) * 0.85f
    val pillRingSize = pillSize?.let { androidx.compose.ui.unit.DpSize(it.width + pillOverflow * 2, it.height + pillOverflow * 2) }
    val boxSize = if (!ringOverflows && equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.PULSE_CIRCLE) pulseSize else baseSize
    Box(
        modifier = if (pillSize != null) modifier.size(pillSize) else modifier.size(boxSize),
        contentAlignment = Alignment.Center
    ) {
        if (equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.PULSE_CIRCLE) {
            EqualizerRainbowColor(
                mode = eq.colorMode,
                customHex = eq.customColorHex,
                adaptiveColor = eq.adaptiveColor,
                alpha = 0.55f
            ) { color ->
                com.music.musicflame.ui.components.GraphicEqualizer(
                    style = com.music.musicflame.ui.components.EqualizerStyle.PULSE_CIRCLE,
                    audioSessionId = playerManager.audioSessionId.value,
                    isPlaying = isPlaying,
                    hasRecordAudioPermission = hasRecordAudioPermission,
                    color = color,
                    barCount = eq.barCount,
                    modifier = if (pillRingSize != null) Modifier.requiredSize(pillRingSize) else if (ringOverflows) Modifier.requiredSize(pulseSize) else Modifier.fillMaxSize(),
                    pillSize = pillSize
                )
            }
        }

        if (equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.CONCENTRIC_RIPPLES) {
            EqualizerRainbowColor(
                mode = eq.colorMode,
                customHex = eq.customColorHex,
                adaptiveColor = eq.adaptiveColor,
                alpha = 0.55f
            ) { color ->
                com.music.musicflame.ui.components.GraphicEqualizer(
                    style = com.music.musicflame.ui.components.EqualizerStyle.CONCENTRIC_RIPPLES,
                    audioSessionId = playerManager.audioSessionId.value,
                    isPlaying = isPlaying,
                    hasRecordAudioPermission = hasRecordAudioPermission,
                    color = color,
                    barCount = eq.barCount,
                    // requiredSize ignora las constraints del Box: las ondas se expanden por fuera sin ocupar espacio.
                    modifier = if (pillRingSize != null) Modifier.requiredSize(pillRingSize) else Modifier.requiredSize(ripplesSize),
                    pillSize = pillSize
                )
            }
        }

        content()
    }
}
