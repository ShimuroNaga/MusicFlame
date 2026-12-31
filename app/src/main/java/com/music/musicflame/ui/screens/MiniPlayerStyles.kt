package com.music.musicflame.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.AlbumArtShapeType
import com.music.musicflame.LocalAlbumArtShape
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R
import com.music.musicflame.data.Song
import com.music.musicflame.ui.components.AlbumArt
import com.music.musicflame.ui.theme.LocalAppTextColor

/**
 * Estilos del mini reproductor (Ajustes > Apariencia > Estilo del mini reproductor).
 *  - CLASSIC: el mini player de siempre (slider + tiempos arriba, título/artista y 4 botones).
 *  - CAPSULE: carátula redonda y anillo de progreso alrededor del play.
 *  - COVER_LINE: carátula + controles; progreso como línea fina abajo.
 *  - COVER_BACKGROUND: solo la carátula difuminada (blur) llena la tarjeta, sin tinte de color.
 *  - COMPACT: una sola fila baja; progreso como línea arriba.
 *  - VINYL: un disco que gira y asoma por la izquierda; solo el círculo central toma la forma elegida.
 *  - MUSICFLAME (se muestra como "Zarpa"): esquinas cortadas, marcas de garra y flama en el progreso.
 *
 * En A, B, C y D la carátula usa la forma que el usuario eligió en Ajustes (LocalAlbumArtShape).
 */
enum class MiniPlayerStyle {
    CLASSIC, CAPSULE, COVER_LINE, COVER_BACKGROUND, COMPACT, VINYL, MUSICFLAME;

    companion object {
        fun fromName(name: String?): MiniPlayerStyle = values().firstOrNull { it.name == name } ?: CLASSIC
    }
}

/** Estado compartido (Ajustes lo escribe, MainBottomBar lo lee) para que el cambio se vea al instante. */
object MiniPlayerStyleHolder {
    private var holder: androidx.compose.runtime.MutableState<MiniPlayerStyle>? = null

    fun state(repo: com.music.musicflame.data.SettingsRepository): androidx.compose.runtime.MutableState<MiniPlayerStyle> {
        val current = holder
        if (current != null) return current
        return androidx.compose.runtime.mutableStateOf(repo.getMiniPlayerStyle()).also { holder = it }
    }
}

/** Datos y acciones comunes de todos los estilos nuevos. El progreso se lee SOLO dentro del dibujo. */
internal class MiniPlayerActions(
    val song: Song?,
    val isPlaying: Boolean,
    val progress: State<Float>,
    val onPlayPause: () -> Unit,
    val onSkipNext: () -> Unit,
    val onSkipPrevious: () -> Unit,
    val cycleIconRes: Int,
    val cycleActive: Boolean,
    val onCycle: () -> Unit,
    val onSeekStart: () -> Unit,
    val onSeekChange: (Float) -> Unit,
    val onSeekEnd: () -> Unit,
    val positionText: () -> String = { "" }
)

@Composable
internal fun MiniPlayerStyled(
    style: MiniPlayerStyle,
    actions: MiniPlayerActions,
    hasBackgroundImage: Boolean,
    gestureModifier: Modifier
) {
    when (style) {
        MiniPlayerStyle.CAPSULE -> CapsuleStyle(actions, hasBackgroundImage, gestureModifier)
        MiniPlayerStyle.COVER_LINE -> CoverLineStyle(actions, hasBackgroundImage, gestureModifier)
        MiniPlayerStyle.COVER_BACKGROUND -> CoverBackgroundStyle(actions, gestureModifier)
        MiniPlayerStyle.COMPACT -> CompactStyle(actions, hasBackgroundImage, gestureModifier)
        MiniPlayerStyle.VINYL -> VinylStyle(actions, hasBackgroundImage, gestureModifier)
        MiniPlayerStyle.MUSICFLAME -> ZarpaStyle(actions, hasBackgroundImage, gestureModifier)
        MiniPlayerStyle.CLASSIC -> Unit
    }
}

// ───────────────────────── piezas compartidas ─────────────────────────

@Composable
private fun surfaceColor(hasBackgroundImage: Boolean): Color =
    if (hasBackgroundImage) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.70f)
    else MaterialTheme.colorScheme.surfaceContainer

/** Carátula con la forma elegida por el usuario. */
@Composable
private fun MiniCover(song: Song?, size: Dp, shape: AlbumArtShapeType = LocalAlbumArtShape.current) {
    AlbumArt(
        albumArtUri = song?.albumArtUri,
        size = size,
        cornerRadius = 10.dp,
        shape = shape,
        filePath = song?.path,
        isCustomCover = song?.hasCustomCover ?: false
    )
}

