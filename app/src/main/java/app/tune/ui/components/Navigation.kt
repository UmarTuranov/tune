package app.tune.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class NavItem(val title: String, val icon: ImageVector)

/** Inset of everything inside the dock and the rail; inner corners follow from it. */
val DockPadding: Dp = 6.dp

private val DockCorner = 28.dp
private val BubbleCorner = DockCorner - DockPadding
private val RailTabWidth = 68.dp
private val RailTabHeight = 64.dp

/** Width of the upright rail on wide screens. */
val NavRailWidth: Dp = RailTabWidth + DockPadding * 2

/**------------------------------------------------------------------------------------------------
 * Dock (phones)
 *-----------------------------------------------------------------------------------------------*/

/** The dark floating card at the bottom of a phone: the current song on top, the tabs below. */
@Composable
fun FloatingDock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedRectangle(DockCorner)
    Column(
        modifier
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(shape)
            .background(TuneTheme.colors.chrome)
            .padding(DockPadding),
        content = content
    )
}

/**
 * Tabs across the dock, the open one inside a light bubble. When [collapsed] the names fold
 * away and the strip gets shorter, giving the list more room while it scrolls.
 */
@Composable
fun TabStrip(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    collapsed: Boolean,
    modifier: Modifier = Modifier
) {
    val bubble = rememberBubble(selectedIndex)
    val bubbleColor = TuneTheme.colors.chromeBubble
    val select = rememberTabSelect(selectedIndex, onSelect)
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val slot = size.width / items.size
                drawBubble(
                    bubbleColor,
                    topLeft = Offset(bubble.start.value * slot, 0f),
                    size = Size((bubble.end.value - bubble.start.value) * slot, size.height)
                )
            }
    ) {
        items.forEachIndexed { index, item ->
            NavTab(
                item = item,
                selected = index == selectedIndex,
                showTitle = !collapsed,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            ) { select(index) }
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Side rail (wide screens)
 *-----------------------------------------------------------------------------------------------*/

/** The same dark material standing upright at the side of a tablet or car screen. */
@Composable
fun SideRail(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val bubble = rememberBubble(selectedIndex)
    val bubbleColor = TuneTheme.colors.chromeBubble
    val select = rememberTabSelect(selectedIndex, onSelect)
    val shape = RoundedRectangle(DockCorner)
    Column(
        modifier
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(shape)
            .background(TuneTheme.colors.chrome)
            .padding(DockPadding)
            .drawBehind {
                val slot = size.height / items.size
                drawBubble(
                    bubbleColor,
                    topLeft = Offset(0f, bubble.start.value * slot),
                    size = Size(size.width, (bubble.end.value - bubble.start.value) * slot)
                )
            }
    ) {
        items.forEachIndexed { index, item ->
            NavTab(
                item = item,
                selected = index == selectedIndex,
                showTitle = true,
                modifier = Modifier.size(RailTabWidth, RailTabHeight)
            ) { select(index) }
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Shared pieces
 *-----------------------------------------------------------------------------------------------*/

/** Both edges of the bubble, counted in tabs from the start, so they fit any width. */
private class BubbleEdges(val start: Animatable<Float, *>, val end: Animatable<Float, *>)

/** On a switch the front edge leaves first and the back edge follows: the bubble stretches and flows. */
@Composable
private fun rememberBubble(selectedIndex: Int): BubbleEdges {
    val edges = remember {
        BubbleEdges(Animatable(selectedIndex.toFloat()), Animatable(selectedIndex + 1f))
    }
    LaunchedEffect(selectedIndex) {
        val target = selectedIndex.toFloat()
        val forward = target > edges.start.value
        val lead = spring<Float>(dampingRatio = 0.9f, stiffness = 600f, visibilityThreshold = 0.001f)
        val trail = spring<Float>(dampingRatio = 0.9f, stiffness = 240f, visibilityThreshold = 0.001f)
        coroutineScope {
            launch { edges.start.animateTo(target, if (forward) trail else lead) }
            launch { edges.end.animateTo(target + 1f, if (forward) lead else trail) }
        }
    }
    return edges
}

private fun DrawScope.drawBubble(color: Color, topLeft: Offset, size: Size) {
    drawRoundRect(color, topLeft, size, CornerRadius(BubbleCorner.toPx()))
}

@Composable
private fun rememberTabSelect(selectedIndex: Int, onSelect: (Int) -> Unit): (Int) -> Unit {
    val haptic = LocalHapticFeedback.current
    return { index ->
        if (index != selectedIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onSelect(index)
        }
    }
}

@Composable
private fun NavTab(
    item: NavItem,
    selected: Boolean,
    showTitle: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val colors = TuneTheme.colors
    val tint by animateColorAsState(
        if (selected) colors.chrome else colors.onChrome,
        tween(220),
        label = "nav-tint"
    )
    Column(
        modifier
            .pressable(onClick = onClick, pressedScale = 0.92f, role = Role.Tab)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(item.icon, item.title, tint = tint, size = 22.dp)
        AnimatedVisibility(
            visible = showTitle,
            enter = expandVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            BasicText(
                item.title,
                style = TuneTheme.type.caption.copy(color = tint, fontSize = 11.sp, lineHeight = 14.sp),
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Hairline
 *-----------------------------------------------------------------------------------------------*/

/** One-pixel divider in the separator color. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(TuneTheme.colors.separator)
    )
}
