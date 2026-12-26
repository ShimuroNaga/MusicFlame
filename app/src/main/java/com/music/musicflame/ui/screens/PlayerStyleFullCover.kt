@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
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
 * FULL_COVER: carátula limpia de borde a borde en la mitad superior (solo con el botón de ocultar) y un
 * panel inferior con título/artista, la fila principal de 5 botones, tiempos, barra y una fila de 6 botones.
 * FullScreenPlayer le quita el padding horizontal a este estilo para que la carátula llegue a los bordes.
 */
@Composable
internal fun PlayerStyleFullCover(p: PlayerStyleParams) {
    val rounded = LocalUseRoundCorners.current
    val formatInfo = rememberAudioFormatInfo(p.song)
    val onCover = rememberOverlayTextColor()
    val scrim = MaterialTheme.colorScheme.scrim
    val panelColor = MaterialTheme.colorScheme.surface
    val onPanel = MaterialTheme.colorScheme.onSurface
    val tileColor = MaterialTheme.colorScheme.surfaceVariant
    val overlap = if (rounded) 24.dp else 0.dp
    val panelShape = if (rounded) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else RectangleShape
    val tileShape = RoundedCornerShape(if (rounded) 16.dp else 4.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Mitad superior, pero dejando siempre al menos 340dp al panel (pantallas bajas).
        val coverHeight = minOf(maxHeight * 0.5f, maxHeight - 340.dp).coerceAtLeast(160.dp)

        // ── Carátula limpia (sin scrim ni textos encima) ──
        Box(modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().height(coverHeight)) {
            Column(modifier = Modifier.fillMaxSize()) {
                StyleCover(p, coverFill = true, shapeOverride = RectangleShape)
            }

            // Ocultar reproductor, sobre un círculo translúcido para que se lea con cualquier carátula.
            StyleHideButton(
                p,
                tint = onCover,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = 4.dp)
                    .background(scrim.copy(alpha = 0.35f), CircleShape)
            )
        }

        // ── Panel inferior (claro/oscuro según el tema), montado sobre el borde de la carátula ──
        // Opaco arriba (tapa el borde de la carátula) y se desvanece hacia abajo para que el
        // ecualizador de fondo (que vive detrás de todo) se vea, igual que en ACORDE.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(maxHeight - coverHeight + overlap)
                .clip(panelShape)
                .background(
                    Brush.verticalGradient(
                        0f to panelColor,
                        0.45f to panelColor,
                        0.75f to panelColor.copy(alpha = 0f)
                    )
                )
        ) {
        // Doble espejado, fila que mira hacia abajo: cuelga del borde curvo del panel (el Box ya recorta con panelShape,
        // así que sigue la curva). La que mira hacia arriba es la de siempre, en el borde de abajo.
        PlayerMirroredHangingRow(
            eq = p.equalizer,
            modifier = Modifier.align(Alignment.TopCenter).height(64.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Contenido pegado a la carátula (el título casi la toca) para dejar libre abajo el ecualizador.
                .padding(start = PlayerContentHPad, end = PlayerContentHPad, top = 2.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Top)
        ) {
            Text(
                text = p.song.title,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = onPanel,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().basicMarquee(velocity = (-30).dp)
            )
            Text(
                text = p.song.artist,
                fontSize = 16.sp,
                color = onPanel.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            // Favorito · anterior · play/pausa circular grande · siguiente · ecualizador (5 × ≥48dp).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StyleFavoriteButton(p, tint = onPanel)
                StyleIconButton(
                    onClick = p.onSkipPrevious,
                    icon = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.fp_previous),
                    tint = onPanel,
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
                    tint = onPanel,
                    iconSize = 32.dp
                )
                StyleEqButton(p, tint = onPanel)
            }

            // Tiempo actual · formato/frecuencia (no interactivo; si MediaExtractor falla, no aparece) · tiempo total.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StylePositionText(p.currentPositionMsState, onPanel.copy(alpha = 0.7f))
                if (formatInfo != null && formatInfo.infoText.isNotBlank()) {
                    Text(
                        text = formatInfo.infoText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = onPanel.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }
                Text(
                    text = formatDuration(styleTotalDuration(p)),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = onPanel.copy(alpha = 0.7f)
                )
            }

            StyleProgress(
                p,
                showTimes = false,
                thin = true,
                bottomSpacing = 0.dp
            )

            // 6 botones cuadrados redondeados en una sola fila:
            // ciclo · playlist · momentos · highlights · letra · cola.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tile = ((maxWidth - 20.dp) / 6).coerceIn(44.dp, 56.dp)
                val tileTint = MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(tile).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleCycleButton(p, tint = tileTint) }
                    Box(Modifier.size(tile).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StylePlaylistButton(p, tint = tileTint) }
                    Box(Modifier.size(tile).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleMomentButton(p, tint = tileTint) }
                    Box(Modifier.size(tile).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleHighlightsButton(p, tint = tileTint) }
                    Box(Modifier.size(tile).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleLyricsButton(p, tint = tileTint) }
                    Box(Modifier.size(tile).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleQueueButton(p, tint = tileTint) }
                }
            }
        }
        }
    }
}