@Composable
private fun MiniSongInfo(
    song: Song?,
    modifier: Modifier = Modifier,
    titleColor: Color = LocalAppTextColor.current,
    artistColor: Color = LocalAppTextColor.current.copy(alpha = 0.7f),
    inline: Boolean = false,
    uppercase: Boolean = false
) {
    val title = song?.title ?: stringResource(R.string.mp_no_playback)
    val artist = song?.artist ?: stringResource(R.string.mp_select_song)
    AnimatedContent(
        targetState = title to artist,
        transitionSpec = {
            slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(400)) + fadeIn() togetherWith
                    slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(400)) + fadeOut()
        },
        modifier = modifier,
        label = "mini_info"
    ) { (rawTitle, a) ->
        val t = if (uppercase) rawTitle.uppercase() else rawTitle
        if (inline) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = t, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = titleColor,
                    modifier = Modifier.weight(1f, fill = false).basicMarquee()
                )
                Text(
                    text = " · $a", fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = artistColor
                )
            }
        } else {
            Column {
                Text(
                    text = t, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = titleColor,
                    modifier = Modifier.basicMarquee()
                )
                Text(
                    text = a, fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = artistColor
                )
            }
        }
    }
}

@Composable
private fun SkipButton(next: Boolean, enabled: Boolean, onClick: () -> Unit, tint: Color, size: Dp = 40.dp) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(size)) {
        Icon(
            imageVector = if (next) Icons.Filled.SkipNext else Icons.Filled.SkipPrevious,
            contentDescription = stringResource(if (next) R.string.fp_next else R.string.fp_previous),
            tint = tint
        )
    }
}

/** Botón de modo de ciclo (repetir / aleatorio). Resaltado cuando hay un modo activo. */
@Composable
private fun CycleButton(a: MiniPlayerActions, inactiveTint: Color, activeTint: Color = MaterialTheme.colorScheme.primary, size: Dp = 36.dp) {
    IconButton(onClick = a.onCycle, enabled = a.song != null, modifier = Modifier.size(size)) {
        Icon(
            painter = androidx.compose.ui.res.painterResource(id = com.music.musicflame.ui.icons.styledRes(androidx.compose.ui.platform.LocalContext.current, a.cycleIconRes)),
            contentDescription = stringResource(R.string.mp_play_mode),
            tint = if (a.cycleActive) activeTint else inactiveTint
        )
    }
}

/**
 * Línea de progreso interactiva: toque para saltar, arrastre para buscar. El área táctil es
 * más alta que la línea. Lee el progreso solo al dibujar, así no recompone el mini player.
 */
@Composable
private fun SeekLine(
    a: MiniPlayerActions,
    atTop: Boolean,
    thickness: Dp = 3.dp,
    touchHeight: Dp = 18.dp,
    modifier: Modifier = Modifier,
    // Dibujo propio del progreso (recibe la fracción 0..1); null = línea recta de siempre
    customDraw: (DrawScope.(Float) -> Unit)? = null
) {
    val current by rememberUpdatedState(a)
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    val active = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { off ->
                    if (current.song != null) {
                        current.onSeekStart()
                        current.onSeekChange(off.x / widthPx)
                        current.onSeekEnd()
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { off ->
                        if (current.song != null) {
                            dragging = true
                            current.onSeekStart()
                            current.onSeekChange(off.x / widthPx)
                        }
                    },
                    onDragEnd = { if (dragging) { dragging = false; current.onSeekEnd() } },
                    onDragCancel = { if (dragging) { dragging = false; current.onSeekEnd() } },
                    onHorizontalDrag = { change, _ ->
                        if (dragging) {
                            change.consume()
                            current.onSeekChange(change.position.x / widthPx)
                        }
                    }
                )
            }
            .drawBehind {
                if (customDraw != null) {
                    customDraw(current.progress.value.coerceIn(0f, 1f))
                    return@drawBehind
                }
                val t = thickness.toPx()
                val y = if (atTop) 0f else size.height - t
                val w = size.width * current.progress.value.coerceIn(0f, 1f)
                drawRect(track, topLeft = Offset(0f, y), size = Size(size.width, t))
                drawRect(active, topLeft = Offset(0f, y), size = Size(w, t))
                if (dragging) {
                    drawCircle(active, radius = 7.dp.toPx(), center = Offset(w, y + t / 2f))
                }
            }
    )
}

@Composable
private fun PlayPauseIcon(isPlaying: Boolean, tint: Color, size: Dp = 26.dp) {
    Icon(
        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        contentDescription = stringResource(if (isPlaying) R.string.fp_pause else R.string.fp_play),
        tint = tint,
        modifier = Modifier.size(size)
    )
}

