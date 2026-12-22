package app.tune.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.tune.convert.ConversionStage
import app.tune.convert.ConversionTask
import app.tune.ui.theme.TuneTheme
import app.tune.youtube.YouTubeTrack
import coil3.compose.AsyncImage
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

private val CoverSize = 56.dp
private val BadgeTarget = 44.dp
private const val PausedBarHeight = 0.3f
private val BarPeriodsMs = listOf(420, 560, 360)

/** Where a YouTube song stands: still to add, on its way, or already in the library. */
sealed interface TrackStatus {
    data object New : TrackStatus
    data class Converting(val progress: Float?) : TrackStatus
    data object Saved : TrackStatus
    data object Failed : TrackStatus
}

/** Whether the row's song is the one the player streams right now. */
enum class TrackPlayback { Idle, Loading, Playing, Paused }

fun trackPlayback(
    videoId: String,
    loadingId: String?,
    previewId: String?,
    isPlaying: Boolean,
    isBuffering: Boolean
): TrackPlayback = when {
    loadingId == videoId -> TrackPlayback.Loading
    previewId != videoId -> TrackPlayback.Idle
    isBuffering -> TrackPlayback.Loading
    isPlaying -> TrackPlayback.Playing
    else -> TrackPlayback.Paused
}

fun trackStatus(videoId: String, tasks: List<ConversionTask>, library: Set<String>): TrackStatus {
    if (videoId in library) return TrackStatus.Saved
    val task = tasks.firstOrNull { videoId in it.url } ?: return TrackStatus.New
    return when (val stage = task.stage) {
        is ConversionStage.Done -> TrackStatus.Saved
        is ConversionStage.Failed -> TrackStatus.Failed
        is ConversionStage.Downloading -> TrackStatus.Converting(stage.progress)
        else -> TrackStatus.Converting(null)
    }
}

/**------------------------------------------------------------------------------------------------
 * Rows
 *-----------------------------------------------------------------------------------------------*/

/** A YouTube song in "For you" and search: tap listens to it, the badge saves it. */
@Composable
fun TrackRow(
    item: YouTubeTrack,
    status: TrackStatus,
    playback: TrackPlayback,
    showDivider: Boolean,
    onClick: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val colors = TuneTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, onLongClick = onLongClick, pressedScale = 0.98f)
            .padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(CoverSize)
                .clip(RoundedRectangle(8.dp))
                .background(placeholderColor(item.title)),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = item.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            PlaybackOverlay(playback)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(
                Modifier
                    .height(72.dp)
                    .padding(end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    SingleLine(item.title, TuneTheme.type.callout.copy(color = colors.label, fontWeight = FontWeight.Medium))
                    Spacer(Modifier.height(2.dp))
                    SingleLine(
                        if (item.durationMs > 0) "${item.artist} · ${formatDuration(item.durationMs)}" else item.artist,
                        TuneTheme.type.subheadline.copy(color = colors.secondaryLabel)
                    )
                }
                Spacer(Modifier.width(12.dp))
                StatusBadge(status, onAdd)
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

/** Plus, then a progress ring while it converts, then a check: one spot, morphing in place. */
@Composable
private fun StatusBadge(status: TrackStatus, onAdd: () -> Unit) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current
    val addable = status == TrackStatus.New || status == TrackStatus.Failed
    // A finger-sized target around the 32 dp badge, so a near miss does not start playback.
    val tap = if (addable) {
        Modifier.pressable(onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onAdd()
        })
    } else {
        Modifier
    }
    Box(
        Modifier
            .size(BadgeTarget)
            .then(tap),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = status,
            contentKey = { it::class },
            transitionSpec = {
                scaleIn(spring(0.55f, Spring.StiffnessMedium), initialScale = 0.4f) togetherWith scaleOut(targetScale = 0.4f)
            },
            label = "status"
        ) { current ->
            when (current) {
                TrackStatus.New, TrackStatus.Failed -> Badge(if (current == TrackStatus.Failed) colors.red else colors.accent) {
                    Icon(
                        if (current == TrackStatus.Failed) Icons.Rounded.Refresh else Icons.Rounded.Add,
                        "Добавить в медиатеку",
                        tint = if (current == TrackStatus.Failed) Color.White else colors.onAccent,
                        size = 20.dp
                    )
                }
                is TrackStatus.Converting -> ProgressRing(current.progress)
                TrackStatus.Saved -> Badge(colors.green.copy(alpha = 0.16f)) {
                    Icon(Icons.Rounded.Check, "В медиатеке", tint = colors.green, size = 20.dp)
                }
            }
        }
    }
}

@Composable
private fun Badge(background: Color, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(Capsule())
            .background(background),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**------------------------------------------------------------------------------------------------
 * Playback
 *-----------------------------------------------------------------------------------------------*/

/** Over the cover: a spinner while the link loads, then bars that dance while it plays. */
@Composable
private fun PlaybackOverlay(playback: TrackPlayback) {
    AnimatedVisibility(
        visible = playback != TrackPlayback.Idle,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f)),
            contentAlignment = Alignment.Center
        ) {
            if (playback == TrackPlayback.Loading) {
                ProgressRing(progress = null, size = 22.dp, track = Color.White.copy(alpha = 0.3f), fill = Color.White)
            } else {
                PlayingBars(playing = playback == TrackPlayback.Playing)
            }
        }
    }
}

/** Three bars on their own rhythms; they settle low when paused. */
@Composable
private fun PlayingBars(playing: Boolean) {
    val transition = rememberInfiniteTransition(label = "bars")
    val heights = BarPeriodsMs.map { period ->
        transition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(period, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "bar"
        )
    }
    val level by animateFloatAsState(if (playing) 1f else 0f, tween(300), label = "bars-level")
    Row(
        Modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        heights.forEach { height ->
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight(lerp(PausedBarHeight, height.value, level))
                    .clip(Capsule())
                    .background(Color.White)
            )
        }
    }
}

/** Fills with download progress; spins while the share is unknown (preparing, converting). */
@Composable
fun ProgressRing(
    progress: Float?,
    size: Dp = 32.dp,
    track: Color = TuneTheme.colors.fill,
    fill: Color = TuneTheme.colors.accent
) {
    val rotation by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "ring-rotation"
    )
    Box(
        Modifier
            .size(size)
            .graphicsLayer { rotationZ = if (progress == null) rotation else 0f }
            .drawBehind {
                val stroke = (this.size.minDimension / 11).coerceAtLeast(2.dp.toPx())
                val inset = stroke / 2
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(
                    fill,
                    startAngle = -90f,
                    sweepAngle = 360f * (progress ?: 0.28f).coerceAtLeast(0.04f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
    )
}

@Composable
fun TrackSkeletonRow() {
    val colors = TuneTheme.colors
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "skeleton-alpha"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(horizontal = 20.dp)
            .graphicsLayer { this.alpha = alpha },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(CoverSize)
                .clip(RoundedRectangle(8.dp))
                .background(colors.fill)
        )
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(width = 170.dp, height = 12.dp).clip(Capsule()).background(colors.fill))
            Box(Modifier.size(width = 110.dp, height = 10.dp).clip(Capsule()).background(colors.fill))
        }
    }
}
