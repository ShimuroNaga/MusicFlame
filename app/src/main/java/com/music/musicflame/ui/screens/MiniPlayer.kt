package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import com.music.musicflame.ui.theme.LocalAppTextColor // <-- IMPORT AÑADIDO
import com.music.musicflame.ui.utils.TransparentCardDefaults
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit
import androidx.compose.ui.res.stringResource
import com.music.musicflame.R

fun formatDuration(ms: Long): String {
    if (ms < 0) return "0:00"
    val minutes = TimeUnit.MILLISECONDS.toMinutes(ms)
    val seconds = TimeUnit.MILLISECONDS.toSeconds(ms) % 60
    return "%d:%02d".format(minutes, seconds)
}

@Composable
fun MiniPlayer(
    currentSong: Song?,
    isPlaying: Boolean,
    playerManager: MusicPlayerManager,
    hasBackgroundImage: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSwipeDownToHide: () -> Unit = {}, // NUEVO: se llama al deslizar el mini-reproductor hacia abajo
    style: MiniPlayerStyle = MiniPlayerStyle.CLASSIC
) {
    val progress = remember { mutableFloatStateOf(0f) }
    val currentMs = remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val isRounded = LocalUseRoundCorners.current
    val cornerRadius = if (isRounded) 24.dp else 0.dp

    // NUEVO: acumulador del gesto de swipe hacia abajo (no confundir con isDragging del slider)
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    val dismissThresholdPx = with(LocalDensity.current) { 45.dp.toPx() }

    // NUEVO: acumulador del gesto de swipe horizontal (izq/der) para cambiar de canción
    var horizontalDragAccumulator by remember { mutableFloatStateOf(0f) }
    val skipThresholdPx = with(LocalDensity.current) { 60.dp.toPx() }

    // Obtener duración total de forma segura
    val totalDuration = if (currentSong != null) {
        if (playerManager.duration > 0) playerManager.duration else currentSong.duration
    } else 0L

    // 1. Sincronización al regresar a la app (ON_RESUME)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !isDragging) {
                val duration = playerManager.duration
                val position = playerManager.currentPosition
                if (duration > 0) {
                    progress.floatValue = position.toFloat() / duration.toFloat()
                    currentMs.longValue = position
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 2. Bucle de progreso optimizado
    LaunchedEffect(isPlaying, currentSong, isDragging, lifecycleOwner) {
        if (currentSong != null && !isDragging) {
            // Solo consulta mientras la app se ve: con pantalla apagada no hay barra que mover.
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isPlaying) {
                    val duration = playerManager.duration
                    val position = playerManager.currentPosition

                    if (duration > 0) {
                        progress.floatValue = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                        currentMs.longValue = position
                    }
                    delay(500) // Actualiza la UI cada medio segundo
                }
            }

            // Si se pausa, hacemos una última actualización para asegurar que se quede en el punto exacto
            if (!isPlaying) {
                val duration = playerManager.duration
                val position = playerManager.currentPosition
                if (duration > 0) {
                    progress.floatValue = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    currentMs.longValue = position
                }
            }
        } else if (currentSong == null) {
            // Resetea todo si no hay canción
            progress.floatValue = 0f
            currentMs.longValue = 0L
        }
    }

    val gestureModifier = Modifier
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragAccumulator > dismissThresholdPx) {
                            onSwipeDownToHide()
                        }
                        dragAccumulator = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount > 0) { // solo acumulamos el arrastre hacia ABAJO
                            dragAccumulator += dragAmount
                            change.consume()
                        }
                    }
                )
            }
            // NUEVO: swipe horizontal → izquierda = siguiente, derecha = anterior
            .pointerInput(currentSong) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            currentSong == null -> {}
                            horizontalDragAccumulator <= -skipThresholdPx -> onSkipNext()
                            horizontalDragAccumulator >= skipThresholdPx -> onSkipPrevious()
                        }
                        horizontalDragAccumulator = 0f
                    },
                    onDragCancel = { horizontalDragAccumulator = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        if (currentSong != null) {
                            horizontalDragAccumulator += dragAmount
                            change.consume()
                        }
                    }
                )
            }
            .clickable(enabled = currentSong != null) { onExpand() }

    if (style != MiniPlayerStyle.CLASSIC) {
        MiniPlayerStyled(
            style = style,
            actions = MiniPlayerActions(
                song = currentSong,
                isPlaying = isPlaying,
                progress = progress,
                onPlayPause = onPlayPause,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                cycleIconRes = playerManager.cycleIconRes,
                cycleActive = playerManager.cycleMode.value != 0,
                onCycle = { playerManager.toggleCycleMode() },
                onSeekStart = { isDragging = true },
                onSeekChange = { v ->
                    val nv = v.coerceIn(0f, 1f)
                    progress.floatValue = nv
                    currentMs.longValue = (nv * totalDuration).toLong()
                },
                onSeekEnd = {
                    isDragging = false
                    playerManager.seekTo(currentMs.longValue)
                }
            ),
            hasBackgroundImage = hasBackgroundImage,
            gestureModifier = gestureModifier
        )
        return
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp) // Margen horizontal conservado para estética limpia
            .then(gestureModifier),
        shape = RoundedCornerShape(cornerRadius),
        colors = TransparentCardDefaults.surfaceContainer(hasBackgroundImage),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            // --- SLIDER COMPACTO + TIEMPOS ---
            // OPTIMIZACIÓN DE RENDIMIENTO: antes progress.floatValue/currentMs.longValue se leían
            // directo acá (en el cuerpo de MiniPlayer), lo que suscribía TODO MiniPlayer a sus
            // cambios — y como se actualizan cada 500ms mientras suena música, todo el mini-reproductor
            // se recomponía 2 veces por segundo solo por la barra de progreso. MiniPlayerSeekBar
            // (definido al final del archivo) recibe los objetos State y lee .value ADENTRO suyo,
            // así que ahora es el único que se recompone en cada tick.
            MiniPlayerSeekBar(
                hasSong = currentSong != null,
                progressState = progress,
                currentMsState = currentMs,
                totalDuration = totalDuration,
                onDragStart = { isDragging = true },
                onDragChange = { newValue ->
                    progress.floatValue = newValue
                    currentMs.longValue = (newValue * totalDuration).toLong()
                },
                onDragEnd = {
                    isDragging = false
                    playerManager.seekTo(currentMs.longValue)
                }
            )

            // --- INFO Y CONTROLES CON ANIMACIÓN ---
            AnimatedContent(
                targetState = currentSong?.title ?: stringResource(R.string.mp_no_playback),
                transitionSpec = {
                    slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(400)) + fadeIn() togetherWith
                            slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(400)) + fadeOut()
                },
                label = "song_title_animation"
            ) { title ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Info de la canción
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // <-- APLICANDO COLOR GLOBAL PRINCIPAL
                            color = LocalAppTextColor.current,
                            // NUEVO: si el título no cabe, se desliza solo (marquee) en
                            // vez de quedar cortado con "...".
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = currentSong?.artist ?: stringResource(R.string.mp_select_song),
                            fontSize = 12.sp,
                            // <-- APLICANDO COLOR GLOBAL SECUNDARIO
                            color = LocalAppTextColor.current.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Controles de audio (Los colores de los íconos se mantienen intactos)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Botón Cíclico
                        IconButton(
                            onClick = { playerManager.toggleCycleMode() },
                            enabled = currentSong != null,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = com.music.musicflame.ui.icons.styledRes(androidx.compose.ui.platform.LocalContext.current, playerManager.cycleIconRes)),
                                contentDescription = stringResource(R.string.mp_play_mode),
                                tint = if (playerManager.cycleMode.value != 0)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Botón Atrasar
                        IconButton(
                            onClick = onSkipPrevious,
                            enabled = currentSong != null,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipPrevious,
                                contentDescription = stringResource(R.string.fp_previous),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Botón Play/Pause
                        IconButton(
                            onClick = onPlayPause,
                            enabled = currentSong != null,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) stringResource(R.string.fp_pause) else stringResource(R.string.fp_play),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        // Botón Adelantar
                        IconButton(
                            onClick = onSkipNext,
                            enabled = currentSong != null,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = stringResource(R.string.fp_next),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Ver comentario de OPTIMIZACIÓN DE RENDIMIENTO más arriba, en la llamada a este composable. */
@Composable
private fun MiniPlayerSeekBar(
    hasSong: Boolean,
    progressState: State<Float>,
    currentMsState: State<Long>,
    totalDuration: Long,
    onDragStart: () -> Unit,
    onDragChange: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val progressValue = progressState.value
    val currentMsValue = currentMsState.value

    Slider(
        value = if (hasSong) progressValue else 0f,
        onValueChange = { newValue ->
            if (hasSong) {
                onDragStart()
                onDragChange(newValue)
            }
        },
        onValueChangeFinished = {
            if (hasSong) {
                onDragEnd()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp),
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
        )
    )

    // --- TIEMPOS ---
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (hasSong) formatDuration(currentMsValue) else "0:00",
            fontSize = 10.sp,
            // <-- APLICANDO COLOR GLOBAL SECUNDARIO
            color = LocalAppTextColor.current.copy(alpha = 0.7f)
        )
        Text(
            text = if (hasSong) formatDuration(totalDuration) else "0:00",
            fontSize = 10.sp,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            // <-- APLICANDO COLOR GLOBAL SECUNDARIO
            color = LocalAppTextColor.current.copy(alpha = 0.7f)
        )
    }
}