/** Línea fina de progreso. Lee el estado dentro de drawBehind: no recompone el mini player. */
@Composable
private fun ProgressLine(progress: State<Float>, modifier: Modifier = Modifier, height: Dp = 3.dp) {
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    val active = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                drawRect(track)
                drawRect(active, size = Size(size.width * progress.value.coerceIn(0f, 1f), size.height))
            }
    )
}

@Composable
private fun styledCornerRadius(): Dp = if (LocalUseRoundCorners.current) 24.dp else 0.dp

// ───────────────────────── A · Cápsula ─────────────────────────

@Composable
private fun CapsuleStyle(a: MiniPlayerActions, hasBg: Boolean, gestures: Modifier) {
    val container = surfaceColor(hasBg)
    val shape = if (LocalUseRoundCorners.current) RoundedCornerShape(50) else RoundedCornerShape(0.dp)
    val ringActive = MaterialTheme.colorScheme.primary
    val ringTrack = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    val hasSong = a.song != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(shape)
            .background(container)
            .then(gestures)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MiniCover(a.song, 56.dp)
        MiniSongInfo(a.song, modifier = Modifier.weight(1f).padding(start = 12.dp, end = 4.dp))
        CycleButton(a, MaterialTheme.colorScheme.onSurfaceVariant, size = 32.dp)
        SkipButton(false, hasSong, a.onSkipPrevious, MaterialTheme.colorScheme.onSurface, 36.dp)
        Box(
            modifier = Modifier
                .size(48.dp)
                .drawBehind {
                    val stroke = 3.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(ringTrack, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(
                        ringActive, -90f, 360f * a.progress.value.coerceIn(0f, 1f), false,
                        Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            IconButton(onClick = a.onPlayPause, enabled = hasSong, modifier = Modifier.size(40.dp)) {
                PlayPauseIcon(a.isPlaying, MaterialTheme.colorScheme.onSurface)
            }
        }
        SkipButton(true, hasSong, a.onSkipNext, MaterialTheme.colorScheme.onSurface, 36.dp)
    }
}

// ───────────────────────── B · Carátula y línea ─────────────────────────

@Composable
private fun CoverLineStyle(a: MiniPlayerActions, hasBg: Boolean, gestures: Modifier) {
    val container = surfaceColor(hasBg)
    val shape = RoundedCornerShape(styledCornerRadius())
    val hasSong = a.song != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(shape)
            .background(container)
            .then(gestures)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniCover(a.song, 64.dp)
            MiniSongInfo(a.song, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            CycleButton(a, MaterialTheme.colorScheme.onSurfaceVariant, size = 32.dp)
            SkipButton(false, hasSong, a.onSkipPrevious, MaterialTheme.colorScheme.onSurface, 36.dp)
            IconButton(
                onClick = a.onPlayPause,
                enabled = hasSong,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            ) {
                PlayPauseIcon(a.isPlaying, MaterialTheme.colorScheme.onPrimary)
            }
            SkipButton(true, hasSong, a.onSkipNext, MaterialTheme.colorScheme.onSurface)
        }
        SeekLine(a, atTop = false, touchHeight = 12.dp)
    }
}

// ───────────────────────── C · Fondo de carátula ─────────────────────────

@Composable
private fun CoverBackgroundStyle(a: MiniPlayerActions, gestures: Modifier) {
    val shape = RoundedCornerShape(styledCornerRadius())
    val hasSong = a.song != null
    // Los colores no salen del tema: el fondo es SOLO la carátula con blur, así que el texto y
    // los íconos van en blanco sobre un velo negro neutro (sin tinte azul/Material You).
    val fg = Color.White
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(shape)
            .background(Color(0xFF1B1B1F))
            .then(gestures)
    ) {
        val coverWidth = maxWidth
        Box(modifier = Modifier.matchParentSize().clipToBounds()) {
            // La carátula se pide cuadrada y del ancho de la tarjeta; la tarjeta solo muestra
            // la franja central, ya difuminada (minSdk 31, el blur real siempre existe).
            Box(modifier = Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.wrapContentSize(Alignment.Center, unbounded = true).blur(28.dp)) {
                    AlbumArt(
                        albumArtUri = a.song?.albumArtUri,
                        size = coverWidth,
                        shape = AlbumArtShapeType.SQUARE,
                        cornerRadius = 0.dp,
                        filePath = a.song?.path,
                        isCustomCover = a.song?.hasCustomCover ?: false
                    )
                }
            }
            // Velo negro neutro (no de color) para que el texto siempre se lea.
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f)))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniCover(a.song, 72.dp)
            MiniSongInfo(
                a.song,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                titleColor = fg,
                artistColor = fg.copy(alpha = 0.75f)
            )
            CycleButton(a, fg.copy(alpha = 0.7f), activeTint = fg, size = 32.dp)
            SkipButton(false, hasSong, a.onSkipPrevious, fg, 36.dp)
            IconButton(
                onClick = a.onPlayPause,
                enabled = hasSong,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f))
            ) {
                PlayPauseIcon(a.isPlaying, Color(0xFF1B1B1F))
            }
            SkipButton(true, hasSong, a.onSkipNext, fg)
        }
    }
}

