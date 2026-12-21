package app.tune.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import app.tune.convert.ConversionStage
import app.tune.convert.ConversionTask
import app.tune.recommend.Recommendation
import app.tune.recommend.RecommendationsState
import app.tune.ui.components.EmptyState
import app.tune.ui.components.Icon
import app.tune.ui.components.LargeTitle
import app.tune.ui.components.PrimaryButton
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SingleLine
import app.tune.ui.components.SoftButton
import app.tune.ui.components.formatDuration
import app.tune.ui.components.placeholderBrush
import app.tune.ui.components.pressable
import app.tune.ui.theme.TuneTheme
import coil3.compose.AsyncImage
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

private const val SKELETON_ROWS = 7
private val CoverSize = 56.dp

/** Where a recommended song stands: still to add, on its way, or already in the library. */
private sealed interface Status {
    data object New : Status
    data class Converting(val progress: Float?) : Status
    data object Saved : Status
    data object Failed : Status
}

/**------------------------------------------------------------------------------------------------
 * Screen
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun ForYouScreen(
    state: RecommendationsState,
    tasks: List<ConversionTask>,
    librarySourceIds: Set<String>,
    hasLibrary: Boolean,
    onAppear: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: (Recommendation) -> Unit,
    onHide: (Recommendation) -> Unit,
    onPlaySaved: (videoId: String) -> Unit,
    onGoToConverter: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) { onAppear() }
    val statuses = remember(state.items, tasks, librarySourceIds) {
        state.items.associate { it.videoId to statusOf(it, tasks, librarySourceIds) }
    }
    val addable = state.items.filter { statuses[it.videoId] == Status.New }

    ScrollScaffold(title = "Для тебя") {
        item(key = "title") { LargeTitle("Для тебя") }

        when {
            !hasLibrary -> item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Подборка появится скоро",
                    message = "Добавьте пару песен, и Tune найдёт на YouTube похожие"
                ) {
                    PrimaryButton("Добавить по ссылке", onClick = onGoToConverter, modifier = Modifier.fillMaxWidth())
                }
            }
            state.items.isEmpty() && state.isLoading -> items(SKELETON_ROWS, key = { "skeleton-$it" }) { SkeletonRow() }
            state.items.isEmpty() && state.error != null -> item(key = "error") {
                EmptyState(Icons.Rounded.WifiOff, "Не удалось загрузить", state.error) {
                    PrimaryButton("Повторить", onClick = onRefresh, modifier = Modifier.fillMaxWidth())
                }
            }
            else -> {
                item(key = "header") {
                    Header(
                        state = state,
                        canAddAll = addable.isNotEmpty(),
                        onAddAll = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            addable.forEach(onAdd)
                        },
                        onRefresh = onRefresh
                    )
                }
                itemsIndexed(state.items, key = { _, item -> item.videoId }) { index, item ->
                    val status = statuses[item.videoId] ?: Status.New
                    RecommendationRow(
                        item = item,
                        status = status,
                        showDivider = index != state.items.lastIndex,
                        onClick = {
                            when (status) {
                                Status.New, Status.Failed -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    onAdd(item)
                                }
                                Status.Saved -> onPlaySaved(item.videoId)
                                is Status.Converting -> Unit
                            }
                        },
                        onHide = { onHide(item) },
                        modifier = Modifier.animateItem()
                    )
                }
                item(key = "hint") { HideHint() }
            }
        }
    }
}

private fun statusOf(item: Recommendation, tasks: List<ConversionTask>, library: Set<String>): Status {
    if (item.videoId in library) return Status.Saved
    val task = tasks.firstOrNull { item.videoId in it.url } ?: return Status.New
    return when (val stage = task.stage) {
        is ConversionStage.Done -> Status.Saved
        is ConversionStage.Failed -> Status.Failed
        is ConversionStage.Downloading -> Status.Converting(stage.progress)
        else -> Status.Converting(null)
    }
}

@Composable
private fun Header(state: RecommendationsState, canAddAll: Boolean, onAddAll: () -> Unit, onRefresh: () -> Unit) {
    val colors = TuneTheme.colors
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (state.seeds.isNotEmpty()) {
            BasicText(
                "Похоже на: ${state.seeds.joinToString(", ")}",
                style = TuneTheme.type.subheadline.copy(color = colors.secondaryLabel),
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SoftButton(
                "Добавить всё",
                Icons.Rounded.DownloadForOffline,
                onClick = onAddAll,
                enabled = canAddAll,
                modifier = Modifier.weight(1f)
            )
            SoftButton(
                if (state.isLoading) "Подбираю…" else "Обновить",
                Icons.Rounded.Refresh,
                onClick = onRefresh,
                enabled = !state.isLoading,
                modifier = Modifier.weight(1f)
            )
        }
        if (state.error != null) {
            SingleLine(state.error, TuneTheme.type.footnote.copy(color = colors.red), Modifier.padding(start = 4.dp, bottom = 6.dp))
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Rows
 *-----------------------------------------------------------------------------------------------*/

/** Tap adds the song (or plays it once saved); a long press hides it for good. */
@Composable
private fun RecommendationRow(
    item: Recommendation,
    status: Status,
    showDivider: Boolean,
    onClick: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TuneTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, onLongClick = onHide, pressedScale = 0.98f)
            .padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(CoverSize)
                .clip(RoundedRectangle(8.dp))
                .background(placeholderBrush(item.title))
        )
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
                StatusBadge(status)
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
private fun StatusBadge(status: Status) {
    val colors = TuneTheme.colors
    AnimatedContent(
        targetState = status,
        contentKey = { it::class },
        transitionSpec = {
            scaleIn(spring(0.55f, Spring.StiffnessMedium), initialScale = 0.4f) togetherWith scaleOut(targetScale = 0.4f)
        },
        label = "status"
    ) { current ->
        when (current) {
            Status.New, Status.Failed -> Badge(if (current == Status.Failed) colors.red else colors.accent) {
                Icon(if (current == Status.Failed) Icons.Rounded.Refresh else Icons.Rounded.Add, null, tint = Color.White, size = 20.dp)
            }
            is Status.Converting -> ProgressRing(current.progress)
            Status.Saved -> Badge(colors.green.copy(alpha = 0.16f)) {
                Icon(Icons.Rounded.Check, "В медиатеке", tint = colors.green, size = 20.dp)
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

/** Fills with download progress; spins while the share is unknown (preparing, converting). */
@Composable
private fun ProgressRing(progress: Float?, size: Dp = 32.dp) {
    val colors = TuneTheme.colors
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
                val stroke = 3.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(colors.fill, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(
                    colors.accent,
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
private fun SkeletonRow() {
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

@Composable
private fun HideHint() {
    SingleLine(
        "Удерживайте песню, чтобы скрыть её из подборки",
        TuneTheme.type.footnote.copy(color = TuneTheme.colors.tertiaryLabel),
        Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
    )
}
