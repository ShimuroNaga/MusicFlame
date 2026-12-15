package com.music.musicflame.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.data.Song
import com.music.musicflame.data.Moment

// ---------------------------------------------------------------------------------
// OPTIMIZACIÓN DE RENDIMIENTO (barra de progreso a pantalla completa)
// ---------------------------------------------------------------------------------
// Los dos composables de acá abajo existen SOLO para aislar la lectura del tick de
// posición (currentPositionMsState, que cambia cada 500ms mientras suena música) en
// el scope de recomposición más chico posible. Reciben el OBJETO State<Long> (no un
// Long ya leído) y son ELLOS los que hacen ".longValue" — así, cuando la posición
// cambia, Compose solo vuelve a ejecutar a estos dos composables chicos, no toda la
// rama de FullScreenPlayer (carátula, pager, gestos, botones) que los rodea. Antes
// currentPositionMs se leía directo ahí arriba, y esa lectura hacía que toda esa
// rama se recompusiera 2 veces por segundo.

/** Barra de progreso + textos de tiempo transcurrido/total, para la vista normal (no letras). */
@Composable
internal fun PlaybackSeekBar(
    positionState: State<Long>,
    totalDuration: Long,
    adaptiveContentColor: Color,
    onDragStart: () -> Unit,
    onDragChange: (Long) -> Unit,
    onDragEnd: (Long) -> Unit,
    moments: List<Moment> = emptyList(),
    momentsColorMode: String = "Adaptativo",
    momentsCustomColorHex: String = "#FFC107",
    // --- Opciones para los estilos nuevos (con los valores por defecto queda IGUAL que siempre) ---
    showTimes: Boolean = true,
    // Barra fina dibujada a mano (mismos callbacks que el Slider).
    thin: Boolean = false,
    // El tiempo de la derecha muestra "-restante" en vez del total.
    remainingMode: Boolean = false,
    accentColor: Color? = null
) {
    val currentPositionMs = positionState.value

    // FIX: si ni el MediaController ni el Song tienen una duración válida todavía
    // (típicamente justo tras reconectar/saltar de canción, antes de que ExoPlayer
    // termine de preparar el nuevo MediaItem), totalDuration puede ser 0. Dividir
    // entre 0 en floats da NaN, y coerceIn NO limpia el NaN (cualquier comparación
    // con NaN da false, así que pasa de largo). Ese NaN llegaba al Slider, que
    // truena al intentar redondearlo para accesibilidad ("Cannot round NaN value").
    val progress = if (totalDuration > 0) {
        (currentPositionMs.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (thin) {
            ThinSeekTrack(
                progress = progress,
                totalDuration = totalDuration,
                positionState = positionState,
                activeColor = accentColor ?: MaterialTheme.colorScheme.primary,
                moments = moments,
                markerColor = if (moments.isNotEmpty()) {
                    com.music.musicflame.ui.components.resolveEqualizerColor(
                        momentsColorMode, momentsCustomColorHex, MaterialTheme.colorScheme.tertiary
                    )
                } else Color.Transparent,
                onDragStart = onDragStart,
                onDragChange = onDragChange,
                onDragEnd = onDragEnd
            )
        } else Box(modifier = Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
            Slider(
                value = progress,
                onValueChange = { newValue ->
                    onDragStart()
                    onDragChange((newValue * totalDuration).toLong())
                },
                onValueChangeFinished = {
                    onDragEnd(positionState.value)
                },
                // Material You: los 3 colores salen de MaterialTheme.colorScheme.primary, que en
                // Android 12+ ya se genera dinámicamente desde el fondo de pantalla del sistema
                // (ver Theme.kt: dynamicLightColorScheme / dynamicDarkColorScheme). Antes el thumb
                // y el track inactivo usaban el color de texto elegido en Ajustes, fijo y sin
                // relación con la paleta dinámica.
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                ),
                modifier = Modifier.fillMaxWidth().height(24.dp)
            )

            // Franjas de los Momentos sobre la pista. El Canvas no captura toques, así que el
            // Slider sigue funcionando igual. El Slider de M3 deja ~10dp (mitad del thumb) a cada lado.
            if (moments.isNotEmpty() && totalDuration > 0) {
                // Se resuelve ACÁ (composable chico) para que, en modo Arcoíris, solo la barra se
                // recomponga en cada tick de color y no todo el reproductor.
                val markerColor = com.music.musicflame.ui.components.resolveEqualizerColor(
                    momentsColorMode, momentsCustomColorHex, MaterialTheme.colorScheme.tertiary
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val inset = 10.dp.toPx()
                    val trackWidth = size.width - inset * 2
                    val barHeight = 8.dp.toPx()
                    moments.forEach { m ->
                        val x0 = inset + trackWidth * (m.startMs.toFloat() / totalDuration).coerceIn(0f, 1f)
                        val x1 = inset + trackWidth * (m.endMs.toFloat() / totalDuration).coerceIn(0f, 1f)
                        drawRoundRect(
                            color = markerColor.copy(alpha = 0.85f),
                            topLeft = Offset(x0, (size.height - barHeight) / 2f),
                            size = Size((x1 - x0).coerceAtLeast(4.dp.toPx()), barHeight),
                            cornerRadius = CornerRadius(barHeight / 2f)
                        )
                    }
                }
            }
        }

        if (showTimes) Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(currentPositionMs),
                fontSize = 12.sp,
                color = adaptiveContentColor.copy(alpha = 0.6f),
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (remainingMode) "-" + formatDuration((totalDuration - currentPositionMs).coerceAtLeast(0L)) else formatDuration(totalDuration),
                fontSize = 12.sp,
                color = adaptiveContentColor.copy(alpha = 0.6f),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** Variante fina de la barra: pista de 3dp + punto, con tap y arrastre; llama a los mismos callbacks que el Slider. */
@Composable
private fun ThinSeekTrack(
    progress: Float,
    totalDuration: Long,
    positionState: State<Long>,
    activeColor: Color,
    moments: List<Moment>,
    markerColor: Color,
    onDragStart: () -> Unit,
    onDragChange: (Long) -> Unit,
    onDragEnd: (Long) -> Unit
) {
    val currentStart by rememberUpdatedState(onDragStart)
    val currentChange by rememberUpdatedState(onDragChange)
    val currentEnd by rememberUpdatedState(onDragEnd)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(totalDuration) {
                detectTapGestures { offset ->
                    if (totalDuration > 0 && size.width > 0) {
                        val pos = ((offset.x / size.width).coerceIn(0f, 1f) * totalDuration).toLong()
                        currentStart(); currentChange(pos); currentEnd(pos)
                    }
                }
            }
            .pointerInput(totalDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (totalDuration > 0 && size.width > 0) {
                            currentStart()
                            currentChange(((offset.x / size.width).coerceIn(0f, 1f) * totalDuration).toLong())
                        }
                    },
                    onDragEnd = { currentEnd(positionState.value) },
                    onDragCancel = { currentEnd(positionState.value) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (totalDuration > 0 && size.width > 0) {
                            currentChange(((change.position.x / size.width).coerceIn(0f, 1f) * totalDuration).toLong())
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackH = 3.dp.toPx()
            val thumbR = 5.dp.toPx()
            drawRoundRect(
                color = activeColor.copy(alpha = 0.24f),
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH / 2f)
            )
            val w = size.width * progress
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(w.coerceAtLeast(0f), trackH),
                cornerRadius = CornerRadius(trackH / 2f)
            )
            if (moments.isNotEmpty() && totalDuration > 0) {
                val barHeight = 6.dp.toPx()
                moments.forEach { m ->
                    val x0 = size.width * (m.startMs.toFloat() / totalDuration).coerceIn(0f, 1f)
                    val x1 = size.width * (m.endMs.toFloat() / totalDuration).coerceIn(0f, 1f)
                    drawRoundRect(
                        color = markerColor.copy(alpha = 0.85f),
                        topLeft = Offset(x0, cy - barHeight / 2f),
                        size = Size((x1 - x0).coerceAtLeast(4.dp.toPx()), barHeight),
                        cornerRadius = CornerRadius(barHeight / 2f)
                    )
                }
            }
            drawCircle(activeColor, radius = thumbR, center = Offset(w.coerceIn(thumbR, size.width - thumbR), cy))
        }
    }
}

