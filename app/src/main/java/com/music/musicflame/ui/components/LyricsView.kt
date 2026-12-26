package com.music.musicflame.ui.components

import com.music.musicflame.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.data.LyricsParser
import com.music.musicflame.data.LyricsRepository
import com.music.musicflame.data.LyricsSource
import com.music.musicflame.data.bestLyricsText
import com.music.musicflame.data.ParsedLyrics
import com.music.musicflame.data.Song
import com.music.musicflame.ui.theme.parseCustomTextColor
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.music.musicflame.data.LocalLyricsSource
import com.music.musicflame.data.LyricWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resuelve el color de texto de la letra según lo elegido en Ajustes. */
@Composable
fun resolveLyricsTextColor(mode: String, customHex: String): Color = when (mode) {
    "Blanco" -> Color.White
    "Negro" -> Color.Black
    "Personalizado" -> parseCustomTextColor(customHex)
    com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW ->
        com.music.musicflame.ui.theme.rainbowColorAt(com.music.musicflame.ui.theme.rememberRainbowPhase().value)
    else -> MaterialTheme.colorScheme.onSurface // Adaptativo (Material You)
}

/**
 * Resuelve el color del ecualizador gráfico (punto 1 del catálogo).
 * "Personalizado" -> el hex/RGBA elegido en Ajustes > Apariencia > "Color del
 * ecualizador". "Arcoiris" -> color animado que recorre el espectro (punto 6
 * del catálogo). Cualquier otro valor (por defecto "Adaptativo") -> se
 * mantiene el comportamiento de siempre: [adaptiveColor] resuelto por quien
 * llama (blanco/negro según fondo, como ya hacía FullScreenPlayer).
 *
 * Ahora es @Composable (antes era una función común) porque el modo Arcoiris
 * necesita animar el color cuadro a cuadro con rememberRainbowPhase().
 */
@Composable
fun resolveEqualizerColor(mode: String, customHex: String, adaptiveColor: Color): Color = when (mode) {
    "Personalizado" -> parseCustomTextColor(customHex)
    com.music.musicflame.ui.theme.COLOR_MODE_RAINBOW ->
        com.music.musicflame.ui.theme.rainbowColorAt(com.music.musicflame.ui.theme.rememberRainbowPhase().value)
    else -> adaptiveColor
}

/**
 * Vista de letras sincronizadas. Hace scroll automático a la línea activa
 * según `positionMs`, resaltándola y atenuando el resto. `speed` (0.5–2.0)
 * controla la duración de la animación entre líneas: valores bajos = lenta,
 * altos = rápida.
 */
