package com.music.musicflame.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import com.music.musicflame.ui.theme.LocalAppTextColor // <-- IMPORT AÑADIDO
import com.music.musicflame.ui.utils.safeScreenPadding

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenPlayer(
    song: Song,
    songList: List<Song>,
    playerManager: MusicPlayerManager,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit, // <-- NUEVO: Evento para sincronizar el botón Play/Pause
    onToggleFavorite: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onAddToPlaylist: () -> Unit,
    hasBackgroundImage: Boolean = false,
    // Se llama cada vez que la letra guardada de alguna canción cambia (se borra,
    // se encuentra online, o se inserta a mano), para que la lista de canciones
    // pueda refrescar el icono de "letra disponible" sin tener que reabrir la app.
    onLyricsChanged: () -> Unit = {},
    // Modo Highlights: avisa a quien guarda la lista (MainActivity) que la cola cambió, para
    // que el pager muestre exactamente las canciones que están sonando.
    onSongListChange: (List<Song>) -> Unit = {}
) {
    val context = LocalContext.current

    val coverStyle = rememberPlayerCoverStyle()

    // Estilo del reproductor expandido (Ajustes > Apariencia). CLASSIC = el Column de siempre.
    val playerStyle by PlayerStyleHolder.state(remember { com.music.musicflame.data.SettingsRepository(context) })

    val playerBg = rememberPlayerBackground(context, song, playerStyle, hasBackgroundImage)
    val blurSource = playerBg.blurSource
    val effectiveHasBg = playerBg.effectiveHasBg
    val bgColor = playerBg.bgColor

    // Ahora SIEMPRE respeta el color que el usuario eligió en Ajustes, haya o no
    // imagen/gif de fondo. Antes se forzaba a blanco encima de fondos, ignorando su elección.
    val adaptiveContentColor = LocalAppTextColor.current

    // Permiso del visualizador (RECORD_AUDIO): estado en rememberVisualizerPermissionState,
    // diálogo explicativo en VisualizerPermissionDialog (ver FullScreenPlayerState.kt).
    val visualizerPermission = rememberVisualizerPermissionState(context)
    val hasRecordAudioPermission by visualizerPermission.hasPermissionState
    VisualizerPermissionDialog(context, visualizerPermission)

    // DEFENSA y pager: ver rememberPlayerPagerState (FullScreenPlayerState.kt).
    val playerPager = rememberPlayerPagerState(song, songList, playerManager)
    val effectiveSongList = playerPager.effectiveSongList
    val pagerState = playerPager.pagerState

    // currentPositionMsState se pasa por referencia (sin leer .longValue acá): ver
    // rememberPlayerPositionState (FullScreenPlayerState.kt) y PlaybackSeekBar / LyricsWithLivePosition.
    val isDraggingState = remember { mutableStateOf(false) }
    val currentPositionMsState = rememberPlayerPositionState(song, isPlaying, playerManager, isDraggingState)

    // --- MOMENTOS (fragmentos favoritos de la canción) --- (ver PlayerMoments.kt)
    val momentsCtl = rememberPlayerMoments(song, context, playerManager, currentPositionMsState)

    // --- ECUALIZADOR (6to botón de la fila) --- (ver PlayerEqualizerDialogs.kt)
    val showEqChooserState = remember { mutableStateOf(false) }
    PlayerEqualizerDialogs(context, showEqChooserState)
    val highlightsActive = playerManager.highlightsActive.value

    PlayerMomentsDialogs(song, playerManager, momentsCtl, currentPositionMsState)


    val showLyricsState = remember { mutableStateOf(false) }
    val showLyrics by showLyricsState
    // NUEVO: pantalla de Cola editable — solo existe/se abre desde el reproductor
    // a pantalla completa. Vive como overlay independiente (igual que la
    // verificación de YouTube más abajo) para no interferir con el gesto de
    // swipe que ya usa esta pantalla para mostrar la letra.
    val showQueueScreenState = remember { mutableStateOf(false) }
    val settingsRepo = remember { com.music.musicflame.data.SettingsRepository(context) }
    val lyricsRepoRef = remember { com.music.musicflame.data.LyricsRepository(context) }
    val displaySettings = rememberPlayerDisplaySettings(settingsRepo)
    val equalizer = rememberPlayerEqualizerSettings(
        settingsRepo, effectiveHasBg, playerManager, isPlaying, hasRecordAudioPermission
    )

    val lyricsState = com.music.musicflame.ui.components.rememberLyricsState(song, lyricsRepoRef)
    val showYoutubeVerifyState = remember { mutableStateOf(false) }
    LyricsChangedEffect(lyricsState, onLyricsChanged)
    // --- CONTENEDOR EXTERIOR SIN INSETS ---
    // El fondo se pinta ACÁ y no en el Box interior (PlayerForeground): así la fila de arriba
    // del doble espejado toca el borde real de la pantalla. Capas: 1) fondo, 2) fila de arriba,
    // 3) contenido (carátula, letra, botones), que es lo único que respeta los insets.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (blurSource != null) MaterialTheme.colorScheme.background else bgColor)
    ) {

        // --- FONDO PROPIO (primera capa: queda DETRÁS de carátula, letra, ecualizador,
        // controles, cola y gestos). Solo existe si hay fondo propio activo; con "Sin fondo"
        // no se agrega nada al árbol y el reproductor queda exactamente como antes.
        if (blurSource != null) {
            PlayerBlurBackground(blurSource)
        } else if (playerBg.customConfig != null) {
            FullPlayerCustomBackground(
                config = playerBg.customConfig,
                onLoadFailed = playerBg.onCustomBgFailed
            )
        }
        // --- DOBLE ESPEJADO: fila de ARRIBA, pegada al borde REAL de la pantalla ---
        // Se declara ACÁ (primer hijo del Box exterior, justo después del
        // fondo) a propósito: en Compose, el primer hijo de un Box se dibuja
        // PRIMERO, o sea queda DETRÁS de los hijos siguientes. Queda encima
        // del fondo sólido (se ve) pero debajo de la carátula/letras/botones
        // (no los tapa).
        // RETRO dibuja su propio ecualizador dentro de la pantalla.
        // FULL_COVER: la fila que mira hacia abajo la dibuja el propio estilo en el borde curvo del panel (arriba la tapa la carátula).
        val hangingInStyle = playerStyle == PlayerStyle.FULL_COVER && !showLyrics
        if (playerStyle != PlayerStyle.RETRO && !hangingInStyle) PlayerMirroredTopRow(equalizer, showLyrics)

        val params = PlayerStyleParams(
            song = song,
            playerManager = playerManager,
            isPlaying = isPlaying,
            isFavorite = isFavorite,
            onCollapse = onCollapse,
            onPlayPause = onPlayPause,
            onToggleFavorite = onToggleFavorite,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onAddToPlaylist = onAddToPlaylist,
            onSongListChange = onSongListChange,
            pagerState = pagerState,
            effectiveSongList = effectiveSongList,
            coverStyle = coverStyle,
            effectiveHasBg = effectiveHasBg,
            adaptiveContentColor = adaptiveContentColor,
            currentPositionMsState = currentPositionMsState,
            isDraggingState = isDraggingState,
            highlightsActive = highlightsActive,
            momentsCtl = momentsCtl,
            displaySettings = displaySettings,
            equalizer = equalizer,
            hasRecordAudioPermission = hasRecordAudioPermission,
            showLyricsState = showLyricsState,
            showQueueScreenState = showQueueScreenState,
            showEqChooserState = showEqChooserState
        )
        PlayerForeground(playerStyle, params, bgColor, lyricsState, showYoutubeVerifyState, onLyricsChanged)
    }
}

