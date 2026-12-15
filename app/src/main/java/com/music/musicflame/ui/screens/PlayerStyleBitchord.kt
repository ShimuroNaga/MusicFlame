@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R

/**
 * BITCHORD (estilo Apple Music): fondo blur de la carátula (lo fuerza FullScreenPlayer con forceBlur),
 * carátula redondeada, menú "..." con playlist/favorito/ecualizador, barra fina con -restante,
 * transporte grande solo con íconos y fila de 5 íconos (letra · ciclo · momentos · highlights · cola).
 * Los 12 botones: ocultar, menú (playlist, favorito, ecualizador), transporte y esa fila.
 */
@Composable
internal fun PlayerStyleBitchord(p: PlayerStyleParams) {
    var menuOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Pantallas bajas: botón de pausa y espacios más chicos para que nada se apriete.
        val compact = maxHeight < 600.dp
        val playBox = if (compact) 80.dp else 96.dp
        val playIcon = if (compact) 64.dp else 80.dp
        val gap = if (compact) 8.dp else 16.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                StyleHideButton(p, modifier = Modifier.offset(x = (-12).dp))
            }

            StyleCoverArea(p, widthFraction = 0.92f)

            Spacer(modifier = Modifier.height(gap))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = p.song.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.adaptiveContentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(velocity = (-30).dp)
                    )
                    Text(
                        text = p.song.artist,
                        fontSize = 18.sp,
                        color = p.adaptiveContentColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Menú "...": agrupa playlist, favorito y ecualizador.
                Box {
                    StyleIconButton(
                        onClick = { menuOpen = true },
                        icon = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.ps_more_options),
                        tint = p.adaptiveContentColor
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.fp_add_playlist)) },
                            leadingIcon = { Icon(Icons.Filled.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                p.onAddToPlaylist()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.fp_favorite)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (p.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (p.isFavorite) MaterialTheme.colorScheme.primary else LocalContentColor.current
                                )
                            },
                            onClick = {
                                menuOpen = false
                                p.onToggleFavorite()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.fp_equalizer)) },
                            leadingIcon = { Icon(Icons.Filled.Equalizer, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                p.showEqChooserState.value = true
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Barra delgada: transcurrido a la izquierda, restante en negativo a la derecha.
            StyleProgress(p, showTimes = true, thin = true, remaining = true, bottomSpacing = gap)

            // Transporte grande, solo íconos y sin círculo.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StyleIconButton(
                    onClick = p.onSkipPrevious,
                    icon = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.fp_previous),
                    tint = p.adaptiveContentColor,
                    iconSize = 48.dp,
                    boxSize = 64.dp
                )
                // Aro del ecualizador (si está elegido) detrás del ícono de pausa.
                StyleHalo(p, baseSize = playBox) {
                    StyleIconButton(
                        onClick = p.onPlayPause,
                        icon = if (p.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (p.isPlaying) stringResource(R.string.fp_pause) else stringResource(R.string.fp_play),
                        tint = p.adaptiveContentColor,
                        iconSize = playIcon,
                        boxSize = playBox
                    )
                }
                StyleIconButton(
                    onClick = p.onSkipNext,
                    icon = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.fp_next),
                    tint = p.adaptiveContentColor,
                    iconSize = 48.dp,
                    boxSize = 64.dp
                )
            }

            Spacer(modifier = Modifier.height(gap))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StyleLyricsButton(p)
                StyleCycleButton(p)
                StyleMomentButton(p)
                StyleHighlightsButton(p)
                StyleQueueButton(p)
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
