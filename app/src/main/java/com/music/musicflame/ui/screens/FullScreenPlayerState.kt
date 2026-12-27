package com.music.musicflame.ui.screens

import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.music.musicflame.AlbumArtShapeType
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.LocalCustomCoverDesign
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.Song
import com.music.musicflame.ui.components.clipShapeFor
import com.music.musicflame.ui.components.coverAlphaFor
import kotlinx.coroutines.delay
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.pager.PagerState
import androidx.activity.compose.ManagedActivityResultLauncher
import com.music.musicflame.ui.components.EqualizerLevelsState
import com.music.musicflame.data.ProStatusHolder

@Stable
internal class PlayerCoverStyle(
    val useCustomCover: Boolean,
    val artClipShape: androidx.compose.ui.graphics.Shape,
    val artAlpha: Float
)

@Composable
internal fun rememberPlayerCoverStyle(): PlayerCoverStyle {
    val isRounded = LocalUseRoundCorners.current
    val artRadius = if (isRounded) 24.dp else 0.dp

    // Si el usuario eligió "Diseño personalizado" (Ajustes > Apariencia > Forma de la carátula),
    // la carátula grande del reproductor expandido usa la MISMA figura y transparencia que
    // AlbumArt() en las listas y que los widgets. Con cualquier otra forma queda como siempre.
    val coverShapeType = LocalAlbumArtShape.current
    val coverDesign = LocalCustomCoverDesign.current
    val useCustomCover = coverShapeType == AlbumArtShapeType.CUSTOM && coverDesign != null
    val artClipShape: androidx.compose.ui.graphics.Shape = remember(useCustomCover, coverDesign, artRadius) {
        if (useCustomCover) clipShapeFor(AlbumArtShapeType.CUSTOM, artRadius, coverDesign)
        else RoundedCornerShape(artRadius)
    }
    val artAlpha = coverAlphaFor(coverShapeType, coverDesign)
    return PlayerCoverStyle(useCustomCover, artClipShape, artAlpha)
}


    // --- FONDO PROPIO DEL REPRODUCTOR (Ajustes > Apariencia > "Fondo del reproductor") ---
    // Independiente del fondo global (backgroundImageUri / playerGifUri / bgBrightness).
    // Se lee UNA sola vez al abrir el reproductor (remember): no cambia al cambiar de canción.
    // Si la carga falla en runtime, fullBgFailed lo apaga y todo vuelve a verse como "Sin fondo".
@Composable
internal fun rememberFullPlayerBgConfig(context: Context) =
    remember { try { com.music.musicflame.data.SettingsRepository(context).loadFullPlayerBg() } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e); null } }


@Stable
internal class VisualizerPermissionState(
    val hasPermissionState: MutableState<Boolean>,
    val showDialogState: MutableState<Boolean>,
    val recordAudioLauncher: ManagedActivityResultLauncher<String, Boolean>
)

@Composable
internal fun rememberVisualizerPermissionState(context: Context): VisualizerPermissionState {
    // --- PERMISO DEL VISUALIZADOR (RECORD_AUDIO) ---
    // Se pide AQUÍ, contextual, solo la primera vez que el usuario abre esta pantalla,
    // y con un diálogo propio explicando el porqué ANTES del diálogo del sistema. Así no
    // se ve como una app rara pidiendo micrófono al abrir sin explicación.
    //
    // hasRecordAudioPermission es un State (no un simple Boolean calculado una vez): así,
    // en cuanto el usuario acepta el permiso, el visualizador reacciona AL TOQUE, sin
    // necesitar salir de esta pantalla y volver a entrar.
    val hasRecordAudioPermissionState = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRecordAudioPermission by hasRecordAudioPermissionState
    val showVisualizerPermissionDialogState = remember { mutableStateOf(false) }
    var showVisualizerPermissionDialog by showVisualizerPermissionDialogState
    val recordAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasRecordAudioPermission = isGranted
    }

    LaunchedEffect(Unit) {
        val prefs = com.music.musicflame.data.SettingsStore.get(context)
        val alreadyAsked = prefs.getBoolean("visualizer_permission_asked", false)

        if (!hasRecordAudioPermission && !alreadyAsked) {
            showVisualizerPermissionDialog = true
        }
    }
    return VisualizerPermissionState(hasRecordAudioPermissionState, showVisualizerPermissionDialogState, recordAudioLauncher)
}