private class PlayerBackgroundState(
    val customConfig: com.music.musicflame.data.FullPlayerBgConfig?,
    val blurSource: PlayerBlurSource?,
    val effectiveHasBg: Boolean,
    val bgColor: Color,
    val onCustomBgFailed: () -> Unit
)

@Composable
private fun rememberPlayerBackground(
    context: android.content.Context,
    song: Song,
    playerStyle: PlayerStyle,
    hasBackgroundImage: Boolean
): PlayerBackgroundState {
    // --- FONDO PROPIO DEL REPRODUCTOR (Ajustes > Apariencia > "Fondo del reproductor") ---
    // Independiente del fondo global (backgroundImageUri / playerGifUri / bgBrightness).
    // Se lee UNA sola vez al abrir el reproductor (remember): no cambia al cambiar de canción.
    // Si la carga falla en runtime, fullBgFailed lo apaga y todo vuelve a verse como "Sin fondo".
    val fullBgConfig = rememberFullPlayerBgConfig(context)
    var fullBgFailed by remember { mutableStateOf(false) }
    val customBgActive = fullBgConfig != null && !fullBgFailed
    // Con fondo propio activo el reproductor se trata como "con imagen de fondo" para que
    // los colores adaptativos de texto/íconos/ecualizador ya existentes se vean bien.
    // --- MODO "BLUR" (Ajustes > Apariencia > "Fondo del reproductor expandido") ---
    // null = modo Clásico: todo lo de abajo queda exactamente como siempre.
    val blurSource = rememberPlayerBlurSource(
        context, song, if (customBgActive) fullBgConfig else null, hasBackgroundImage,
        onCustomBgFailed = { fullBgFailed = true },
        forceBlur = playerStyle == PlayerStyle.ACORDE
    )
    val effectiveHasBg = hasBackgroundImage || customBgActive || blurSource is PlayerBlurSource.Cover

    val bgColor = if (effectiveHasBg) Color.Black.copy(alpha = 0.65f) else MaterialTheme.colorScheme.background
    return PlayerBackgroundState(
        customConfig = if (fullBgFailed) null else fullBgConfig,
        blurSource = blurSource,
        effectiveHasBg = effectiveHasBg,
        bgColor = bgColor,
        onCustomBgFailed = { fullBgFailed = true }
    )
}

