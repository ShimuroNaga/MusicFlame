package com.music.musicflame.wrapped

import com.music.musicflame.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.flow.first
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.music.musicflame.data.MusicPlayerManager
import com.music.musicflame.data.OrbitaRepository
import com.music.musicflame.data.SettingsRepository
import com.music.musicflame.ui.components.GraphicEqualizer
import com.music.musicflame.ui.components.resolveEqualizerColor
import java.text.NumberFormat

private const val AUTO_ADVANCE_MS = 8_000
private val Flame: Color @Composable get() = wAccent
private val CardBg: Color @Composable get() = wText.copy(alpha = 0.07f)
private val CardBorder: BorderStroke @Composable get() = BorderStroke(1.dp, wText.copy(alpha = 0.12f))

/**
 * Wrapped como pantalla Compose dentro de MainActivity (NO como Activity aparte): MusicPlayerManager
 * se crea por Activity y cada instancia cuenta reproducciones, así que una segunda duplicaría los plays.
 * Reutilizar el playerManager de MainActivity también da el audioSessionId REAL para el ecualizador.
 */
@Composable
fun WrappedScreen(
    playerManager: MusicPlayerManager,
    vm: WrappedViewModel,
    onClose: () -> Unit
) {
    val ui by vm.state.collectAsState()
    val data = ui.data
    val pager = rememberPagerState(pageCount = { 4 })

    // Al abrir: suena la #1 con el reproductor real de la app (así el Visualizer y el eq usan su sesión).
    LaunchedEffect(data?.top5?.firstOrNull()?.song?.id) {
        val top = data?.top5?.firstOrNull()?.song ?: return@LaunchedEffect
        if (playerManager.currentSong.value?.id != top.id) {
            playerManager.playSong(top, data.top20.map { it.song })
        }
    }

    // Auto-avance estilo Shorts/Stories: la línea de abajo se llena y al terminar pasa sola a la siguiente.
    val progress = remember { Animatable(0f) }
    // Esperar a que el pager se estabilice (ni scroll manual ni programático en curso) antes de
    // considerar que "llegamos" a una nueva página y arrancar el temporizador.
    val settledPage = remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        snapshotFlow { pager.currentPage to pager.isScrollInProgress }
            .collect { (page, scrolling) ->
                if (!scrolling) settledPage.value = page
            }
    }
    LaunchedEffect(settledPage.value, data != null) {
        if (data == null) return@LaunchedEffect
        val pageAtStart = settledPage.value
        progress.snapTo(0f)
        progress.animateTo(1f, tween(AUTO_ADVANCE_MS, easing = LinearEasing))
        // Solo avanzar si el usuario no cambió la página manualmente durante los 8s
        if (settledPage.value == pageAtStart && pageAtStart < pager.pageCount - 1) {
            pager.animateScrollToPage(pageAtStart + 1)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (data == null) return@Box
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            ExportablePage("MusicFlame_Wrapped_${data.year}_${page + 1}") {
                when (page) {
                    0 -> WrappedSummaryPage(data, playerManager)
                    1 -> WrappedTop5Page(data)
                    2 -> WrappedTop20Page(data)
                    else -> WrappedArtistsPage(data)
                }
            }
        }
        WrappedSwipeHint(page = pager.currentPage, lastPage = pager.pageCount - 1, modifier = Modifier.align(Alignment.CenterEnd))
        WrappedProgressLine(progress, Modifier.align(Alignment.BottomCenter))
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
            Text("✕", color = wText, fontSize = 20.sp)
        }
    }
}