@Composable
internal fun VisualizerPermissionDialog(context: Context, permissionState: VisualizerPermissionState) {
    var showVisualizerPermissionDialog by permissionState.showDialogState
    val recordAudioLauncher = permissionState.recordAudioLauncher
    if (showVisualizerPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showVisualizerPermissionDialog = false },
            title = { Text(stringResource(R.string.fp_viz_title)) },
            text = {
                Text(
                    stringResource(R.string.fp_viz_msg)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showVisualizerPermissionDialog = false
                    com.music.musicflame.data.SettingsStore.get(context)
                        .edit().putBoolean("visualizer_permission_asked", true).apply()
                    recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text(stringResource(R.string.fp_allow)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showVisualizerPermissionDialog = false
                    com.music.musicflame.data.SettingsStore.get(context)
                        .edit().putBoolean("visualizer_permission_asked", true).apply()
                }) { Text(stringResource(R.string.fp_not_now)) }
            }
        )
    }
}

@Stable
internal class PlayerPagerState(
    val effectiveSongList: List<Song>,
    val pagerState: PagerState
)

@Composable
internal fun rememberPlayerPagerState(
    song: Song,
    songList: List<Song>,
    playerManager: MusicPlayerManager
): PlayerPagerState {
    // DEFENSA: si songList todavía no llegó (o no contiene la canción actual, por ejemplo
    // justo al reabrir la app mientras se restaura la librería en segundo plano), usamos una
    // lista mínima con solo la canción actual. Así el pager SIEMPRE tiene al menos 1 página
    // válida: nunca queda con pageCount=0 (carátula invisible) ni desincronizado al saltar
    // de canción (lo que provocaba el cierre de la app).
    val effectiveSongList = remember(song, songList) { if (songList.contains(song)) songList else listOf(song) }

    val initialIndex = effectiveSongList.indexOf(song).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { effectiveSongList.size })

    LaunchedEffect(song, effectiveSongList) {
        val targetIndex = effectiveSongList.indexOf(song)
        if (targetIndex in effectiveSongList.indices && pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex, animationSpec = tween(400))
        }
    }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress) {
            val targetSong = effectiveSongList.getOrNull(pagerState.currentPage)
            if (targetSong != null && targetSong.id != song.id) {
                playerManager.playSongKeepingContext(targetSong, effectiveSongList)
            }
        }
    }
    return PlayerPagerState(effectiveSongList, pagerState)
}

@Composable
internal fun rememberPlayerPositionState(
    song: Song,
    isPlaying: Boolean,
    playerManager: MusicPlayerManager,
    isDraggingState: MutableState<Boolean>
): MutableLongState {
    // OPTIMIZACIÓN DE RENDIMIENTO: antes esto era "var currentPositionMs by remember {...}",
    // que se LEÍA directamente acá abajo (en la barra de progreso y en LyricsView). Cada
    // lectura de un state directamente en el cuerpo de FullScreenPlayer suscribe a TODO ese
    // scope de recomposición a los cambios de esa variable — y como se actualiza cada 500ms
    // mientras suena música, toda la pantalla (carátula, pager, gestos, botones) se estaba
    // recomponiendo 2 veces por segundo solo para mover la barra de progreso.
    // Ahora guardamos el OBJETO State (currentPositionMsState) sin leer su .longValue acá.
    // Ese objeto se pasa tal cual (por referencia) a PlaybackSeekBar y a LyricsWithLivePosition
    // más abajo, que son composables chicos y separados: son ELLOS los que leen .longValue,
    // así que son los ÚNICOS que se recomponen cada tick, no FullScreenPlayer entero.
    val currentPositionMsState = remember { mutableLongStateOf(0L) }
    val isDragging by isDraggingState

    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(isPlaying, isDragging, song, lifecycle) {
        if (!isDragging) {
            currentPositionMsState.longValue = playerManager.currentPosition
        }
        // Solo consulta la posición mientras la pantalla se ve.
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (isPlaying && !isDragging) {
                currentPositionMsState.longValue = playerManager.currentPosition
                delay(500)
            }
        }
    }
    return currentPositionMsState
}

@Stable
internal class PlayerDisplaySettings(
    val lyricsSpeed: Float,
    val lyricsAnimType: String,
    val lyricsColorMode: String,
    val lyricsCustomColorHex: String,
    val momentsColorMode: String,
    val momentsCustomColorHex: String
)