@Composable
private fun LyricsChangedEffect(
    lyricsState: com.music.musicflame.ui.components.LyricsState,
    onLyricsChanged: () -> Unit
) {
    // Avisa hacia arriba (para refrescar el icono de "letra disponible" en la
    // lista) cada vez que una búsqueda de letra en curso termina, sea la
    // automática al abrir la canción, un "Reintentar" manual, o la disparada
    // por la verificación en YouTube.
    // También cuenta el botón "Buscar de nuevo" (isResearching).
    var wasLoadingLyrics by remember { mutableStateOf(false) }
    val lyricsBusy = lyricsState.isLoading || lyricsState.isResearching
    LaunchedEffect(lyricsBusy) {
        if (wasLoadingLyrics && !lyricsBusy) {
            onLyricsChanged()
        }
        wasLoadingLyrics = lyricsBusy
    }
}

/** Contenido por encima del fondo: gestos, ecualizador, letra o carátula y capas. */
@Composable
private fun PlayerForeground(
    style: PlayerStyle,
    p: PlayerStyleParams,
    bgColor: Color,
    lyricsState: com.music.musicflame.ui.components.LyricsState,
    showYoutubeVerifyState: MutableState<Boolean>,
    onLyricsChanged: () -> Unit
) {
    val showLyrics by p.showLyricsState
    val showYoutubeVerify by showYoutubeVerifyState

    Box(
        modifier = Modifier
            .fillMaxSize()
            // --- ESCUDO INVISIBLE: Esto intercepta TODOS los toques y evita que pasen a la UI de atrás ---
            .pointerInput(Unit) { detectTapGestures { } }
            // Respeta el notch/status bar arriba y la barra de navegación (gestos o
            // 3 botones) abajo, en cualquier celular. Va primero para que sea lo único
            // que separa el contenido de los bordes reales del sistema.
            .safeScreenPadding()
            .playerSwipeGestures(showYoutubeVerify, p.showLyricsState, p.showQueueScreenState)
    ) {
        if (style != PlayerStyle.RETRO || showLyrics) {
            PlayerEqualizerLayers(
                eq = p.equalizer,
                showLyrics = showLyrics,
                isPlaying = p.isPlaying,
                hasRecordAudioPermission = p.hasRecordAudioPermission,
                playerManager = p.playerManager,
                effectiveHasBg = p.effectiveHasBg,
                bgColor = bgColor
            )
        }


        PlayerLyricsOrCover(style, p, lyricsState, showYoutubeVerifyState, onLyricsChanged)
        PlayerQueueOverlay(
            playerManager = p.playerManager,
            song = p.song,
            adaptiveContentColor = p.adaptiveContentColor,
            effectiveHasBg = p.effectiveHasBg,
            bgColor = bgColor,
            showQueueScreenState = p.showQueueScreenState
        )

        PlayerYoutubeVerifyOverlay(
            song = p.song,
            lyricsState = lyricsState,
            showYoutubeVerifyState = showYoutubeVerifyState
        )
        // Mascota "mascot_relax" quitada de FullScreenPlayer a pedido: ya no se
        // dibuja acá (sigue existiendo el drawable/otros usos en otras pantallas,
        // como la card "Hogar de Shimuro" en SettingsScreen, esto no los toca).
    }
}

