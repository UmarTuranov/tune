package app.tune.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tune.data.Song
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.RoundedRectangle

/**------------------------------------------------------------------------------------------------
 * Song row
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true
) {
    val colors = TuneTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, onLongClick = onMore, pressedScale = 0.98f)
            .padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center) {
            Artwork(song.artworkPath, song.title, size = 50.dp, corner = 8.dp)
            if (isCurrent) {
                Box(
                    Modifier
                        .size(50.dp)
                        .clip(RoundedRectangle(8.dp))
                        .background(Color.Black.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    EqualizerBars(isPlaying = isPlaying, color = Color.White)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(
                Modifier
                    .height(72.dp)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    SingleLine(
                        song.title,
                        TuneTheme.type.callout.copy(
                            color = if (isCurrent) colors.accent else colors.label,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (song.isFavorite) {
                            Icon(Icons.Rounded.Favorite, "В избранном", tint = colors.accent, size = 12.dp)
                            Spacer(Modifier.width(4.dp))
                        }
                        SingleLine(
                            "${song.artist} · ${formatDuration(song.durationMs)}",
                            TuneTheme.type.subheadline.copy(color = colors.secondaryLabel)
                        )
                    }
                }
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedRectangle(22.dp))
                        .clickable(role = Role.Button, onClick = onMore),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MoreHoriz, "Действия", tint = colors.label, size = 22.dp)
                }
                Spacer(Modifier.width(8.dp))
            }
            if (showDivider) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(colors.separator)
                )
            }
        }
    }
}

/** Row used when choosing songs for a playlist. */
@Composable
fun SelectableSongRow(song: Song, selected: Boolean, detail: String? = null, onToggle: () -> Unit) {
    val colors = TuneTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = onToggle, pressedScale = 0.98f)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(song.artworkPath, song.title, size = 44.dp, corner = 7.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            SingleLine(song.title, TuneTheme.type.callout.copy(color = colors.label))
            SingleLine(
                if (detail == null) song.artist else "${song.artist} · $detail",
                TuneTheme.type.footnote.copy(color = colors.secondaryLabel)
            )
        }
        Icon(
            if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            if (selected) "Выбрано" else "Не выбрано",
            tint = if (selected) colors.accent else colors.tertiaryLabel,
            size = 26.dp
        )
    }
}

/**------------------------------------------------------------------------------------------------
 * Equalizer
 *-----------------------------------------------------------------------------------------------*/

/** Four bouncing bars that mark the song that is playing; they rest low when paused. */
@Composable
fun EqualizerBars(isPlaying: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val durations = listOf(520, 380, 610, 450)
    val heights = durations.map { duration ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(duration, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "bar"
        )
    }
    Canvas(modifier.size(width = 18.dp, height = 16.dp)) {
        val barWidth = 3.dp.toPx()
        val gap = (size.width - barWidth * heights.size) / (heights.size - 1)
        heights.forEachIndexed { index, state ->
            val fraction = if (isPlaying) state.value else 0.2f
            val barHeight = size.height * fraction
            drawRoundRect(
                color = color,
                topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
    }
}
