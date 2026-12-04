package com.music.musicflame.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.music.musicflame.data.FullPlayerBgConfig

// --- FONDO PROPIO DEL REPRODUCTOR: capas (imagen/GIF + brillo + scrim) ---
// Composable aparte con parámetros estables (config inmutable + lambda recordada): al
// cambiar de canción o recomponer el reproductor, Compose se salta esta capa por completo.
@Composable
internal fun FullPlayerCustomBackground(
    config: com.music.musicflame.data.FullPlayerBgConfig,
    onLoadFailed: () -> Unit,
    // Modo "Blur": radio del difuminado de la imagen (0.dp = sin blur, como el modo Clásico).
    blurRadius: androidx.compose.ui.unit.Dp = 0.dp
) {
    val context = LocalContext.current
    // El ImageRequest solo depende de la Uri: NO se reconstruye al cambiar de canción.
    val request = remember(config.uri) {
        ImageRequest.Builder(context)
            .data(config.uri)
            .decoderFactory(
                if (android.os.Build.VERSION.SDK_INT >= 28) coil.decode.ImageDecoderDecoder.Factory()
                else coil.decode.GifDecoder.Factory()
            )
            .build()
    }
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier = if (blurRadius > 0.dp) {
                Modifier.fillMaxSize().blur(blurRadius)
            } else Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onError = { onLoadFailed() }
        )
        FullPlayerBgBrightnessLayer(brightness = config.brightness)
        // Scrim negro suave fijo para no perder legibilidad (igual que el fondo global).
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.2f)))
    }
}

// La lectura del brillo vive aislada en este composable chico, así que si el valor llegara
// a cambiar solo se recompone esta capa y no el reproductor completo.
// Misma convención que el brillo global: 0f = sin cambio, negativo = capa negra con
// alpha abs(valor), positivo = capa blanca con alpha = valor.
@Composable
internal fun FullPlayerBgBrightnessLayer(brightness: Float) {
    if (brightness != 0f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (brightness < 0f) Color.Black.copy(alpha = kotlin.math.abs(brightness).coerceIn(0f, 1f))
                    else Color.White.copy(alpha = brightness.coerceIn(0f, 1f))
                )
        )
    }
}