@Composable
internal fun rememberPlayerDisplaySettings(
    settingsRepo: com.music.musicflame.data.SettingsRepository
): PlayerDisplaySettings {
    // Color de las franjas de Momentos (Ajustes > Apariencia > Color de momentos).
    val momentsColorMode = remember { settingsRepo.getMomentsColorMode() }
    val momentsCustomColorHex = remember { settingsRepo.getMomentsCustomColorHex() }
    // Blinda el RENDERIZADO (no solo los selectores de Ajustes): si el valor
    // guardado es una opción de pago y el usuario no está desbloqueado (p.ej.
    // quedó guardado de cuando el flag de pruebas dejaba elegir cualquier
    // cosa), se ignora y se usa el default gratis, en vez de seguir
    // mostrando la personalización sin haber pagado.
    // Reactivo (ver ProStatusHolder): antes quedaba "congelado" con el valor
    // que tenía cuando se abría el reproductor a pantalla completa, así que
    // comprar o iniciar sesión con la cuenta dueña no se reflejaba acá hasta
    // reiniciar la app. Ahora se lee del estado global compartido.
    //
    // CAMBIO DE ARQUITECTURA (venta por ítem separado): ya no hay un
    // isProUnlocked único; se consulta unlockedIds (Set<String>) por ítem.
    val unlockedIds = com.music.musicflame.data.ProStatusHolder.unlockedIds
    val lyricsSpeed = remember { settingsRepo.getLyricsSpeed() }
    val lyricsAnimType = remember { settingsRepo.getLyricsAnimationType() }
    // remember(unlockedIds): se recalcula solo cuando cambia el desbloqueo
    // (no en cada tick de posición), pero ya no queda pegado al valor viejo.
    // El color puesto en el editor de la paleta (modo Personalizado) manda sobre el modo de Apariencia
    val isDark = androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() < 0.5f
    val paletteLyricsColor = remember(unlockedIds, isDark) {
        settingsRepo.getLyricsPaletteColor(isDark)?.takeIf { unlockedIds.contains("lyrics_custom") }
    }
    val lyricsColorMode = if (paletteLyricsColor != null) "Personalizado" else remember(unlockedIds) {
        val saved = settingsRepo.getLyricsTextColorMode()
        val locked = (saved == "Personalizado" && !unlockedIds.contains("lyrics_custom")) ||
                (saved == com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW && !unlockedIds.contains("lyrics_rainbow"))
        if (locked) "Adaptativo" else saved
    }
    // Hex del color personalizado (catálogo, punto 2). Antes se pasaba "" a
    // resolveLyricsTextColor y por eso "Personalizado" nunca pintaba nada
    // distinto de negro (fallback de parseCustomTextColor ante texto vacío).
    val savedLyricsHex = remember { settingsRepo.getLyricsCustomColorHex() }
    val lyricsCustomColorHex = paletteLyricsColor?.let { com.music.musicflame.ui.palette.formatColorHex(it) } ?: savedLyricsHex
    // NOTA DE RENDIMIENTO (lag del Arcoíris, ver LEEME): antes acá se llamaba
    // resolveLyricsTextColor(...) directo, y el Color resultante (que cambia
    // ~18 veces por segundo cuando el modo es Arcoiris) quedaba guardado en
    // una variable de ESTE cuerpo de función. Como FullScreenPlayer es una
    // sola función/scope de recomposición gigante, cada tick del Arcoíris
    // recomponía TODA la pantalla (carátula, controles, cola, gestos, todo),
    // no solo la letra. Se sacó de acá: ahora lyricsColorMode/lyricsCustomColorHex
    // (que NO cambian tick a tick) se pasan tal cual a LyricsWithLivePosition,
    // que resuelve el color Arcoíris DENTRO de su propio scope chico (mismo
    // truco que ya se usaba ahí para positionState). Ver esa función al final
    // del archivo.
    return PlayerDisplaySettings(
        lyricsSpeed, lyricsAnimType, lyricsColorMode, lyricsCustomColorHex,
        momentsColorMode, momentsCustomColorHex
    )
}

@Stable
internal class PlayerEqualizerSettings(
    val barCount: Int,
    val style: com.music.musicflame.ui.components.EqualizerStyle,
    val colorMode: String,
    val customColorHex: String,
    val adaptiveColor: Color,
    val isMirroredStyle: Boolean,
    val mirroredSpectrum: EqualizerLevelsState?
)

