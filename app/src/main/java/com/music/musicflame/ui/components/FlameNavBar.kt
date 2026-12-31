package com.music.musicflame.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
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

/** Estilo MusicFlame: marcador de calor que se desliza y chispas al entrar en una pestaña. */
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
    val primary = MaterialTheme.colorScheme.primary
    val position = animateFloatAsState(
        selectedIndex.toFloat(), spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "heat"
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
                    drawRect(primary.copy(alpha = 0.14f), Offset(x, 0f), Size(w, size.height))
                    drawRect(primary, Offset(x, 0f), Size(w, 3.dp.toPx()))
                }
        ) {
            itemsIndexed(items) { index, screen ->
                val isSelected = index == selectedIndex
                val lift = animateFloatAsState(
                    if (isSelected) 1f else 0f, spring(dampingRatio = 0.45f), label = "lift"
                )
                val sparks = remember { Animatable(1f) }
                LaunchedEffect(isSelected) {
                    if (isSelected) {
                        sparks.snapTo(0f)
                        sparks.animateTo(1f, tween(600))
                    } else {
                        sparks.snapTo(1f)
                    }
                }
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
                        .semantics { selected = isSelected }
                        .drawBehind {
                            val life = sparks.value
                            if (life < 1f) {
                                for (i in 0 until 9) {
                                    val dx = (i - 4) * 5.dp.toPx()
                                    val dy = (10 + (i * 7) % 22).dp.toPx()
                                    drawCircle(
                                        primary.copy(alpha = 1f - life),
                                        radius = 2.dp.toPx() * (1f - life),
                                        center = Offset(size.width / 2 + dx * life, 26.dp.toPx() - dy * life)
                                    )
                                }
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            translationY = -3.dp.toPx() * lift.value
                            scaleX = 1f + 0.18f * lift.value
                            scaleY = 1f + 0.18f * lift.value
                        }
                    ) {
                        Icon(iconFor(screen), null, tint = if (isSelected) primary else inactive)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(screen.labelRes),
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) primary else inactive,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
