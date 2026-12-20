@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
 * FULL_COVER: carátula de borde a borde en la parte de arriba con título/artista y la fila principal de
 * 5 botones redondos encima (sobre un degradado oscuro para que se lean con cualquier carátula), y debajo
 * un panel TRANSPARENTE (se ve el fondo normal de la app, o la imagen/GIF/blur elegidos) con tiempos, barra,
 * una fila de 4 botones y una barra con etiquetas (Cola · Letra). Solo botones que la app ya tiene.
 * FullScreenPlayer le quita el padding horizontal a este estilo para que la carátula llegue a los bordes.
 *
 * Fusión con el diseño anterior: se conserva el borde inferior redondeado de la carátula (respeta el ajuste
 * "Usar redondeado de cuadros"), el ecualizador doble espejado colgando del borde y los botones cuadrados, que
 * ahora son translúcidos (mismo lenguaje que la píldora del Vinilo) para integrarse con cualquier fondo.
 */
@Composable
internal fun PlayerStyleFullCover(p: PlayerStyleParams) {
    val rounded = LocalUseRoundCorners.current
    val formatInfo = rememberAudioFormatInfo(p.song)
    val onCover = rememberOverlayTextColor()
    val scrim = MaterialTheme.colorScheme.scrim
    val content = p.adaptiveContentColor
    val tileColor = content.copy(alpha = 0.10f)
    val tileTint = content
    val coverShape = if (rounded) RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp) else RectangleShape
    val tileShape = RoundedCornerShape(if (rounded) 16.dp else 4.dp)
    val roundBtnColor = Color.White.copy(alpha = 0.92f)
    val roundBtnIcon = Color(0xFF1B1B1F)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // ~60% para la carátula, dejando siempre al menos 250dp al panel (pantallas bajas).
        val coverHeight = minOf(maxHeight * 0.60f, maxHeight - 250.dp).coerceAtLeast(180.dp)

        // ── Carátula + textos y botones encima ──
        Box(modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().height(coverHeight).clip(coverShape)) {
            Column(modifier = Modifier.fillMaxSize()) {
                StyleCover(p, coverFill = true, shapeOverride = RectangleShape)
            }

            // Degradado oscuro en la parte baja de la carátula (legibilidad de título y botones).
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(coverHeight * 0.6f)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, scrim.copy(alpha = 0.75f))))
            )

            // Ocultar reproductor, sobre un círculo translúcido.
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
                    .padding(start = PlayerContentHPad, end = PlayerContentHPad, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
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

                // Favorito · anterior · play/pausa grande · siguiente · ecualizador.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(roundBtnColor), contentAlignment = Alignment.Center) {
                        StyleFavoriteButton(p, tint = roundBtnIcon)
                    }
                    Box(Modifier.size(48.dp).clip(CircleShape).background(roundBtnColor), contentAlignment = Alignment.Center) {
                        StyleIconButton(
                            onClick = p.onSkipPrevious,
                            icon = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(R.string.fp_previous),
                            tint = roundBtnIcon,
                            iconSize = 30.dp
                        )
                    }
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
                    Box(Modifier.size(48.dp).clip(CircleShape).background(roundBtnColor), contentAlignment = Alignment.Center) {
                        StyleIconButton(
                            onClick = p.onSkipNext,
                            icon = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.fp_next),
                            tint = roundBtnIcon,
                            iconSize = 30.dp
                        )
                    }
                    Box(Modifier.size(48.dp).clip(CircleShape).background(roundBtnColor), contentAlignment = Alignment.Center) {
                        StyleEqButton(p, tint = roundBtnIcon)
                    }
                }
            }
        }

        // ── Panel inferior TRANSPARENTE: sin color propio, se ve el fondo de la app ──
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(maxHeight - coverHeight)
        ) {
            // Doble espejado, fila que mira hacia abajo: cuelga del borde de la carátula.
            PlayerMirroredHangingRow(
                eq = p.equalizer,
                modifier = Modifier.align(Alignment.TopCenter).height(64.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = PlayerContentHPad, end = PlayerContentHPad, top = 6.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                // Tiempo actual · formato/frecuencia (no interactivo) · tiempo total.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StylePositionText(p.currentPositionMsState, content.copy(alpha = 0.7f))
                    if (formatInfo != null && formatInfo.infoText.isNotBlank()) {
                        StyleFormatChip(formatInfo.infoText, content.copy(alpha = 0.7f))
                    }
                    Text(
                        text = formatDuration(styleTotalDuration(p)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = content.copy(alpha = 0.7f)
                    )
                }

                StyleProgress(p, showTimes = false, thin = true, bottomSpacing = 0.dp)

                // 4 botones cuadrados redondeados: modo · playlist · momentos · highlights.
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tile = ((maxWidth - 20.dp) / 4).coerceIn(48.dp, 64.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(tile, 52.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleCycleButton(p, tint = tileTint) }
                        Box(Modifier.size(tile, 52.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StylePlaylistButton(p, tint = tileTint) }
                        Box(Modifier.size(tile, 52.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleMomentButton(p, tint = tileTint) }
                        Box(Modifier.size(tile, 52.dp).clip(tileShape).background(tileColor), contentAlignment = Alignment.Center) { StyleHighlightsButton(p, tint = tileTint) }
                    }
                }

                // Barra inferior con etiquetas (solo lo que la app ya tiene): Cola · Letra.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FullCoverLabeledAction(Icons.Filled.QueueMusic, stringResource(R.string.q_title), content) { p.showQueueScreenState.value = true }
                    FullCoverLabeledAction(Icons.Filled.Lyrics, stringResource(R.string.fp_lyrics), content) { p.showLyricsState.value = true }
                }
            }
        }
    }
}

/** Icono con etiqueta debajo (estilo barra inferior de la referencia). */
@Composable
private fun FullCoverLabeledAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
        Text(text = label, fontSize = 11.sp, color = tint.copy(alpha = 0.8f), maxLines = 1)
    }
}
