package app.tune.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.Capsule
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class NavItem(val title: String, val icon: ImageVector)

private val PillPadding = 6.dp

/** One tab's bubble: wide and short in the bottom bar, square-ish on the side rail. */
private class TabSize(val main: Dp, val cross: Dp)

private val BarTab = TabSize(main = 76.dp, cross = 52.dp)
private val RailTab = TabSize(main = 64.dp, cross = 68.dp)

/** Width of the upright pill on wide screens. */
val NavRailWidth: Dp = RailTab.cross + PillPadding * 2

/**------------------------------------------------------------------------------------------------
 * Floating tab bar
 *-----------------------------------------------------------------------------------------------*/

/** Floating pill at the bottom of a phone. */
@Composable
fun BottomNavBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) = FloatingNav(items, selectedIndex, onSelect, vertical = false, modifier)

/** The same pill standing upright at the side of a tablet or car screen. */
@Composable
fun SideRail(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) = FloatingNav(items, selectedIndex, onSelect, vertical = true, modifier)

/**
 * Icons with their names on a dark pill, the open tab inside a light bubble. On a switch
 * the bubble's front edge leaves first and the back edge follows, so it stretches and flows.
 */
@Composable
private fun FloatingNav(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    vertical: Boolean,
    modifier: Modifier
) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current
    val tab = if (vertical) RailTab else BarTab
    val bubble = rememberBubble(selectedIndex, tab.main)
    val select = { index: Int ->
        if (index != selectedIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onSelect(index)
        }
    }

    val pill = modifier
        .shadow(20.dp, Capsule(), ambientColor = Color.Black, spotColor = Color.Black.copy(alpha = 0.3f))
        .clip(Capsule())
        .background(colors.chrome)
        .padding(PillPadding)
        .drawBehind {
            val start = bubble.start.value.dp.toPx()
            val length = (bubble.end.value - bubble.start.value).dp.toPx()
            val thickness = tab.cross.toPx()
            drawRoundRect(
                color = colors.chromeBubble,
                topLeft = if (vertical) Offset(0f, start) else Offset(start, 0f),
                size = if (vertical) Size(thickness, length) else Size(length, thickness),
                cornerRadius = CornerRadius(if (vertical) 22.dp.toPx() else thickness / 2)
            )
        }

    val tabs: @Composable () -> Unit = {
        items.forEachIndexed { index, item ->
            val size = if (vertical) Modifier.size(tab.cross, tab.main) else Modifier.size(tab.main, tab.cross)
            NavTab(item, selected = index == selectedIndex, size) { select(index) }
        }
    }
    if (vertical) Column(pill) { tabs() } else Row(pill) { tabs() }
}

/** Both edges of the bubble along the pill, in dp from its inner start. */
private class BubbleEdges(val start: Animatable<Float, *>, val end: Animatable<Float, *>)

@Composable
private fun rememberBubble(selectedIndex: Int, length: Dp): BubbleEdges {
    val edges = remember(length) {
        val start = length.value * selectedIndex
        BubbleEdges(Animatable(start), Animatable(start + length.value))
    }
    LaunchedEffect(selectedIndex, length) {
        val target = length.value * selectedIndex
        val forward = target > edges.start.value
        val lead = spring<Float>(dampingRatio = 0.9f, stiffness = 600f)
        val trail = spring<Float>(dampingRatio = 0.9f, stiffness = 240f)
        coroutineScope {
            launch { edges.start.animateTo(target, if (forward) trail else lead) }
            launch { edges.end.animateTo(target + length.value, if (forward) lead else trail) }
        }
    }
    return edges
}

@Composable
private fun NavTab(item: NavItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = TuneTheme.colors
    val tint by animateColorAsState(
        if (selected) colors.chrome else colors.onChrome,
        tween(220),
        label = "nav-tint"
    )
    Column(
        modifier.pressable(onClick = onClick, pressedScale = 0.92f, role = Role.Tab),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(item.icon, null, tint = tint, size = 22.dp)
        Spacer(Modifier.height(2.dp))
        BasicText(
            item.title,
            style = TuneTheme.type.caption.copy(color = tint, fontSize = 11.sp, lineHeight = 14.sp),
            maxLines = 1
        )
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