// ───────────────────────── D · Compacto ─────────────────────────

@Composable
private fun CompactStyle(a: MiniPlayerActions, hasBg: Boolean, gestures: Modifier) {
    val container = surfaceColor(hasBg)
    val shape = RoundedCornerShape(if (LocalUseRoundCorners.current) 16.dp else 0.dp)
    val hasSong = a.song != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(shape)
            .background(container)
            .then(gestures)
    ) {
        SeekLine(a, atTop = true, thickness = 2.dp, touchHeight = 8.dp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniCover(a.song, 40.dp)
            MiniSongInfo(a.song, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), inline = true)
            CycleButton(a, MaterialTheme.colorScheme.onSurfaceVariant, size = 32.dp)
            SkipButton(false, hasSong, a.onSkipPrevious, MaterialTheme.colorScheme.onSurface, 34.dp)
            IconButton(onClick = a.onPlayPause, enabled = hasSong, modifier = Modifier.size(40.dp)) {
                PlayPauseIcon(a.isPlaying, MaterialTheme.colorScheme.onSurface)
            }
            SkipButton(true, hasSong, a.onSkipNext, MaterialTheme.colorScheme.onSurface, 34.dp)
        }
    }
}

// ───────────────────────── E · Vinilo ─────────────────────────

@Composable
private fun VinylStyle(a: MiniPlayerActions, hasBg: Boolean, gestures: Modifier) {
    val container = surfaceColor(hasBg)
    val shape = RoundedCornerShape(styledCornerRadius())
    val hasSong = a.song != null
    val userShape = LocalAlbumArtShape.current
    // El disco siempre es un círculo; solo el centro toma la forma elegida (si es vinilo, círculo).
    val centerShape = if (userShape == AlbumArtShapeType.VINYL) AlbumArtShapeType.CIRCLE else userShape

    val rotation = remember { Animatable(0f) }
    LaunchedEffect(a.isPlaying) {
        if (a.isPlaying) {
            while (true) {
                com.music.musicflame.data.AnimationTracker.tick("Mini player")
                rotation.animateTo(rotation.value + 360f, tween(8000, easing = LinearEasing))
                rotation.snapTo(rotation.value % 360f)
            }
        }
    }

    // La caja es más alta que la tarjeta para que el disco asome por arriba y por la izquierda
    // sin que nada lo recorte.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(92.dp)
            .then(gestures)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(68.dp)
                .clip(shape)
                .background(container)
                .padding(start = 96.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniSongInfo(a.song, modifier = Modifier.weight(1f).padding(end = 8.dp))
            CycleButton(a, MaterialTheme.colorScheme.onSurfaceVariant, size = 32.dp)
            SkipButton(false, hasSong, a.onSkipPrevious, MaterialTheme.colorScheme.onSurface, 36.dp)
            IconButton(
                onClick = a.onPlayPause,
                enabled = hasSong,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            ) {
                PlayPauseIcon(a.isPlaying, MaterialTheme.colorScheme.onPrimary)
            }
            SkipButton(true, hasSong, a.onSkipNext, MaterialTheme.colorScheme.onSurface)
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 8.dp)
                .size(84.dp)
                .graphicsLayer { rotationZ = rotation.value }
                .clip(CircleShape)
                .background(Color(0xFF1B1B1F))
                .drawBehind {
                    val r = size.minDimension / 2f
                    listOf(0.55f, 0.7f, 0.85f, 0.97f).forEach { f ->
                        drawCircle(Color.White.copy(alpha = 0.07f), radius = r * f, style = Stroke(r * 0.02f))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            MiniCover(a.song, 52.dp, centerShape)
        }
    }
}

// ───────────────────────── Zarpa ─────────────────────────

