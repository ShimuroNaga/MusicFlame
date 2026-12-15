@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R

/**
 * FULL_COVER: carátula de borde a borde en la mitad superior, título/artista y la fila principal
 * encima (sobre un scrim del tema), y un panel inferior con tiempos, formato, barra y botones.
 * FullScreenPlayer le quita el padding horizontal a este estilo para que la carátula llegue a los bordes.
 */
@Composable
internal fun PlayerStyleFullCover(p: PlayerStyleParams) {
    val rounded = LocalUseRoundCorners.current
    val formatInfo = rememberAudioFormatInfo(p.song)
    val onCover = rememberOverlayTextColor()
    val scrim = MaterialTheme.colorScheme.scrim
    val panelColor = MaterialTheme.colorScheme.surface
    val tileColor = MaterialTheme.colorScheme.surfaceVariant
    val overlap = if (rounded) 24.dp else 0.dp
    val panelShape = if (rounded) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else RectangleShape
    val tileShape = RoundedCornerShape(if (rounded) 16.dp else 4.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Mitad superior, pero dejando siempre al menos 250dp al panel (pantallas bajas).
        val coverHeight = minOf(maxHeight * 0.5f, maxHeight - 250.dp).coerceAtLeast(180.dp)

        // ── Carátula + overlays ──
        Box(modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().height(coverHeight)) {
            Column(modifier = Modifier.fillMaxSize()) {
                StyleCover(p, coverFill = true, shapeOverride = RectangleShape)
            }

            // Scrim inferior: no captura toques, así el pager sigue deslizándose por debajo.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(coverHeight * 0.65f)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, scrim.copy(alpha = 0.85f))))
            )

            // Ocultar reproductor, sobre un círculo translúcido para que se lea con cualquier carátula.
            StyleHideButton(
                p,
                tint = onCover,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = 4.dp)
                    .background(scrim.copy(alpha = 0.35f), CircleShape)
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = overlap + 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = p.song.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = onCover,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().basicMarquee(velocity = (-30).dp)
                )
                Text(
                    text = p.song.artist,
                    fontSize = 16.sp,
                    color = onCover.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                // Favorito · anterior · play/pausa circular grande · siguiente · ecualizador (5 × ≥48dp).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StyleFavoriteButton(p, tint = onCover)
                    StyleIconButton(
                        onClick = p.onSkipPrevious,
                        icon = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.fp_previous),
                        tint = onCover,
                        iconSize = 32.dp
                    )
                    StyleHalo(p, baseSize = 72.dp) {
                        Surface(
                            onClick = p.onPlayPause,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (p.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (p.isPlaying) stringResource(R.string.fp_pause) else stringResource(R.string.fp_play),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                    }
                    StyleIconButton(
                        onClick = p.onSkipNext,
                        icon = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.fp_next),
                        tint = onCover,
                        iconSize = 32.dp
                    )
                    StyleEqButton(p, tint = onCover)
                }
            }
        }

        // ── Panel inferior (claro/oscuro según el tema), montado sobre el borde de la carátula ──
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(maxHeight - coverHeight + overlap)
                .clip(panelShape)
                .background(panelColor)
                .padding(horizontal = PlayerContentHPad, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            // Tiempo actual · formato/frecuencia (no interactivo; si MediaExtractor falla, no aparece) · tiempo total.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StylePositionText(p.currentPositionMsState, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                if (formatInfo != null && formatInfo.infoText.isNotBlank()) {
                    Text(
                        text = formatInfo.infoText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }
                Text(
                    text = formatDuration(styleTotalDuration(p)),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            StyleProgress(
                p,
                showTimes = false,
                thin = true,
                bottomSpacing = 0.dp
            )

            // 4 botones cuadrados redondeados: ciclo · playlist · momentos · highlights.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tileTint = MaterialTheme.colorScheme.onSurfaceVariant
                Box(Modifier.size(56.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) {
                    StyleCycleButton(p, tint = tileTint)
                }
                Box(Modifier.size(56.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) {
                    StylePlaylistButton(p, tint = tileTint)
                }
                Box(Modifier.size(56.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) {
                    StyleMomentButton(p, tint = tileTint)
                }
                Box(Modifier.size(56.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) {
                    StyleHighlightsButton(p, tint = tileTint)
                }
            }

            // Abajo: letra y cola.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StyleLyricsButton(p, tint = MaterialTheme.colorScheme.onSurface)
                StyleQueueButton(p, tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
