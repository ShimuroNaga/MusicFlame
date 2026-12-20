package com.music.musicflame.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.LocalUseRoundCorners
import com.music.musicflame.R
import com.music.musicflame.data.Song
import com.music.musicflame.navigation.bottomNavItems
import com.music.musicflame.ui.components.GlassNavBar
import com.music.musicflame.ui.components.MotionNavBar
import com.music.musicflame.ui.components.NavBarStyle

// ═════════════════════════════════════════════════════════════════════════════
//  VISTAS PREVIAS para Ajustes > Apariencia: muestran el estilo ELEGIDO (o el que se está
//  tocando) sin tener que salir de Ajustes. No tocan MusicPlayerManager ni ninguna canción real:
//  usan una canción de ejemplo y acciones vacías, y no reciben clics.
// ═════════════════════════════════════════════════════════════════════════════

private val previewSong = Song(
    id = -1L,
    title = "MusicFlame",
    artist = "Preview",
    duration = 200_000L,
    path = ""
)

/** Barra inferior de ejemplo con el estilo dado (pestaña 0 seleccionada, sin navegación real). */
@Composable
fun NavBarStylePreview(style: NavBarStyle, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Alto extra para que quepa la "burbuja" que sube por encima de la barra.
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.BottomCenter
    ) {
        when {
            style == NavBarStyle.CLASSIC -> ClassicNavBarPreview()
            style.usesMotionBar -> MotionNavBar(
                style = style,
                items = bottomNavItems,
                selectedIndex = 0,
                listState = listState,
                roundCorners = false,
                hasBackgroundImage = false,
                onItemClick = {}
            )
            else -> GlassNavBar(
                style = style,
                items = bottomNavItems,
                selectedIndex = 0,
                listState = listState,
                roundCorners = false,
                hasBackgroundImage = false,
                onItemClick = {}
            )
        }
    }
}

/** La barra clásica es NavigationBarItem dentro de MainBottomBar; acá se imita con los mismos íconos. */
@Composable
private fun ClassicNavBarPreview() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        bottomNavItems.take(5).forEachIndexed { index, screen ->
            val selected = index == 0
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = screen.icon,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = androidx.compose.ui.res.stringResource(screen.labelRes),
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Mini reproductor de ejemplo con el estilo dado (reproduciendo, a mitad de canción). */
@Composable
fun MiniPlayerStylePreview(style: MiniPlayerStyle, modifier: Modifier = Modifier) {
    val progress = remember { mutableFloatStateOf(0.45f) }
    val actions = remember {
        MiniPlayerActions(
            song = previewSong,
            isPlaying = true,
            progress = progress,
            onPlayPause = {},
            onSkipNext = {},
            onSkipPrevious = {},
            cycleIconRes = R.drawable.ic_straight_arrow,
            cycleActive = false,
            onCycle = {},
            onSeekStart = {},
            onSeekChange = {},
            onSeekEnd = {}
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 8.dp)
    ) {
        if (style == MiniPlayerStyle.CLASSIC) {
            ClassicMiniPlayerPreview()
        } else {
            MiniPlayerStyled(
                style = style,
                actions = actions,
                hasBackgroundImage = false,
                gestureModifier = Modifier
            )
        }
    }
}

/** El clásico vive dentro de MiniPlayer() (necesita el reproductor real), así que acá se imita su aspecto. */
@Composable
private fun ClassicMiniPlayerPreview() {
    val radius = if (LocalUseRoundCorners.current) 24.dp else 0.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(radius))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(previewSong.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
            Text(previewSong.artist, fontSize = 12.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.SkipPrevious, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        Icon(Icons.Filled.Pause, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 8.dp))
        Icon(Icons.Filled.SkipNext, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
    }
}

// ───────────────────────── Reproductor expandido (esquemas de ejemplo) ─────────────────────────
// Los estilos reales reciben el MusicPlayerManager, así que acá se dibuja un boceto simple de cada
// uno (bloques de color con la forma de la carátula, título, barra y botones) en un marco de celular.

@Composable
fun PlayerStylePreview(style: PlayerStyle, modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.surface
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(200.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bg)
                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
        ) {
            when (style) {
                PlayerStyle.CLASSIC -> SketchClassic()
                PlayerStyle.PULSO -> SketchPulso()
                PlayerStyle.ACORDE -> SketchAcorde()
                PlayerStyle.FULL_COVER -> SketchFullCover()
                PlayerStyle.RETRO -> SketchRetro()
                PlayerStyle.VINYL -> SketchVinyl()
            }
        }
    }
}