/** Rectángulo con la esquina superior derecha y la inferior izquierda cortadas en diagonal. */
private class ZarpaShape(private val cut: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(size.minDimension / 2f)
        return Outline.Generic(Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width - c, 0f)
            lineTo(size.width, c)
            lineTo(size.width, size.height)
            lineTo(c, size.height)
            lineTo(0f, size.height - c)
            close()
        })
    }
}

/** Flama de tres capas. (x, baseY) es el centro de su base; [unit] es un píxel del boceto. */
private fun DrawScope.zarpaFlame(x: Float, baseY: Float, unit: Float, outer: Color) {
    fun layer(color: Color, vararg v: Float) {
        val path = Path()
        path.moveTo(x, baseY)
        var i = 0
        while (i < v.size) {
            path.cubicTo(
                x + v[i] * unit, baseY + v[i + 1] * unit,
                x + v[i + 2] * unit, baseY + v[i + 3] * unit,
                x + v[i + 4] * unit, baseY + v[i + 5] * unit
            )
            i += 6
        }
        path.close()
        drawPath(path, color)
    }
    val mid = lerp(outer, Color(0xFFFF9A2B), 0.65f)
    val core = lerp(outer, Color(0xFFFFE08A), 0.85f)
    layer(
        outer,
        -7f, 0f, -11f, -5f, -10f, -11f, -9f, -16f, -5f, -18f, -4f, -23f,
        -3f, -20f, -2f, -19f, -1f, -18f, -1f, -23f, 2f, -28f, 6f, -31f,
        5f, -25f, 11f, -20f, 11f, -12f, 11f, -5f, 7f, 0f, 0f, 0f
    )
    layer(
        mid,
        -5f, 0f, -7f, -4f, -6f, -8f, -5f, -12f, -1f, -13f, 0f, -19f,
        3f, -14f, 7f, -12f, 7f, -7f, 7f, -3f, 4f, 0f, 0f, 0f
    )
    layer(
        core,
        -3f, 0f, -4f, -2f, -3f, -5f, -2f, -7f, 0f, -8f, 1f, -11f,
        2f, -8f, 4f, -7f, 4f, -4f, 4f, -2f, 2f, 0f, 0f, 0f
    )
}

@Composable
private fun ZarpaStyle(a: MiniPlayerActions, hasBg: Boolean, gestures: Modifier) {
    val hasSong = a.song != null
    val current by rememberUpdatedState(a)
    val time by remember { androidx.compose.runtime.derivedStateOf { current.positionText() } }
    val textColor = LocalAppTextColor.current
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(ZarpaShape(24.dp))
            .background(surfaceColor(hasBg))
            .drawBehind {
                // Tres marcas de garra tenues en el lado derecho
                listOf(60.dp, 42.dp, 24.dp).forEach { fromEnd ->
                    val x = size.width - fromEnd.toPx()
                    drawLine(
                        primary.copy(alpha = 0.16f),
                        Offset(x, 0f), Offset(x - size.height * 0.34f, size.height),
                        strokeWidth = 4.dp.toPx()
                    )
                }
            }
            .then(gestures)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.clip(ZarpaShape(12.dp))) {
                MiniCover(a.song, 58.dp, AlbumArtShapeType.SQUARE)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                MiniSongInfo(a.song, uppercase = true)
                if (hasSong) Text(time, fontSize = 10.sp, color = textColor.copy(alpha = 0.6f))
            }
            SkipButton(false, hasSong, a.onSkipPrevious, onSurface, 40.dp)
            IconButton(
                onClick = a.onPlayPause,
                enabled = hasSong,
                modifier = Modifier.size(48.dp).clip(ZarpaShape(10.dp)).background(primary)
            ) {
                PlayPauseIcon(a.isPlaying, MaterialTheme.colorScheme.onPrimary)
            }
            SkipButton(true, hasSong, a.onSkipNext, onSurface, 40.dp)
        }
        SeekLine(
            a,
            atTop = false,
            touchHeight = 30.dp,
            modifier = Modifier.padding(start = 28.dp, end = 16.dp)
        ) { fraction ->
            val y = size.height - 8.dp.toPx()
            val x = size.width * fraction
            val stroke = 4.dp.toPx()
            drawLine(track, Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
            if (hasSong) {
                drawLine(primary, Offset(0f, y), Offset(x, y), stroke, StrokeCap.Round)
                val unit = 0.8.dp.toPx()
                zarpaFlame(x, y + 6.dp.toPx(), unit, primary)
                drawCircle(primary, 1.6.dp.toPx(), Offset(x - 12.dp.toPx(), y - 10.dp.toPx()))
                drawCircle(primary.copy(alpha = 0.7f), 1.dp.toPx(), Offset(x - 18.dp.toPx(), y - 6.dp.toPx()))
            }
        }
    }
}
