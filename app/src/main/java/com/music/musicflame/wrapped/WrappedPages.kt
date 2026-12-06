package com.music.musicflame.wrapped

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Permite scroll vertical dentro del HorizontalPager sin bloquear gestos horizontales.
private val ConsumeVerticalOnlyConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        Offset(0f, available.y)
}

private val Flame: Color @Composable get() = wAccent
private val Gold = Color(0xFFFFD54F)
private val Silver = Color(0xFFCFD8DC)
private val Bronze = Color(0xFFCD7F32)
private val CardBg: Color @Composable get() = wText.copy(alpha = 0.07f)
private val CardBorder: BorderStroke @Composable get() = BorderStroke(1.dp, wText.copy(alpha = 0.12f))

private fun hours(h: Double) = String.format("%.1f h", h)

@Composable
private fun PageFrame(title: String, subtitle: String, year: Int, content: @Composable (Modifier) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(title, color = wText, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = wText.copy(alpha = 0.6f), fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        content(Modifier.weight(1f))
        // Misma altura (34dp) y mismo margen inferior que el botón "Guardar" para quedar a su nivel.
        Box(Modifier.padding(top = 8.dp).height(34.dp), contentAlignment = Alignment.CenterStart) {
            Text("MusicFlame · $year", color = Flame, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun EmptyNote() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Aún no hay reproducciones este año", color = wText.copy(alpha = 0.7f))
    }
}

// ---------- Pantalla 2: Top 5 ----------
@Composable
fun WrappedTop5Page(data: WrappedData) {
    WrappedBlobBackground(wrappedPalette(1)) {
        PageFrame("Tu Top 5", "Tus canciones más escuchadas", data.year) { mod ->
            if (data.top5.isEmpty()) { EmptyNote(); return@PageFrame }
            val max = data.top5.first().plays.coerceAtLeast(1)
            Column(mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                data.top5.forEachIndexed { i, s ->
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = CardBg, border = CardBorder) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", color = Flame, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(34.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.song.title, color = wText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.song.artist, color = wText.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${s.plays} plays", color = wText, fontSize = 13.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            // Barra relativa al #1
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(wText.copy(alpha = 0.12f))) {
                                Box(Modifier.fillMaxWidth(s.plays.toFloat() / max).fillMaxHeight().clip(CircleShape).background(Flame))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Pantalla 3: Top 20 con podio ----------
@Composable
fun WrappedTop20Page(data: WrappedData) {
    WrappedBlobBackground(wrappedPalette(2)) {
        PageFrame("Tu Top 20", "Podio del año", data.year) { mod ->
            if (data.top20.isEmpty()) { EmptyNote(); return@PageFrame }
            Column(mod) {
                // Podio: orden visual 2 - 1 - 3
                Row(Modifier.fillMaxWidth().height(170.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to Silver, 0 to Gold, 2 to Bronze).forEach { (idx, color) ->
                        val s = data.top20.getOrNull(idx)
                        val h = when (idx) { 0 -> 170.dp; 1 -> 135.dp; else -> 110.dp }
                        Surface(Modifier.weight(1f).height(h), shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                            color = color.copy(alpha = 0.18f), border = BorderStroke(1.5.dp, color)) {
                            Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("${idx + 1}", color = color, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                                if (s != null) {
                                    Text(s.song.title, color = wText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${s.plays} plays", color = wText.copy(alpha = 0.7f), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // 4-20: filas de alto compacto y fijo (entre minRow y maxRow). Antes, si cabían, cada fila
                // se estiraba con weight(1f) hasta repartirse TODO el alto: con pocas canciones (p. ej. 5)
                // quedaban separadísimas. Ahora el alto nunca pasa de maxRow; si aun así no caben, scroll.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val rows = data.top20.drop(3)
                    val minRow = 30.dp
                    val maxRow = 34.dp
                    val rowHeight = (maxHeight / rows.size.coerceAtLeast(1)).coerceIn(minRow, maxRow)
                    val scroll = rowHeight * rows.size > maxHeight
                    Column(if (scroll) Modifier.fillMaxWidth().nestedScroll(ConsumeVerticalOnlyConnection).verticalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
                        rows.forEachIndexed { i, s ->
                            Row(
                                Modifier.height(rowHeight).fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${i + 4}", color = wText.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.width(26.dp))
                                Text(s.song.title, color = wText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${s.plays} · ${hours(s.hours)}", color = wText.copy(alpha = 0.7f), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Pantalla 4: Top artistas + géneros ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrappedArtistsPage(data: WrappedData) {
    WrappedBlobBackground(wrappedPalette(3)) {
        PageFrame("Tus artistas", "Los que más sonaron", data.year) { mod ->
            if (data.topArtists.isEmpty()) { EmptyNote(); return@PageFrame }
            Column(mod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                data.topArtists.forEachIndexed { i, a ->
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = CardBg, border = CardBorder) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", color = Flame, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(32.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, color = wText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${a.minutes} min · ${a.albums} álbumes", color = wText.copy(alpha = 0.6f), fontSize = 12.sp)
                            }
                            Text("${a.plays} plays", color = wText, fontSize = 13.sp)
                        }
                    }
                }
                if (data.topGenres.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Géneros más escuchados", color = wText, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.topGenres.forEach { g ->
                            Surface(shape = RoundedCornerShape(50), color = Flame.copy(alpha = 0.2f), border = BorderStroke(1.dp, Flame)) {
                                Text(g.name, color = wText, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}