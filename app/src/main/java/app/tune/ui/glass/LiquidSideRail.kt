package app.tune.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tune.ui.components.Icon
import app.tune.ui.components.pressable
import app.tune.ui.theme.TuneTheme
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import kotlin.math.abs

private val ItemWidth = 76.dp
private val ItemHeight = 68.dp
private val RailPadding = 8.dp

data class RailItem(val title: String, val icon: ImageVector)

/**
 * Vertical glass tab bar for wide screens. The selection pill springs between tabs and
 * stretches a little on the way, like the liquid tab bar does sideways on phones.
 */
@Composable
fun LiquidSideRail(
    items: List<RailItem>,
    selectedIndex: Int,
    backdrop: Backdrop,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TuneTheme.colors
    val position = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        position.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow))
    }

    Box(
        modifier
            .glass(backdrop, shape = { RoundedRectangle(34.dp) })
            .padding(RailPadding)
    ) {
        Box(
            Modifier
                .size(ItemWidth, ItemHeight)
                .graphicsLayer {
                    translationY = position.value * ItemHeight.toPx()
                    // Mid-flight the pill stretches along the way it moves.
                    val travel = abs(position.value - selectedIndex).coerceAtMost(1f)
                    scaleY = 1f + travel * 0.25f
                    scaleX = 1f - travel * 0.08f
                }
                .clip(RoundedRectangle(26.dp))
                .background(colors.fill)
        )
        Column {
            items.forEachIndexed { index, item ->
                RailTab(item, selected = index == selectedIndex) { onSelect(index) }
            }
        }
    }
}

@Composable
private fun RailTab(item: RailItem, selected: Boolean, onClick: () -> Unit) {
    val colors = TuneTheme.colors
    val tint by animateColorAsState(if (selected) colors.accent else colors.secondaryLabel, label = "rail-tint")
    Column(
        Modifier
            .size(ItemWidth, ItemHeight)
            .pressable(onClick = onClick, pressedScale = 0.9f, role = Role.Tab),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        Icon(item.icon, item.title, tint = tint, size = 26.dp)
        Spacer(Modifier.height(3.dp))
        BasicText(item.title, style = TuneTheme.type.caption.copy(color = tint, fontSize = 10.sp), maxLines = 1)
    }
}
