package app.tune.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tune.ui.theme.GraphiteDeep
import app.tune.ui.theme.GraphiteLight
import app.tune.ui.theme.TuneTheme
import coil3.compose.AsyncImage
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlin.math.abs

/**------------------------------------------------------------------------------------------------
 * Icons & press feedback
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = TuneTheme.colors.label,
    size: Dp = 24.dp
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint)
    )
}

/** Shrinks slightly while pressed and springs back: the iOS touch-down feel. */
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    pressedScale: Float = 0.96f,
    role: Role = Role.Button
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.combinedClickable(
        interactionSource = interaction,
        indication = null,
        role = role,
        onLongClick = onLongClick?.let { longClick ->
            {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                longClick()
            }
        },
        onClick = onClick
    )
}

/**------------------------------------------------------------------------------------------------
 * Artwork
 *-----------------------------------------------------------------------------------------------*/

private val placeholderGradients = listOf(
    listOf(Color(0xFFFF5F6D), Color(0xFFFFC371)),
    listOf(Color(0xFF7F7FD5), Color(0xFF86A8E7)),
    listOf(Color(0xFF00C6FF), Color(0xFF0072FF)),
    listOf(Color(0xFFF953C6), Color(0xFFB91D73)),
    listOf(Color(0xFF43E97B), Color(0xFF38F9D7)),
    listOf(Color(0xFFFA709A), Color(0xFFFEE140))
)

fun placeholderColors(seed: String): List<Color> =
    placeholderGradients[abs(seed.hashCode()) % placeholderGradients.size]

fun placeholderBrush(seed: String): Brush = Brush.linearGradient(placeholderColors(seed))

/** Square cover with continuous corners; falls back to a gradient with a note. */
@Composable
fun Artwork(
    path: String?,
    seed: String,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp
) {
    Box(
        modifier
            .size(size)
            .clip(RoundedRectangle(corner))
            .background(placeholderBrush(seed)),
        contentAlignment = Alignment.Center
    ) {
        if (path != null) {
            AsyncImage(
                model = path,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.9f), size = size * 0.42f)
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Headers
 *-----------------------------------------------------------------------------------------------*/

/** iOS large title with optional trailing actions on the same baseline. */
@Composable
fun LargeTitle(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            title,
            style = TuneTheme.type.largeTitle.copy(color = TuneTheme.colors.label),
            modifier = Modifier.weight(1f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text,
        style = TuneTheme.type.title3.copy(color = TuneTheme.colors.label),
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)
    )
}

/**------------------------------------------------------------------------------------------------
 * Inputs & buttons
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = TuneTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(Capsule())
            .background(colors.fill)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = colors.secondaryLabel, size = 20.dp)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                BasicText(placeholder, style = TuneTheme.type.body.copy(color = colors.secondaryLabel), maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TuneTheme.type.body.copy(color = colors.label),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Cancel,
                "Очистить",
                tint = colors.tertiaryLabel,
                size = 20.dp,
                modifier = Modifier.clickable(interactionSource = null, indication = null) { onValueChange("") }
            )
        }
    }
}

/** Tinted rounded button, iOS "gray" style: accent label on a soft fill. */
@Composable
fun SoftButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = TuneTheme.colors
    Row(
        modifier
            .height(48.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .pressable(onClick = { if (enabled) onClick() })
            .clip(RoundedRectangle(14.dp))
            .background(colors.fill),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = colors.accent, size = 22.dp)
        Spacer(Modifier.width(6.dp))
        BasicText(text, style = TuneTheme.type.headline.copy(color = colors.accent))
    }
}

/** Filled accent button for the main action on a screen. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = TuneTheme.colors
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, label = "enabled")
    Box(
        modifier
            .height(52.dp)
            .graphicsLayer { this.alpha = alpha }
            .pressable(onClick = { if (enabled) onClick() })
            .clip(Capsule())
            .background(colors.accent),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = TuneTheme.type.headline.copy(color = colors.onAccent))
    }
}

/**------------------------------------------------------------------------------------------------
 * Empty state
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val colors = TuneTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            // Phone-sized on any screen, so the message and button keep a short line.
            .wrapContentWidth()
            .widthIn(max = 440.dp)
            .padding(horizontal = 40.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(72.dp)
                .clip(RoundedRectangle(22.dp))
                .background(Brush.linearGradient(listOf(GraphiteLight, GraphiteDeep))),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = Color.White, size = 36.dp)
        }
        Spacer(Modifier.height(16.dp))
        BasicText(title, style = TuneTheme.type.title3.copy(color = colors.label))
        Spacer(Modifier.height(6.dp))
        BasicText(
            message,
            style = TuneTheme.type.subheadline.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center)
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Text helpers
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun SingleLine(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BasicText(text, modifier = modifier, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

fun songCountLabel(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    val word = when {
        mod10 == 1 && mod100 != 11 -> "песня"
        mod10 in 2..4 && mod100 !in 12..14 -> "песни"
        else -> "песен"
    }
    return "$count $word"
}

fun totalTimeLabel(ms: Long): String {
    val minutes = ((ms + 59_999) / 60_000).toInt()
    return if (minutes < 60) "$minutes мин" else "${minutes / 60} ч ${minutes % 60} мин"
}
