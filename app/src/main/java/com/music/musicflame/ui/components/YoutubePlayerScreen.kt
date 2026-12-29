package com.music.musicflame.ui.components

import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.FilledIconButton
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.res.stringResource
import com.music.musicflame.R

private fun findWebView(view: View): WebView? {
    if (view is WebView) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            val found = findWebView(view.getChildAt(i))
            if (found != null) return found
        }
    }
    return null
}
@Composable
/** [showSeekBar]: agrega play/pausa y una barra que se arrastra para adelantar o atrasar (la de la web es difícil de usar dentro de una pantalla con scroll). */
fun YoutubePlayerScreen(
    videoId: String,
    modifier: Modifier = Modifier,
    showSeekBar: Boolean = false,
    tint: Color = Color.Unspecified,
    /** Se llama si el reproductor incrustado no puede reproducir el video (p. ej. el dueño bloqueó la inserción). */
    onPlayerError: (() -> Unit)? = null
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    // Guardamos referencias para usarlas en LaunchedEffect y DisposableEffect
    var playerViewRef by remember { mutableStateOf<YouTubePlayerView?>(null) }
    var youtubePlayerRef by remember { mutableStateOf<YouTubePlayer?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var currentSec by remember { mutableStateOf(0f) }
    var durationSec by remember { mutableStateOf(0f) }
    var isPlaying by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf(false) }
    var sliderPos by remember { mutableStateOf(0f) }

    // 1. Este efecto reacciona cuando cambia el videoId.
    // En lugar de destruir la vista, simplemente le decimos al reproductor que cargue el nuevo video.
    LaunchedEffect(videoId) {
        playerError = null
        currentSec = 0f; durationSec = 0f
        youtubePlayerRef?.loadVideo(videoId, 0f)
    }

    Column(modifier = modifier.fillMaxWidth()) {
    Box(
        // IMPORTANTE: Le damos un tamaño definido. El aspect ratio 16:9 es el estándar de YouTube.
        // Esto evita que el WebView colapse a altura 0 y se quede negro.
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                YouTubePlayerView(ctx).apply {
                    playerViewRef = this
                    lifecycleOwner.lifecycle.addObserver(this)

                    findWebView(this)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)

                    addYouTubePlayerListener(object : AbstractYouTubePlayerListener() {
                        override fun onReady(youTubePlayer: YouTubePlayer) {
                            youtubePlayerRef = youTubePlayer
                            // Arrancamos el primer video
                            youTubePlayer.loadVideo(videoId, 0f)
                        }

                        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                            currentSec = second
                        }

                        override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                            durationSec = duration
                        }

                        override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                            isPlaying = state == PlayerConstants.PlayerState.PLAYING
                        }

                        override fun onError(
                            youTubePlayer: YouTubePlayer,
                            error: PlayerConstants.PlayerError
                        ) {
                            playerError = "videoId='$videoId' -> $error"
                            onPlayerError?.invoke()
                        }
                    })
                }
            }
        )

        // Mostrar el error EN PANTALLA
        if (playerError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = stringResource(R.string.yt_player_error, playerError ?: ""), color = Color.Red)
            }
        }
    }

    if (showSeekBar) {
        YoutubeSeekBar(
            player = youtubePlayerRef, tint = tint, currentSec = currentSec, durationSec = durationSec,
            sliderPos = sliderPos, seeking = seeking, isPlaying = isPlaying,
            onCurrentSec = { currentSec = it }, onSliderPos = { sliderPos = it }, onSeeking = { seeking = it }
        )
    }
    }

    DisposableEffect(Unit) {
        onDispose {
            playerViewRef?.let { view ->
                lifecycleOwner.lifecycle.removeObserver(view)
                view.release()
            }
            playerViewRef = null
            youtubePlayerRef = null
        }
    }
}

@Composable
private fun YoutubeSeekBar(
    player: YouTubePlayer?, tint: Color, currentSec: Float, durationSec: Float,
    sliderPos: Float, seeking: Boolean, isPlaying: Boolean,
    onCurrentSec: (Float) -> Unit, onSliderPos: (Float) -> Unit, onSeeking: (Boolean) -> Unit
) {
    val latestSliderPos by androidx.compose.runtime.rememberUpdatedState(sliderPos)
    fun fmt(s: Float): String {
        val t = s.toInt().coerceAtLeast(0)
        return "%d:%02d".format(t / 60, t % 60)
    }
    val color = tint.takeOrElse { MaterialTheme.colorScheme.onSurface }
    val total = maxOf(durationSec, 1f)
    val pos = (if (seeking) sliderPos else currentSec).coerceIn(0f, total)
    fun seek(s: Float) {
        val t = s.coerceIn(0f, total)
        player?.seekTo(t)
        onCurrentSec(t)
        onSeeking(false)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(32.dp)
                .progressSemantics(pos, 0f..total)
                .semantics { setProgress { seek(it); true } }
                .pointerInput(total) { detectTapGestures { seek(it.x / size.width * total) } }
                .pointerInput(total) {
                    detectHorizontalDragGestures(
                        onDragStart = { onSeeking(true); onSliderPos((it.x / size.width * total).coerceIn(0f, total)) },
                        onDragEnd = { seek(latestSliderPos) },
                        onDragCancel = { onSeeking(false) }
                    ) { change, _ -> onSliderPos((change.position.x / size.width * total).coerceIn(0f, total)) }
                }
        ) {
            val y = size.height / 2
            val x = size.width * pos / total
            val line = (if (seeking) 6.dp else 3.dp).toPx()
            drawLine(color.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), line, StrokeCap.Round)
            drawLine(color, Offset(0f, y), Offset(x, y), line, StrokeCap.Round)
            drawCircle(color, (if (seeking) 10.dp else 6.dp).toPx(), Offset(x, y))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt(pos), fontSize = 12.sp, color = color.copy(alpha = 0.7f))
            Text(fmt(durationSec), fontSize = 12.sp, color = color.copy(alpha = 0.7f))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            IconButton(onClick = { seek(currentSec - 10f) }) { Icon(Icons.Filled.Replay10, "-10 s", tint = color) }
            FilledIconButton(
                onClick = { if (isPlaying) player?.pause() else player?.play() },
                modifier = Modifier.size(64.dp)
            ) { Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(36.dp)) }
            IconButton(onClick = { seek(currentSec + 10f) }) { Icon(Icons.Filled.Forward10, "+10 s", tint = color) }
        }
    }
}
