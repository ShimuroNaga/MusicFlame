package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import com.music.musicflame.R
import com.music.musicflame.data.Song
import com.music.musicflame.data.ArtworkCacheRepository
import com.music.musicflame.data.ArtworkSource
import android.net.Uri
import com.music.musicflame.ui.components.embeddedArtUriFor
import com.music.musicflame.ui.components.SharedAlbumArtImageLoader
import androidx.compose.foundation.pager.PagerState

/** Pager de carátulas + título/artista de cada página (vista normal). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.PlayerCoverPager(
    pagerState: PagerState,
    effectiveSongList: List<Song>,
    coverStyle: PlayerCoverStyle,
    effectiveHasBg: Boolean,
    adaptiveContentColor: Color,
    // --- Opciones para los estilos nuevos del reproductor (con los valores por defecto queda IGUAL que siempre) ---
    // Lado fijo de la carátula (si es null: 85% del ancho, cuadrada).
    coverSize: Dp? = null,
    // false = solo la carátula; el título/artista los dibuja el estilo.
    showTitleArtist: Boolean = true,
    // true = la carátula llena todo el espacio del pager (FULL_COVER).
    coverFill: Boolean = false,
    // Forma distinta a la elegida en Ajustes (FULL_COVER usa rectángulo sin bordes).
    shapeOverride: Shape? = null
) {
    val context = LocalContext.current
    val artAlpha = coverStyle.artAlpha
    val artClipShape = shapeOverride ?: coverStyle.artClipShape
    val useCustomCover = coverStyle.useCustomCover
    HorizontalPager(
        state = pagerState,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        verticalAlignment = Alignment.CenterVertically
    ) { page ->
        val pageSong = effectiveSongList.getOrNull(page)
        if (pageSong != null) {

            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val alphaAnimation by animateFloatAsState(
                targetValue = (1f - kotlin.math.abs(pageOffset)).coerceIn(0f, 1f),
                animationSpec = tween(200), label = "AlphaAnim"
            )
            val scaleAnimation by animateFloatAsState(
                targetValue = (1f - (kotlin.math.abs(pageOffset) * 0.15f)).coerceIn(0.85f, 1f),
                animationSpec = tween(200), label = "ScaleAnim"
            )

            Column(
                modifier = Modifier
                    .then(if (coverFill) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .graphicsLayer {
                        alpha = alphaAnimation
                        scaleX = scaleAnimation
                        scaleY = scaleAnimation
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .then(
                            when {
                                coverFill -> Modifier.fillMaxSize()
                                coverSize != null -> Modifier.size(coverSize)
                                else -> Modifier.fillMaxWidth(0.85f).aspectRatio(1f)
                            }
                        )
                        .alpha(artAlpha)
                        .shadow(
                            // Una carátula transparente no lleva sombra (se vería el
                            // contorno detrás de la imagen). Tampoco con diseño
                            // personalizado: la sombra de una figura cóncava (engrane,
                            // estrella, flor...) la calcula el hilo de render y, sin
                            // imagen de fondo, era el único caso donde se dibujaba.
                            elevation = if (effectiveHasBg || artAlpha < 1f || useCustomCover || coverFill) 0.dp else 16.dp,
                            shape = artClipShape,
                            ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        )
                        .clip(artClipShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    // ANTES: acá se cargaba pageSong.albumArtUri directo con Coil.
                    // Eso es la Uri "de fábrica" por ÁLBUM (no por canción); cuando
                    // varias canciones se agrupan en el mismo álbum, Android les
                    // asigna el mismo ALBUM_ID y esa Uri devuelve UN SOLO bitmap
                    // "representante" para todas ellas (la carga no falla, solo trae
                    // la imagen equivocada) -> se veía la misma carátula repetida
                    // para las N canciones del álbum en vez de la real de cada una.
                    // AHORA: replicamos la misma resolución con fallback que ya usa
                    // el componente compartido AlbumArt() (carátula personalizada
                    // primero si existe, si no la embebida real de ESE archivo
                    // puntual, y solo como último recurso la Uri genérica del álbum).
                    var useEmbeddedFallback by remember(pageSong.id) { mutableStateOf(false) }
                    var useAlbumUriFallback by remember(pageSong.id) { mutableStateOf(false) }
                    // Igual que en AlbumArt.kt: si el ÚLTIMO escalón de fallback también
                    // falla, forzamos el modelo a null para caer siempre al ícono, en vez
                    // de depender de que el `when` no repita la misma rama fallida.
                    var exhaustedAllFallbacks by remember(pageSong.id) { mutableStateOf(false) }
                    // FIX glitch de la nota: una sola nota de tamaño fijo, siempre presente
                    // detrás de la imagen; solo se oculta cuando hay carátula real.
                    var realArtLoaded by remember(pageSong.id) { mutableStateOf(false) }

                    val effectiveArtModel: Any? = when {
                        exhaustedAllFallbacks -> null
                        pageSong.hasCustomCover && pageSong.albumArtUri != null && !useEmbeddedFallback -> pageSong.albumArtUri
                        pageSong.path.isNotEmpty() -> embeddedArtUriFor(pageSong.path)
                        !pageSong.hasCustomCover && pageSong.albumArtUri != null -> pageSong.albumArtUri
                        else -> null
                    }

                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(80.dp),
                        tint = adaptiveContentColor.copy(alpha = if (realArtLoaded) 0f else 0.3f)
                    )

                    if (effectiveArtModel != null) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(effectiveArtModel)
                                .crossfade(false)
                                .allowHardware(false)
                                .listener(
                                    // FIX: este pager encuentra la carátula embebida real de
                                    // cada canción por su cuenta, pero antes nunca avisaba al
                                    // caché persistente que usa AlbumArt() en las listas
                                    // (ArtworkCacheRepository). Si ese caché había quedado con
                                    // NONE guardado por un intento fallido anterior (ej. la
                                    // primera vez que MediaStore escaneó el archivo, antes de
                                    // que estuviera del todo accesible), la lista se quedaba
                                    // mostrando el ícono genérico para siempre aunque acá sí
                                    // se viera la carátula real — porque nada corregía ese
                                    // NONE viejo. Ahora, cada vez que este pager resuelve una
                                    // carátula (con éxito o agotando los intentos), lo guarda
                                    // en el mismo caché que usan las listas, así se autocorrige.
                                    onSuccess = { _, _ ->
                                        realArtLoaded = true
                                        if (pageSong.path.isNotEmpty()) {
                                            val source = if (effectiveArtModel is Uri && effectiveArtModel.scheme == "musicflame-embedded") {
                                                ArtworkSource.EMBEDDED
                                            } else {
                                                ArtworkSource.ALBUM_URI
                                            }
                                            ArtworkCacheRepository(context).set(pageSong.path, source)
                                        }
                                    },
                                    onError = { _, _ ->
                                        realArtLoaded = false
                                        when {
                                            pageSong.hasCustomCover && !useEmbeddedFallback -> useEmbeddedFallback = true
                                            pageSong.path.isEmpty() && !useAlbumUriFallback -> useAlbumUriFallback = true
                                            else -> {
                                                exhaustedAllFallbacks = true
                                                if (!pageSong.hasCustomCover && pageSong.path.isNotEmpty()) {
                                                    ArtworkCacheRepository(context).set(pageSong.path, ArtworkSource.NONE)
                                                }
                                            }
                                        }
                                    }
                                )
                                .build(),
                            imageLoader = SharedAlbumArtImageLoader.get(context),
                            contentDescription = stringResource(R.string.fp_cover),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (painter.state is coil.compose.AsyncImagePainter.State.Success) {
                                SubcomposeAsyncImageContent()
                            }
                        }
                    }
                }

                if (showTitleArtist) {
                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    text = pageSong.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = adaptiveContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Marquee hacia la derecha (velocity negativa invierte
                    // el sentido por defecto, que es hacia la izquierda).
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .basicMarquee(velocity = (-30).dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = pageSong.artist,
                    fontSize = 18.sp,
                    color = adaptiveContentColor.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                }
            }
        }
    }
}