@Composable
fun LyricsView(
    song: Song?,
    positionMs: Long,
    lyrics: ParsedLyrics,
    speed: Float,
    animationType: String,
    textColor: Color,
    isLoading: Boolean,
    searchFailed: Boolean,
    onSearchOnline: () -> Unit,
    onInsertManual: (String) -> Unit,
    onSearchYoutube: () -> Unit,
    onDeleteLyrics: () -> Unit = {},
    onResearch: () -> Unit = {},
    isResearching: Boolean = false,
    isPlaying: Boolean = true,
    livePositionMs: (() -> Long)? = null,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val activeIndex = lyrics.activeIndex(positionMs)
    var showInsertDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem(index = activeIndex, scrollOffset = -200)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            isLoading -> {
                Column(
                    Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    LyricsSkeleton(color = textColor)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        stringResource(R.string.ly_searching),
                        color = textColor.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                }
            }
            lyrics.lines.isEmpty() -> {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        if (searchFailed) stringResource(R.string.ly_not_found) else stringResource(R.string.ly_none),
                        color = textColor.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    if (searchFailed) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.ly_fail_hint),
                            color = textColor.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (searchFailed) {
                            Button(onClick = onSearchOnline) {
                                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.height(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.ly_retry))
                            }
                        } else {
                            Button(onClick = onSearchOnline) {
                                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.height(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.main_search))
                            }
                        }
                        TextButton(onClick = { showInsertDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.height(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ly_insert))
                        }
                    }
                    if (searchFailed) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(onClick = onSearchYoutube) {
                            Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.height(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ly_verify_youtube))
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(R.string.ly_youtube_hint),
                            color = textColor.copy(alpha = 0.5f),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 120.dp, horizontal = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    itemsIndexed(lyrics.lines, contentType = { _, _ -> "line" }) { index, line ->
                        val isActive = index == activeIndex
                        val targetAlpha = if (!lyrics.isSynced) 1f else if (isActive) 1f else 0.35f
                        // "Rebote": la línea activa crece un poco más y con overshoot (spring).
                        val targetScale = if (lyrics.isSynced && isActive && animationType == "Rebote") 1.14f else 1f
                        // "Deslizar": la línea sube ligeramente al activarse; el resto descansa un poco más abajo.
                        val targetOffset = if (lyrics.isSynced && animationType == "Deslizar") {
                            if (isActive) 0.dp else 8.dp
                        } else 0.dp
                        val animDurationMs = (350 / speed.coerceIn(0.5f, 2f)).toInt().coerceIn(120, 700)

                        val alpha by animateFloatAsState(
                            targetValue = targetAlpha,
                            animationSpec = tween(durationMillis = animDurationMs),
                            label = "lyricAlpha"
                        )
                        val scale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = if (animationType == "Rebote") {
                                spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy)
                            } else {
                                tween(durationMillis = animDurationMs)
                            },
                            label = "lyricScale"
                        )
                        val offsetY by animateDpAsState(
                            targetValue = targetOffset,
                            animationSpec = tween(durationMillis = animDurationMs),
                            label = "lyricOffsetY"
                        )

                        val lineModifier = Modifier
                            .fillMaxWidth()
                            .offset(y = offsetY)
                            .let { m ->
                                if (animationType == "Rebote") m.scale(scale) else m
                            }
                        val lineWords = line.words
                        if (isActive && lyrics.isSynced && lineWords != null) {
                            // Letra palabra por palabra: la línea activa se va llenando palabra a palabra.
                            WordSyncedLineText(
                                words = lineWords,
                                basePositionMs = positionMs,
                                isPlaying = isPlaying,
                                livePositionMs = livePositionMs,
                                textColor = textColor,
                                modifier = lineModifier
                            )
                        } else {
                            Text(
                                text = line.text,
                                color = textColor.copy(alpha = alpha),
                                fontSize = if (isActive) 22.sp else 19.sp,
                                fontWeight = if (isActive) FontWeight.Black else FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = lineModifier
                            )
                        }
                    }
                }
            }
        }

        // Papelera: borra DEFINITIVAMENTE la letra de esta canción (y solo esta),
        // para cuando el usuario se equivocó de letra. Solo aparece si hay una
        // letra cargada (no tiene sentido "borrar" cuando ya está vacía).
        if (lyrics.lines.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Buscar de nuevo: vuelve a consultar online y solo reemplaza la letra si la
                // encontrada es mejor (p. ej. palabra por palabra). No borra nada.
                FilledTonalIconButton(
                    onClick = onResearch,
                    enabled = !isResearching
                ) {
                    if (isResearching) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.ly_research_desc))
                    }
                }
                FilledTonalIconButton(
                    onClick = { showDeleteConfirm = true },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.ly_delete_desc))
                }
            }
        }
    }

    if (showInsertDialog) {
        InsertLyricsDialog(
            initialText = "",
            onDismiss = { showInsertDialog = false },
            onConfirm = { text ->
                onInsertManual(text)
                showInsertDialog = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.ly_delete_title), fontWeight = FontWeight.Black) },
            text = { Text(stringResource(R.string.ly_delete_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteLyrics()
                }) { Text(stringResource(R.string.ly_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

/**
 * Línea activa de una letra sincronizada palabra por palabra: cada palabra pasa de tenue a color
 * pleno mientras suena. La posición que llega por parámetro solo se actualiza cada 500 ms, así que
 * mientras reproduce el reloj corre por cuadro leyendo [livePositionMs] directo del reproductor
 * (sin ese proveedor cae a la posición base, a saltos). Solo se recompone esta línea.
 */
@Composable
private fun WordSyncedLineText(
    words: List<LyricWord>,
    basePositionMs: Long,
    isPlaying: Boolean,
    livePositionMs: (() -> Long)?,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val latestBase by rememberUpdatedState(basePositionMs)
    var clockMs by remember(words) { mutableLongStateOf(basePositionMs) }

    // En pausa, el reloj solo se vuelve a leer cuando cambia la posición (p. ej. un seek).
    LaunchedEffect(words, isPlaying, livePositionMs, if (isPlaying) 0L else basePositionMs) {
        clockMs = livePositionMs?.invoke() ?: latestBase
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            com.music.musicflame.data.AnimationTracker.tick("Letras")
            withFrameNanos { }
            clockMs = livePositionMs?.invoke() ?: latestBase
        }
    }

    val pos = clockMs
    val annotated = buildAnnotatedString {
        for (w in words) {
            val a = when {
                pos >= w.endMs -> 1f
                pos <= w.startMs -> 0.4f
                else -> 0.4f + 0.6f * ((pos - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1L).toFloat())
            }
            withStyle(SpanStyle(color = textColor.copy(alpha = a))) { append(w.text) }
        }
    }
    Text(
        text = annotated,
        fontSize = 22.sp,
        fontWeight = FontWeight.Black,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsertLyricsDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    val context = LocalContext.current
    // Selector de archivos para traer un .lrc / .ttml: el texto cargado queda en el cuadro para revisarlo y guardarlo.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val loaded = LocalLyricsSource.readTextFromUri(context, uri)
            if (loaded != null) {
                text = loaded
            } else {
                Toast.makeText(context, R.string.ly_import_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ly_insert_title), fontWeight = FontWeight.Black) },
        text = {
            Column {
                Text(
                    stringResource(R.string.ly_insert_hint_words),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    placeholder = { Text(stringResource(R.string.ly_placeholder)) },
                    keyboardOptions = KeyboardOptions.Default
                )
                TextButton(onClick = { filePicker.launch("*/*") }) {
                    Text(stringResource(R.string.ly_import_file))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

/**
 * Estado y lógica de carga de letras para una canción: lee lo guardado
 * localmente y, si no hay nada guardado, busca online AUTOMÁTICAMENTE (sin
 * que el usuario tenga que tocar nada). Si la búsqueda no encuentra nada,
 * `searchFailed` queda en true para que la UI ofrezca insertar a mano o
 * buscar la canción exacta en YouTube.
 */
@Composable
fun rememberLyricsState(song: Song?, repo: LyricsRepository): LyricsState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var parsed by remember(song?.id) { mutableStateOf(ParsedLyrics.EMPTY) }
    var isLoading by remember(song?.id) { mutableStateOf(false) }
    var searchFailed by remember(song?.id) { mutableStateOf(false) }
    var isResearching by remember(song?.id) { mutableStateOf(false) }

    fun searchOnline() {
        val s = song ?: return
        isLoading = true
        searchFailed = false
        repo.clearChecked(s.id) // fuerza el reintento aunque el escaneo automático ya la haya revisado
        scope.launch {
            val result = repo.searchOnline(
                title = s.title,
                artist = s.artist,
                durationSeconds = (s.duration / 1000).toInt().takeIf { it > 0 }
            )
            val raw = result?.bestLyricsText()
            if (raw != null) {
                repo.saveLyrics(s.id, raw, LyricsSource.ONLINE)
                parsed = LyricsParser.parse(raw)
                searchFailed = false
            } else {
                // Último recurso: letra local (p. ej. texto plano embebido en el archivo).
                val local = withContext(Dispatchers.IO) { LocalLyricsSource.find(context, s) }
                if (local != null) {
                    repo.saveLyrics(s.id, local.raw, LyricsSource.LOCAL)
                    parsed = local.parsed
                    searchFailed = false
                } else {
                    repo.markChecked(s.id)
                    searchFailed = true
                }
            }
            isLoading = false
        }
    }

    // Carga lo guardado y, si no hay nada, dispara la búsqueda automática.
    LaunchedEffect(song?.id) {
        searchFailed = false
        if (song == null) {
            parsed = ParsedLyrics.EMPTY
            return@LaunchedEffect
        }
        val stored = repo.getLyrics(song.id)
        parsed = if (stored != null) LyricsParser.parse(stored.raw) else ParsedLyrics.EMPTY

        // Letra local: archivo .lrc/.ttml junto a la canción o etiquetas del propio archivo (SYLT/USLT,
        // LYRICS). Si es sincronizada y mejor que la guardada (p. ej. palabra por palabra frente a la
        // de lrclib, que es por línea), la reemplaza. Una letra insertada a mano nunca se pisa.
        val local = if (stored == null || stored.source == LyricsSource.ONLINE) {
            withContext(Dispatchers.IO) { LocalLyricsSource.find(context, song) }
        } else null
        if (local != null && local.parsed.isSynced && local.parsed.quality() > parsed.quality()) {
            repo.saveLyrics(song.id, local.raw, LyricsSource.LOCAL)
            parsed = local.parsed
            return@LaunchedEffect
        }
        if (stored != null) return@LaunchedEffect

        if (repo.isChecked(song.id)) {
            // El escaneo automático de la biblioteca ya revisó esta canción y
            // no encontró letra online; evitamos repetir la misma búsqueda sin necesidad.
            if (local != null) {
                repo.saveLyrics(song.id, local.raw, LyricsSource.LOCAL)
                parsed = local.parsed
            } else {
                searchFailed = true
            }
        } else {
            searchOnline() // auto-búsqueda: el usuario no tiene que tocar nada
        }
    }

    fun insertManual(raw: String) {
        val s = song ?: return
        repo.saveLyrics(s.id, raw, LyricsSource.MANUAL)
        parsed = LyricsParser.parse(raw)
        searchFailed = false
    }

    /**
     * Borra definitivamente la letra de la canción ACTUAL (y solo esa), pensado
     * para el botón de papelera cuando el usuario se equivocó de letra. Deja el
     * estado como si nunca se hubiera buscado, para que se pueda reintentar.
     */
    fun deleteLyrics() {
        val s = song ?: return
        repo.clearLyrics(s.id)
        parsed = ParsedLyrics.EMPTY
        searchFailed = false
    }

    /**
     * Botón "Buscar de nuevo" (arriba de la papelera): vuelve a buscar la letra online SIN
     * borrar la actual, y solo la reemplaza si lo encontrado es de mejor calidad (por ejemplo,
     * palabra por palabra frente a una letra por línea). Una letra insertada a mano nunca se pisa.
     */
    fun researchLyrics() {
        val s = song ?: return
        if (isResearching) return
        val currentQuality = parsed.quality()
        isResearching = true
        scope.launch {
            var message = R.string.ly_research_same
            try {
                if (repo.getLyrics(s.id)?.source == LyricsSource.MANUAL) {
                    message = R.string.ly_research_manual
                } else {
                    val result = repo.searchOnline(
                        title = s.title,
                        artist = s.artist,
                        durationSeconds = (s.duration / 1000).toInt().takeIf { it > 0 }
                    )
                    val raw = result?.bestLyricsText()
                    val found = raw?.let { LyricsParser.parse(it) }
                    if (raw != null && found != null && found.quality() > currentQuality) {
                        repo.saveLyrics(s.id, raw, LyricsSource.ONLINE)
                        parsed = found
                        message = R.string.ly_research_better
                    }
                }
            } catch (e: Exception) { com.music.musicflame.data.AppLog.caught(e);
                // sin conexión u otro fallo: se deja la letra actual como está
            }
            isResearching = false
            Toast.makeText(context, context.getString(message), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Se llama cuando "Verificar en YouTube" extrae automáticamente el título
     * del video que el usuario tocó. Intenta encontrar la letra guiándose por
     * ese título (con la misma cascada: lrclib -> otras plataformas), sin que
     * el usuario tenga que insertar nada a mano si sí se encuentra.
     */
    fun searchFromYoutubeTitle(extractedTitle: String) {
        val s = song ?: return
        isLoading = true
        scope.launch {
            val result = repo.searchByFreeText(extractedTitle)
            val raw = result?.bestLyricsText()
            if (raw != null) {
                repo.saveLyrics(s.id, raw, LyricsSource.ONLINE)
                parsed = LyricsParser.parse(raw)
                searchFailed = false
            } else {
                // No se pudo extraer letra ni siquiera con el título confirmado en YouTube;
                // se deja la opción de insertar a mano, sin fingir que sí se encontró algo.
                searchFailed = true
            }
            isLoading = false
        }
    }

    return LyricsState(
        lyrics = parsed,
        isLoading = isLoading,
        searchFailed = searchFailed,
        onSearchOnline = ::searchOnline,
        onInsertManual = ::insertManual,
        onDeleteLyrics = ::deleteLyrics,
        onYoutubeTitleFound = ::searchFromYoutubeTitle,
        isResearching = isResearching,
        onResearch = ::researchLyrics
    )
}

data class LyricsState(
    val lyrics: ParsedLyrics,
    val isLoading: Boolean,
    val searchFailed: Boolean,
    val onSearchOnline: () -> Unit,
    val onInsertManual: (String) -> Unit,
    val onDeleteLyrics: () -> Unit = {},
    val onYoutubeTitleFound: (String) -> Unit = {},
    val isResearching: Boolean = false,
    val onResearch: () -> Unit = {}
)