/**
 * Wrapper que solo existe para leer positionState.value acá adentro (ver comentario
 * arriba) antes de pasárselo a LyricsView.
 *
 * CAMBIO (fix de lag del Arcoíris): antes recibía `textColor: Color` ya resuelto
 * desde FullScreenPlayer. Ahora recibe el modo/hex crudos (que no cambian tick a
 * tick) y resuelve el color ACÁ ADENTRO con resolveLyricsTextColor — mismo motivo
 * que positionState: así, cuando el modo es Arcoíris y el color cambia ~18 veces
 * por segundo, SOLO este wrapper chico (y por lo tanto LyricsView) se recompone,
 * en vez de FullScreenPlayer completo.
 */
@Composable
internal fun LyricsWithLivePosition(
    positionState: State<Long>,
    song: Song,
    lyrics: com.music.musicflame.data.ParsedLyrics,
    speed: Float,
    animationType: String,
    textColorMode: String,
    textColorCustomHex: String,
    isLoading: Boolean,
    searchFailed: Boolean,
    onSearchOnline: () -> Unit,
    onInsertManual: (String) -> Unit,
    onSearchYoutube: () -> Unit,
    onDeleteLyrics: () -> Unit,
    onResearch: () -> Unit = {},
    isResearching: Boolean = false,
    isPlaying: Boolean = true,
    livePositionMs: (() -> Long)? = null,
    modifier: Modifier = Modifier
) {
    val textColor = com.music.musicflame.ui.components.resolveLyricsTextColor(textColorMode, textColorCustomHex)
    com.music.musicflame.ui.components.LyricsView(
        song = song,
        positionMs = positionState.value,
        lyrics = lyrics,
        speed = speed,
        animationType = animationType,
        textColor = textColor,
        isLoading = isLoading,
        searchFailed = searchFailed,
        onSearchOnline = onSearchOnline,
        onInsertManual = onInsertManual,
        onSearchYoutube = onSearchYoutube,
        onDeleteLyrics = onDeleteLyrics,
        onResearch = onResearch,
        isResearching = isResearching,
        isPlaying = isPlaying,
        livePositionMs = livePositionMs,
        modifier = modifier
    )
}