// --- LETRA Y COLA: cada una se controla con SU PROPIO lado, y ese mismo lado
// sirve tanto para entrar como para salir (toggle), sin mezclarlos:
//   - Swipe DERECHA: abre la Letra (se cierra con swipe izquierda).
//   - Swipe IZQUIERDA: abre la Cola (se cierra con swipe derecha).
// Se desactiva por completo mientras la verificación de YouTube está abierta
// (esa pantalla necesita todos los gestos para su propio WebView).
// Al vivir en el contenedor exterior (padre del HorizontalPager de carátulas y
// del Slider, y también padre del overlay de la Cola), cualquier drag que
// empiece sobre esos controles lo consumen ellos primero y este gesto no se
// activa ahí; solo reacciona en el resto de la pantalla.
private fun Modifier.playerSwipeGestures(
    showYoutubeVerify: Boolean,
    showLyricsState: MutableState<Boolean>,
    showQueueScreenState: MutableState<Boolean>
): Modifier = this
    .pointerInput(showYoutubeVerify) {
        if (showYoutubeVerify) return@pointerInput
        var totalDrag = 0f
        detectHorizontalDragGestures(
            onDragStart = { totalDrag = 0f },
            onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
            onDragEnd = {
                when {
                    showQueueScreenState.value -> {
                        // Ya estamos en la Cola (entró desde la derecha): swipe derecha
                        // la empuja de vuelta y regresa a la vista normal.
                        if (totalDrag > 120f) showQueueScreenState.value = false
                    }
                    showLyricsState.value -> {
                        // Ya estamos en la Letra (entró desde la izquierda): swipe izquierda
                        // la empuja de vuelta y regresa a la vista normal.
                        if (totalDrag < -120f) showLyricsState.value = false
                    }
                    else -> {
                        // Vista normal: derecha abre Letra, izquierda abre Cola.
                        if (totalDrag > 120f) showLyricsState.value = true
                        else if (totalDrag < -120f) showQueueScreenState.value = true
                    }
                }
                totalDrag = 0f
            },
            onDragCancel = { totalDrag = 0f }
        )
    }

@Composable
private fun PlayerLyricsOrCover(
    style: PlayerStyle,
    p: PlayerStyleParams,
    lyricsState: com.music.musicflame.ui.components.LyricsState,
    showYoutubeVerifyState: MutableState<Boolean>,
    onLyricsChanged: () -> Unit
) {
    androidx.compose.animation.AnimatedContent(
        targetState = p.showLyricsState.value,
        modifier = Modifier
            .fillMaxSize()
            // FULL_COVER va de borde a borde: sin padding lateral (la letra se lo pone abajo).
            .padding(horizontal = if (style == PlayerStyle.FULL_COVER) 0.dp else 24.dp, vertical = 8.dp),
        transitionSpec = {
            if (targetState) {
                // Abrir Letra (swipe derecha): entra desde la izquierda.
                (androidx.compose.animation.slideInHorizontally(tween(280)) { -it } + androidx.compose.animation.fadeIn(tween(280))) togetherWith
                        (androidx.compose.animation.slideOutHorizontally(tween(280)) { it } + androidx.compose.animation.fadeOut(tween(280)))
            } else {
                // Cerrar Letra (swipe izquierda): sale hacia la izquierda.
                (androidx.compose.animation.slideInHorizontally(tween(280)) { it } + androidx.compose.animation.fadeIn(tween(280))) togetherWith
                        (androidx.compose.animation.slideOutHorizontally(tween(280)) { -it } + androidx.compose.animation.fadeOut(tween(280)))
            }
        },
        label = "fullscreen_lyrics_toggle"
    ) { lyricsVisible ->
        if (lyricsVisible) {
            Box(modifier = Modifier.fillMaxSize().padding(horizontal = if (style == PlayerStyle.FULL_COVER) 24.dp else 0.dp)) {
            PlayerLyricsPage(
                song = p.song,
                adaptiveContentColor = p.adaptiveContentColor,
                currentPositionMsState = p.currentPositionMsState,
                lyricsState = lyricsState,
                displaySettings = p.displaySettings,
                showLyricsState = p.showLyricsState,
                showYoutubeVerifyState = showYoutubeVerifyState,
                onLyricsChanged = onLyricsChanged,
                isPlaying = p.isPlaying,
                // Posición en vivo para el resaltado palabra por palabra (la barra solo avanza cada 500 ms).
                livePositionMs = remember(p.playerManager) { { p.playerManager.currentPosition } }
            )
            }
        } else {
            if (style == PlayerStyle.CLASSIC) PlayerClassicContent(p)
            else PlayerStyleContent(style, p)
        }
    }
}

