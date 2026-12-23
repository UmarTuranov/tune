package app.tune.ui.player

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tune.lyrics.Lyrics
import app.tune.player.NowPlaying
import app.tune.ui.components.CircleButton
import app.tune.ui.components.Icon
import app.tune.ui.components.ProgressRing
import app.tune.ui.components.pressable
import app.tune.ui.theme.TuneTheme

/** Lines light up a little before they are sung, as the eye needs a moment to get there. */
private const val LEAD_MS = 250L

/** After the user scrolls the text, it stays where they left it for this long. */
private const val MANUAL_SCROLL_HOLD_MS = 4_000L

@Immutable
private sealed interface LyricsState {
    data object Loading : LyricsState
    data object Missing : LyricsState
    data object Failed : LyricsState
    data class Ready(val lyrics: Lyrics) : LyricsState
}

/**------------------------------------------------------------------------------------------------
 * Pane
 *-----------------------------------------------------------------------------------------------*/

/**
 * The song's text in place of the cover. Timed texts follow the music: the sung line is
 * bright and held a third of the way down, the rest fade; tapping a line jumps to it.
 */
@Composable
fun LyricsPane(
    song: NowPlaying,
    durationMs: Long,
    positionMs: Long,
    loadLyrics: suspend (NowPlaying, Long) -> Lyrics?,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<LyricsState>(LyricsState.Loading, song.mediaId, attempt) {
        value = LyricsState.Loading
        value = runCatching { loadLyrics(song, durationMs) }.fold(
            onSuccess = { lyrics -> lyrics?.let(LyricsState::Ready) ?: LyricsState.Missing },
            onFailure = { LyricsState.Failed }
        )
    }

    AnimatedContent(
        targetState = state,
        transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(180)) },
        contentKey = { it::class },
        modifier = modifier,
        label = "lyrics"
    ) { current ->
        when (current) {
            LyricsState.Loading -> Message {
                ProgressRing(progress = null, size = 30.dp, track = FillOnArt, fill = OnArt)
            }
            LyricsState.Missing -> Message(
                title = "Текста нет",
                text = "Для этой песни текст не нашёлся"
            )
            LyricsState.Failed -> Message(
                title = "Не удалось загрузить текст",
                text = "Проверьте интернет",
                action = {
                    CircleButton(onClick = { attempt++ }, contentDescription = "Повторить", container = FillOnArt) {
                        Icon(Icons.Rounded.Refresh, null, tint = OnArt)
                    }
                }
            )
            is LyricsState.Ready -> LyricsLines(current.lyrics, positionMs, onSeek)
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Lines
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun LyricsLines(lyrics: Lyrics, positionMs: Long, onSeek: (Long) -> Unit) {
    val listState = rememberLazyListState()
    val current = lyrics.lineAt(positionMs + LEAD_MS)
    val haptic = LocalHapticFeedback.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The sung line sits a third of the way down, leaving room for what comes next.
        val anchor = maxHeight / 3
        val anchorPx = with(LocalDensity.current) { anchor.roundToPx() }
        FollowCurrentLine(listState, current, anchorPx)

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = anchor, bottom = maxHeight / 2),
            modifier = Modifier
                .fillMaxSize()
                .fadingEdges()
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                LyricLineText(
                    text = line.text,
                    state = when {
                        !lyrics.synced -> LineState.Plain
                        index == current -> LineState.Current
                        else -> LineState.Other
                    },
                    onClick = if (lyrics.synced) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onSeek(line.timeMs)
                        }
                    } else {
                        null
                    }
                )
            }
            item {
                BasicText(
                    if (lyrics.synced) "Текст: LRCLIB" else "Текст: LRCLIB · без привязки ко времени",
                    style = TuneTheme.type.caption.copy(color = OnArtSecondary),
                    modifier = Modifier.padding(top = 28.dp)
                )
            }
        }
    }
}

/** Glides the list so the sung line reaches the anchor, unless the user is reading elsewhere. */
@Composable
private fun FollowCurrentLine(listState: LazyListState, current: Int, anchorPx: Int) {
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var everDragged by remember { mutableStateOf(false) }
    var releasedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) {
        if (dragged) everDragged = true else if (everDragged) releasedAt = SystemClock.uptimeMillis()
    }
    LaunchedEffect(current) {
        if (current < 0 || dragged) return@LaunchedEffect
        if (SystemClock.uptimeMillis() - releasedAt < MANUAL_SCROLL_HOLD_MS) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == current }
        if (visible == null) {
            listState.scrollToItem(current)
        } else {
            // Items are laid out after the top padding, so the anchor is where offset 0 is.
            listState.animateScrollBy(
                visible.offset.toFloat(),
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessVeryLow)
            )
        }
    }
}

private enum class LineState { Current, Other, Plain }

@Composable
private fun LyricLineText(text: String, state: LineState, onClick: (() -> Unit)?) {
    val alpha by animateFloatAsState(
        targetValue = when (state) {
            LineState.Current -> 1f
            LineState.Other -> 0.32f
            LineState.Plain -> 0.88f
        },
        animationSpec = tween(400),
        label = "line-alpha"
    )
    val scale by animateFloatAsState(
        targetValue = if (state == LineState.Other) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "line-scale"
    )
    if (text.isEmpty()) {
        // A pause in the singing.
        Spacer(Modifier.height(24.dp))
        return
    }
    BasicText(
        text,
        style = TuneTheme.type.title2.copy(color = Color.White, fontWeight = FontWeight.Bold),
        modifier = Modifier
            .fillMaxWidth()
            .then(onClick?.let { Modifier.pressable(onClick = it, pressedScale = 0.97f) } ?: Modifier)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .padding(vertical = 9.dp)
    )
}

/** Lines dissolve at the top and bottom instead of being cut off. */
private fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.1f to Color.Black,
                0.85f to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
private fun Message(
    title: String? = null,
    text: String? = null,
    action: (@Composable () -> Unit)? = null,
    icon: @Composable () -> Unit = { Icon(Icons.Rounded.Lyrics, null, tint = OnArtSecondary, size = 40.dp) }
) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        icon()
        if (title != null) {
            BasicText(title, style = TuneTheme.type.headline.copy(color = OnArt, textAlign = TextAlign.Center))
        }
        if (text != null) {
            BasicText(text, style = TuneTheme.type.subheadline.copy(color = OnArtSecondary, textAlign = TextAlign.Center))
        }
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            action()
        }
    }
}
