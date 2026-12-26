@file:OptIn(ExperimentalFoundationApi::class)

package com.music.musicflame.ui.screens

import com.music.musicflame.ui.icons.Icon
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.R

/**
 * PULSO: carátula cuadrada grande, título/artista + favorito, barra fina con tiempos,
 * píldoras de transporte (anterior · Pausar/Reproducir · siguiente) y fila de 5 íconos.
 * Los 12 botones: ocultar y ecualizador (cabecera), playlist y favorito (junto al título),
 * transporte, y abajo ciclo · momentos · highlights · letra · cola.
 */
@Composable
internal fun PlayerStylePulso(p: PlayerStyleParams) {
    val primary = MaterialTheme.colorScheme.primary
    val pillShape = RoundedCornerShape(percent = 50)
    // Píldoras laterales oscuras teñidas con el primario del tema (no un gris fijo).
    val darkPill = lerp(primary, Color.Black, 0.72f)
    val darkPillContent = lerp(primary, Color.White, 0.85f)

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Cabecera: ocultar reproductor a la izquierda, ecualizador a la derecha.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleHideButton(p, modifier = Modifier.offset(x = (-12).dp))
            StyleEqButton(p, modifier = Modifier.offset(x = 12.dp))
        }

        StyleCoverArea(p, widthFraction = 1f)

        Spacer(modifier = Modifier.height(12.dp))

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
                    fontSize = 16.sp,
                    color = p.adaptiveContentColor.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StylePlaylistButton(p)
            StyleFavoriteButton(p)
        }

        Spacer(modifier = Modifier.height(4.dp))

        StyleProgress(p, showTimes = true, thin = true, bottomSpacing = 12.dp)

        // Transporte: píldora oscura · píldora central ancha en primario · píldora oscura.
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = p.onSkipPrevious,
                shape = pillShape,
                color = darkPill,
                modifier = Modifier.width(72.dp).fillMaxHeight()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        stringResource(R.string.fp_previous),
                        tint = darkPillContent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                // Aros del ecualizador (círculo pulsante / ondas) con la FORMA de la píldora, detrás de ella.
                StyleHalo(p, baseSize = 56.dp, pillSize = androidx.compose.ui.unit.DpSize(maxWidth, maxHeight))
                Surface(
                    onClick = p.onPlayPause,
                    shape = pillShape,
                    color = primary,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (p.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (p.isPlaying) stringResource(R.string.fp_pause) else stringResource(R.string.fp_play),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            Surface(
                onClick = p.onSkipNext,
                shape = pillShape,
                color = darkPill,
                modifier = Modifier.width(72.dp).fillMaxHeight()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.SkipNext,
                        stringResource(R.string.fp_next),
                        tint = darkPillContent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Fila inferior: 5 íconos de 48dp (caben en 360dp: 5 × 48 = 240).
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleCycleButton(p)
            StyleMomentButton(p)
            StyleHighlightsButton(p)
            StyleLyricsButton(p)
            StyleQueueButton(p)
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
