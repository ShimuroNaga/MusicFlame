package com.music.musicflame.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.musicflame.navigation.Screen
import com.music.musicflame.ui.icons.Icon
import com.music.musicflame.ui.theme.LocalAppPalette

/** Estilo Garra: marcas de garra y una placa cortada que se deslizan hasta la pestaña activa. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FlameNavBar(
    items: List<Screen>,
    selectedIndex: Int,
    listState: LazyListState,
    hasBackgroundImage: Boolean,
    onItemClick: (Int) -> Unit,
    longClickRoute: String? = null,
    onItemLongClick: ((Int) -> Unit)? = null,
    iconFor: (Screen) -> ImageVector = { it.icon }
) {
    val palette = LocalAppPalette.current
    val barColor = if (palette.navBar.isSpecified) palette.navBar else MaterialTheme.colorScheme.surfaceContainer
    val inactive = if (palette.navContent.isSpecified) palette.navContent.copy(alpha = 0.75f)
    else MaterialTheme.colorScheme.onSurfaceVariant
    val active = if (palette.navContent.isSpecified) palette.navContent else MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    val position = animateFloatAsState(
        selectedIndex.toFloat(), spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow), label = "garra"
    )

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(if (hasBackgroundImage) barColor.copy(alpha = barColor.alpha * 0.70f) else barColor)
    ) {
        val itemWidth = maxWidth / NAV_VISIBLE_ITEMS.toFloat()
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val w = itemWidth.toPx()
                    val x = (position.value - listState.firstVisibleItemIndex) * w -
                        listState.firstVisibleItemScrollOffset
                    clipRect(x, 0f, x + w, size.height) {
                        listOf(0.42f, 0.64f, 0.86f).forEach { f ->
                            drawLine(
                                primary.copy(alpha = 0.28f),
                                Offset(x + w * f, 0f), Offset(x + w * f - size.height * 0.33f, size.height),
                                strokeWidth = 5.dp.toPx()
                            )
                        }
                    }
                    val top = Path().apply {
                        moveTo(x + w * 0.17f, 0f)
                        lineTo(x + w * 0.83f, 0f)
                        lineTo(x + w * 0.75f, 5.dp.toPx())
                        lineTo(x + w * 0.25f, 5.dp.toPx())
                        close()
                    }
                    drawPath(top, primary)
                }
        ) {
            itemsIndexed(items) { index, screen ->
                val isSelected = index == selectedIndex
                Column(
                    Modifier
                        .width(itemWidth)
                        .height(66.dp)
                        .combinedClickable(
                            role = Role.Tab,
                            onClick = { onItemClick(index) },
                            onLongClick = if (screen.route == longClickRoute && onItemLongClick != null) {
                                { onItemLongClick(index) }
                            } else null
                        )
                        .semantics { selected = isSelected },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(iconFor(screen), null, tint = if (isSelected) active else inactive)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(screen.labelRes).uppercase(),
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) active else inactive,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