@Composable
private fun WrappedSummaryPage(data: WrappedData, playerManager: MusicPlayerManager) {
    val context = LocalContext.current
    val defaultName = stringResource(R.string.wr_default_name)
    val checkpointLabel = data.checkpoint?.let { stringResource(it.labelRes) }
    val lifetimeLabel = stringResource(R.string.wr_lifetime)
    val name = remember(defaultName) { OrbitaRepository.currentAuthorName(context)
        .ifBlank { com.music.musicflame.together.TogetherManager.currentName(context) }
        .ifBlank { defaultName } }
    val initials = remember(name) {
        name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "M" }
    }
    val fmt = remember { NumberFormat.getIntegerInstance() }

    WrappedBlobBackground(wrappedPalette(0)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Barra superior: avatar con iniciales + saludo
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WrappedAvatar(initials)
                Column {
                    Text(stringResource(R.string.wr_greeting, name), color = wText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        (checkpointLabel?.let { "$it · " } ?: "") + data.year +
                                if (data.isLifetimeFallback) " · $lifetimeLabel" else "",
                        color = wText.copy(alpha = 0.6f), fontSize = 12.sp
                    )
                }
            }

            NowPlayingExpandableCard(playerManager)

            // Stats
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(stringResource(R.string.wr_stat_minutes), fmt.format(data.totalMinutes), Modifier.weight(1f))
                    StatCard(stringResource(R.string.wr_stat_unique_songs), fmt.format(data.uniqueSongs), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(stringResource(R.string.wr_stat_artists), fmt.format(data.uniqueArtists), Modifier.weight(1f))
                    StatCard(stringResource(R.string.wr_stat_plays), fmt.format(data.totalPlays), Modifier.weight(1f))
                }
            }

            Spacer(Modifier.weight(1f))
            Box(Modifier.height(34.dp), contentAlignment = Alignment.CenterStart) {
                Text("MusicFlame · ${data.year}", color = Flame, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = CardBg, border = CardBorder) {
        Column(Modifier.padding(16.dp)) {
            Text(value, color = wText, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text(label, color = wText.copy(alpha = 0.65f), fontSize = 13.sp)
        }
    }
}

/** Card "Sonando ahora": al tocarla baja y muestra el ecualizador EN VIVO con el estilo/color del usuario. */
@Composable
private fun NowPlayingExpandableCard(playerManager: MusicPlayerManager) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    var expanded by remember { mutableStateOf(true) }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }

    val song = playerManager.currentSong.value
    // Mismo estilo, color y cantidad de barras que configuró el usuario en Ajustes > Apariencia.
    val style = remember { settings.getEqualizerStyle() }
    val barCount = remember { settings.getEqualizerBarCount() }
    val color = resolveEqualizerColor(settings.getEqualizerColorMode(), settings.getEqualizerCustomColorHex(), Flame)

    Surface(
        Modifier.fillMaxWidth().animateContentSize().clickable { expanded = !expanded },
        shape = RoundedCornerShape(20.dp), color = CardBg, border = CardBorder
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.wr_now_playing), color = Flame, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(song?.title ?: "—", color = wText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(song?.artist ?: "", color = wText.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1)
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                if (hasPermission) {
                    GraphicEqualizer(
                        style = style,
                        audioSessionId = playerManager.audioSessionId.value,
                        isPlaying = playerManager.isPlayingState.value,
                        hasRecordAudioPermission = true,
                        color = color,
                        barCount = barCount,
                        modifier = Modifier.fillMaxWidth().height(130.dp)
                    )
                } else {
                    TextButton(onClick = { launcher.launch(Manifest.permission.RECORD_AUDIO) }) {
                        Text(stringResource(R.string.wr_enable_visualizer), color = Flame)
                    }
                }
            }
        }
    }
}

/** Avatar: foto de Google > icono de En compañía > blobatar > iniciales. */
@Composable
private fun WrappedAvatar(initials: String) {
    val context = LocalContext.current
    val googlePhoto = remember {
        com.google.android.gms.auth.api.signin.GoogleSignIn
            .getLastSignedInAccount(context.applicationContext)?.photoUrl?.toString()
    }
    Box(Modifier.size(44.dp).clip(CircleShape).background(Flame.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
        if (!googlePhoto.isNullOrEmpty()) {
            SubcomposeAsyncImage(
                model = googlePhoto,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { AvatarFallback(initials) },
                error = { AvatarFallback(initials) }
            )
        } else {
            AvatarFallback(initials)
        }
    }
}

@Composable
private fun AvatarFallback(initials: String) {
    val context = LocalContext.current
    val togetherImage = remember {
        com.music.musicflame.together.TogetherAvatar
            .decode(com.music.musicflame.together.TogetherAvatar.load(context))?.asImageBitmap()
    }
    val togetherName = remember { com.music.musicflame.together.TogetherManager.currentName(context) }
    when {
        togetherImage != null -> Image(togetherImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        togetherName.isNotBlank() -> com.music.musicflame.ui.blobatar.Blobatar(
            name = togetherName.trim(), modifier = Modifier.fillMaxSize()
        )
        else -> Text(initials, color = wText, fontWeight = FontWeight.Bold)
    }
}

/** Flechita que se mueve hacia la derecha: indica que se desliza (no sale en el PNG, está fuera de ExportablePage). */
@Composable
private fun WrappedSwipeHint(page: Int, lastPage: Int, modifier: Modifier = Modifier) {
    if (page >= lastPage) return
    com.music.musicflame.data.TrackAnimation("Pista de Wrapped: hint")
    val nudge by rememberInfiniteTransition(label = "hint").animateFloat(
        initialValue = 0f, targetValue = 10f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "hintNudge"
    )
    Column(
        modifier.padding(end = 6.dp).graphicsLayer { translationX = nudge * density },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (page == 0) Text(stringResource(R.string.wr_swipe_hint), color = wText.copy(alpha = 0.7f), fontSize = 11.sp)
        Text("›", color = wText.copy(alpha = 0.8f), fontSize = 40.sp)
    }
}

/** Línea de progreso al fondo, debajo del botón Guardar y del logo. Se dibuja en la fase draw (sin recomponer). */
@Composable
private fun WrappedProgressLine(progress: Animatable<Float, *>, modifier: Modifier = Modifier) {
    val track = wText.copy(alpha = 0.15f)
    val fill = wAccent
    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 6.dp).height(3.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRect(track)
                drawRect(fill, size = Size(size.width * progress.value, size.height))
            }
    )
}