@Composable
private fun sketchFill() = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)

@Composable
private fun sketchLine() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)

/** Título + artista + barra de progreso. */
@Composable
private fun SketchInfo(modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.width(54.dp).height(5.dp).clip(CircleShape).background(sketchLine()))
        Box(Modifier.width(34.dp).height(3.dp).clip(CircleShape).background(sketchLine().copy(alpha = 0.3f)))
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp).clip(CircleShape).background(sketchFill()))
    }
}

/** Fila de transporte: anterior · play (más grande) · siguiente. */
@Composable
private fun SketchTransport(modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(sketchLine()))
        Box(Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Box(Modifier.size(10.dp).clip(CircleShape).background(sketchLine()))
    }
}

@Composable
private fun SketchTiles(count: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(count) { Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(sketchLine().copy(alpha = 0.3f))) }
    }
}

@Composable
private fun SketchClassic() {
    Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(78.dp).clip(RoundedCornerShape(10.dp)).background(sketchFill()))
        SketchInfo()
        SketchTransport()
        SketchTiles(5)
    }
}

@Composable
private fun SketchPulso() {
    Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(sketchFill()))
        SketchInfo()
        // Píldoras de transporte.
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.width(16.dp).height(12.dp).clip(CircleShape).background(sketchLine().copy(alpha = 0.3f)))
            Box(Modifier.width(34.dp).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            Box(Modifier.width(16.dp).height(12.dp).clip(CircleShape).background(sketchLine().copy(alpha = 0.3f)))
        }
        SketchTiles(5)
    }
}

@Composable
private fun SketchAcorde() {
    Box(Modifier.fillMaxSize().background(sketchFill().copy(alpha = 0.18f))) {
        Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(80.dp).clip(RoundedCornerShape(16.dp)).background(sketchFill()))
            SketchInfo()
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(sketchLine()))
                Box(Modifier.size(18.dp).clip(CircleShape).background(sketchLine()))
                Box(Modifier.size(12.dp).clip(CircleShape).background(sketchLine()))
            }
            SketchTiles(6)
        }
    }
}

@Composable
private fun SketchFullCover() {
    Column(Modifier.fillMaxSize()) {
        // Carátula de borde a borde con título y botones redondos encima.
        Box(
            Modifier.fillMaxWidth().weight(0.6f)
                .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                .background(sketchFill()),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                Box(Modifier.width(54.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)))
                    Box(Modifier.size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)))
                }
            }
        }
        Column(Modifier.weight(0.4f).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(sketchFill()))
            SketchTiles(6)
        }
    }
}

@Composable
private fun SketchRetro() {
    Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Pantalla con la carátula.
        Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(6.dp)).background(sketchFill()))
        SketchInfo()
        // Rueda con botón central.
        Box(Modifier.size(76.dp).clip(CircleShape).background(sketchLine().copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
private fun SketchVinyl() {
    Column(Modifier.fillMaxSize()) {
        // Disco arriba a la izquierda, asomando por el borde, con el brazo a la derecha.
        Box(Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(0.dp))) {
            Box(
                Modifier.requiredSize(100.dp).offset(x = (-22).dp, y = 0.dp)
                    .clip(CircleShape).background(sketchFill())
            ) {
                Box(Modifier.size(18.dp).align(Alignment.Center).clip(CircleShape).background(sketchLine().copy(alpha = 0.5f)))
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 6.dp)
                    .width(3.dp).height(48.dp).clip(CircleShape).background(sketchLine())
            )
        }
        Column(Modifier.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SketchInfo()
            SketchTransport()
            SketchTiles(6)
        }
    }
}