@Composable
internal fun rememberPlayerEqualizerSettings(
    settingsRepo: com.music.musicflame.data.SettingsRepository,
    effectiveHasBg: Boolean,
    playerManager: MusicPlayerManager,
    isPlaying: Boolean,
    hasRecordAudioPermission: Boolean
): PlayerEqualizerSettings {
    val unlockedIds = com.music.musicflame.data.ProStatusHolder.unlockedIds
    // Cantidad de barras del ecualizador gráfico, configurable en Ajustes > Apariencia
    // (6 mínimo, 32 estándar, 64 máximo). Antes se armaba la vista pero nunca se le
    // pasaba este valor a AudioVisualizerBars más abajo, así que siempre quedaba en
    // el default interno del componente sin importar lo que eligieras en el slider.
    val equalizerBarCount = remember { settingsRepo.getEqualizerBarCount() }
    // Estilo visual del ecualizador (barras clásicas, espejado, ondas, círculo
    // pulsante, partículas, barras finas o VU meter retro), configurable en
    // Ajustes > Apariencia > "Estilo de ecualizador gráfico".
    val equalizerStyle = remember(unlockedIds) {
        val saved = settingsRepo.getEqualizerStyle()
        val catalogId = saved.catalogId // null = BARS, siempre gratis
        if (catalogId != null && !unlockedIds.contains(catalogId)) {
            com.music.musicflame.ui.components.EqualizerStyle.BARS
        } else saved
    }

    // Color de las barras del visualizador. Por defecto ("Adaptativo") sigue
    // igual que antes: blanco o negro según lo que haya detrás de las barras:
    //  - Con imagen/gif de fondo: siempre se pone un overlay oscuro semitransparente
    //    (ver bgColor más abajo), así que blanco es lo que mejor contrasta ahí.
    //  - Sin imagen/gif: se mira el color de fondo real que está usando el tema
    //    (blanco/claro -> barras negras, oscuro -> barras blancas), usando su
    //    luminancia en vez de asumir "modo claro = tema claro" (por AMOLED, Material You, etc).
    // Con "Personalizado" (Ajustes > Apariencia > "Color del ecualizador") se
    // usa el color elegido por el usuario en vez de esta lógica adaptativa.
    // Los 3 modos (Adaptativo/Personalizado/Arcoíris) son de pago para este
    // selector en particular, así que sin desbloquear cae siempre a "" (que
    // resolveEqualizerColor no reconoce y por lo tanto usa adaptiveColor,
    // el comportamiento de siempre).
    val equalizerColorMode = remember(unlockedIds) {
        val saved = settingsRepo.getEqualizerColorMode()
        val requiredId = when (saved) {
            // "Adaptativo" es gratis (igual que en texto/Now Playing).
            "Personalizado" -> "eq_color_custom"
            com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW -> "eq_color_rainbow"
            else -> null
        }
        if (requiredId != null && !unlockedIds.contains(requiredId)) "" else saved
    }
    val equalizerCustomColorHex = remember { settingsRepo.getEqualizerCustomColorHex() }
    val equalizerAdaptiveColor = if (effectiveHasBg) {
        Color.White
    } else {
        if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color.Black else Color.White
    }
    // NOTA DE RENDIMIENTO (mismo motivo que lyricsTextColor arriba): antes acá
    // se resolvía el Color del ecualizador una sola vez, y como cambia ~18
    // veces por segundo en modo Arcoíris, forzaba recomponer TODO
    // FullScreenPlayer en cada tick (el bug real detrás del lag reportado).
    // Ahora cada punto donde se dibuja el ecualizador (más abajo) resuelve su
    // propio color adentro de EqualizerRainbowColor (definida al final del
    // archivo), un scope de recomposición chico y aislado — igual que
    // LyricsWithLivePosition. equalizerColorMode/equalizerCustomColorHex/
    // equalizerAdaptiveColor no cambian tick a tick, así que pasarlos tal
    // cual no le cuesta nada a esta función.

    // --- ESPECTRO COMPARTIDO PARA EL DOBLE ESPEJADO ---
    // Solo se calcula cuando el estilo elegido es MIRRORED_BARS. Se hoistea acá
    // (en vez de dejar que cada canvas llame a GraphicEqualizer por su cuenta)
    // porque el doble espejado necesita DOS canvases en DOS posiciones reales
    // de la pantalla (fila de abajo a nivel de los botones, fila de arriba
    // pegada al borde real de arriba, fuera del Box con safeScreenPadding —
    // ver más abajo). Si cada fila creara su propio android.media.audiofx.Visualizer
    // para el mismo audioSessionId, se duplicaría la captura FFT en cada frame
    // sin necesidad; con un solo EqualizerLevelsState compartido, ambas filas
    // dibujan a partir de los mismos niveles ya calculados una sola vez.
    val isMirroredStyle = equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.MIRRORED_BARS ||
        equalizerStyle == com.music.musicflame.ui.components.EqualizerStyle.MIRRORED_WAVE
    val mirroredEqualizerSpectrum = if (isMirroredStyle) {
        com.music.musicflame.ui.components.rememberAudioSpectrum(
            audioSessionId = playerManager.audioSessionId.value,
            isPlaying = isPlaying,
            hasRecordAudioPermission = hasRecordAudioPermission,
            barCount = equalizerBarCount
        )
    } else null
    return PlayerEqualizerSettings(
        equalizerBarCount, equalizerStyle, equalizerColorMode, equalizerCustomColorHex,
        equalizerAdaptiveColor, isMirroredStyle, mirroredEqualizerSpectrum
    )
}