@Composable
private fun PlayerClassicContent(p: PlayerStyleParams) {
    val song = p.song
    val playerManager = p.playerManager
    val isPlaying = p.isPlaying
    val isFavorite = p.isFavorite
    val onCollapse = p.onCollapse
    val onPlayPause = p.onPlayPause
    val onToggleFavorite = p.onToggleFavorite
    val onSkipNext = p.onSkipNext
    val onSkipPrevious = p.onSkipPrevious
    val onAddToPlaylist = p.onAddToPlaylist
    val onSongListChange = p.onSongListChange
    val pagerState = p.pagerState
    val effectiveSongList = p.effectiveSongList
    val coverStyle = p.coverStyle
    val effectiveHasBg = p.effectiveHasBg
    val adaptiveContentColor = p.adaptiveContentColor
    val currentPositionMsState = p.currentPositionMsState
    val isDraggingState = p.isDraggingState
    val highlightsActive = p.highlightsActive
    val momentsCtl = p.momentsCtl
    val displaySettings = p.displaySettings
    val equalizer = p.equalizer
    val hasRecordAudioPermission = p.hasRecordAudioPermission
    val showLyricsState = p.showLyricsState
    val showQueueScreenState = p.showQueueScreenState
    val showEqChooserState = p.showEqChooserState
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FullScreenPlayerSeccion1(onCollapse, showLyricsState, showQueueScreenState)
        Spacer(modifier = Modifier.height(24.dp))

        PlayerCoverPager(
            pagerState = pagerState,
            effectiveSongList = effectiveSongList,
            coverStyle = coverStyle,
            effectiveHasBg = effectiveHasBg,
            adaptiveContentColor = adaptiveContentColor
        )

        Spacer(modifier = Modifier.height(16.dp))

        PlayerProgressSection(
            playerManager = playerManager,
            song = song,
            currentPositionMsState = currentPositionMsState,
            adaptiveContentColor = adaptiveContentColor,
            highlightsActive = highlightsActive,
            momentsCtl = momentsCtl,
            displaySettings = displaySettings,
            isDraggingState = isDraggingState
        )
        PlayerActionRow(
            playerManager = playerManager,
            highlightsActive = highlightsActive,
            adaptiveContentColor = adaptiveContentColor,
            onAddToPlaylist = onAddToPlaylist,
            onToggleFavorite = onToggleFavorite,
            isFavorite = isFavorite,
            momentsCtl = momentsCtl,
            effectiveSongList = effectiveSongList,
            onSongListChange = onSongListChange,
            showEqChooserState = showEqChooserState
        )
        Spacer(modifier = Modifier.height(24.dp))

        PlayerTransportRow(
            onSkipPrevious = onSkipPrevious,
            onPlayPause = onPlayPause,
            onSkipNext = onSkipNext,
            isPlaying = isPlaying,
            hasRecordAudioPermission = hasRecordAudioPermission,
            playerManager = playerManager,
            eq = equalizer,
            adaptiveContentColor = adaptiveContentColor
        )


        // Antes había un Spacer + el ecualizador fijo (48dp) aquí. Ahora el
        // ecualizador vive en la capa de fondo persistente (ver más arriba, antes
        // del AnimatedContent), así que solo dejamos aire de respiro al final;
        // el resto del espacio hacia abajo lo llena visualmente el ecualizador
        // de fondo, que se ve alrededor/detrás de estos controles.
        Spacer(modifier = Modifier.height(16.dp))
    }

}

@Composable
private fun FullScreenPlayerSeccion1(
    onCollapse: () -> Unit,
    showLyricsState: androidx.compose.runtime.MutableState<Boolean>,
    showQueueScreenState: androidx.compose.runtime.MutableState<Boolean>,
) {
    val adaptiveContentColor = LocalAppTextColor.current
    PlayerHeader(
        adaptiveContentColor = adaptiveContentColor,
        onCollapse = onCollapse,
        showLyricsState = showLyricsState,
        showQueueScreenState = showQueueScreenState
    )

}