/**
 * Aísla el color animado de Arcoíris del ecualizador para que SOLO este bloque
 * chico se recomponga en cada tick de la animación (~18 veces por segundo),
 * en vez de FullScreenPlayer completo.
 *
 * Antes, resolveEqualizerColor() se llamaba UNA vez arriba en el cuerpo de
 * FullScreenPlayer y el Color resultante se reusaba como variable local en 5
 * puntos distintos de esa misma función. Un Color plano guardado así no tiene
 * forma de "actualizarse" sin que Compose vuelva a correr TODA la función
 * donde vive esa variable — por eso cada tick del Arcoíris recomponía la
 * pantalla completa (carátula, letra, controles, cola, gestos, todo), y ESA
 * era la causa real del lag reportado con el Arcoíris.
 *
 * La solución: en vez de una variable local, este composable resuelve el
 * color DENTRO de su propio scope de recomposición (como ya se hacía con
 * LyricsWithLivePosition para positionState) y se lo pasa al canvas/ecualizador
 * real a través de `content`, que Compose compone como una rama aparte. Así,
 * cuando el modo NO es Arcoíris, esto no cuesta nada extra (resolveEqualizerColor
 * ni siquiera arranca una animación); y cuando SÍ lo es, el tick solo
 * recompone este bloque puntual.
 */
@Composable
internal fun EqualizerRainbowColor(
    mode: String,
    customHex: String,
    adaptiveColor: Color,
    alpha: Float,
    content: @Composable (Color) -> Unit
) {
    val color = com.music.musicflame.ui.components.resolveEqualizerColor(mode, customHex, adaptiveColor)
    content(color.copy(alpha = alpha))
}
