package com.music.musicflame.ui.components

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
        fun fmt(s: Float): String {
            val t = s.toInt().coerceAtLeast(0)
            return "%d:%02d".format(t / 60, t % 60)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (isPlaying) youtubePlayerRef?.pause() else youtubePlayerRef?.play() }) {
                Icon(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(fmt(if (seeking) sliderPos else currentSec), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
            Slider(
                value = (if (seeking) sliderPos else currentSec).coerceIn(0f, maxOf(durationSec, 1f)),
                onValueChange = { seeking = true; sliderPos = it },
                onValueChangeFinished = {
                    youtubePlayerRef?.seekTo(sliderPos)
                    currentSec = sliderPos
                    seeking = false
                },
                valueRange = 0f..maxOf(durationSec, 1f),
                enabled = durationSec > 0f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Text(fmt(durationSec), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
        }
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