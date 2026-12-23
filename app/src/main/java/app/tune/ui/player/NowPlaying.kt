package app.tune.ui.player

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import app.tune.lyrics.Lyrics
import app.tune.player.NowPlaying
import app.tune.player.PlayerState
import app.tune.ui.components.Artwork
import app.tune.ui.components.CircleButton
import app.tune.ui.components.EmptyState
import app.tune.ui.components.Grabber
import app.tune.ui.components.Icon
import app.tune.ui.components.LocalWindowLayout
import app.tune.ui.components.ProgressRing
import app.tune.ui.components.SingleLine
import app.tune.ui.components.TrackStatus
import app.tune.ui.components.TuneSlider
import app.tune.ui.components.formatDuration
import app.tune.ui.components.pressable
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.launch

internal val OnArt = Color.White
internal val OnArtSecondary = Color.White.copy(alpha = 0.62f)
internal val FillOnArt = Color.White.copy(alpha = 0.14f)

/**------------------------------------------------------------------------------------------------
 * Full-screen player
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun NowPlayingScreen(
    state: PlayerState,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMore: () -> Unit,
    onSound: () -> Unit,
    loadLyrics: suspend (NowPlaying, Long) -> Lyrics?,
    sleepLabel: String?,
    onSleepTimer: () -> Unit,
    previewStatus: TrackStatus? = null,
    onAddPreview: () -> Unit = {}
) {
    val song = state.nowPlaying ?: return
    val scope = rememberCoroutineScope()
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dragOffset = remember { Animatable(0f) }
    val dismissThreshold = with(density) { 140.dp.toPx() }

    BackHandler(onBack = onDismiss)
    LightSystemBarIcons()

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragOffset.value
                val progress = (dragOffset.value / size.height).coerceIn(0f, 1f)
                val scale = 1f - progress * 0.08f
                scaleX = scale
                scaleY = scale
                clip = true
                shape = RoundedRectangle((progress * 120).dp.coerceAtMost(40.dp))
            }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    scope.launch { dragOffset.snapTo((dragOffset.value + delta).coerceAtLeast(0f)) }
                },
                onDragStopped = { velocity ->
                    if (dragOffset.value > dismissThreshold || velocity > 2500f) {
                        onDismiss()
                    } else {
                        dragOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
                    }
                }
            )
    ) {
        val artColors by rememberArtworkColors(song.artworkPath, song.title)
        ArtworkBackground(artColors)

        val titleRow = @Composable {
            TitleRow(song) {
                if (previewStatus != null) {
                    PreviewButtons(previewStatus, onAddPreview, onMore)
                } else {
                    SongButtons(isFavorite, onToggleFavorite, onMore)
                }
            }
        }
        val seekBar = @Composable { SeekBar(state, onSeek) }
        val transport = @Composable {
            TransportControls(state.isPlaying, state.isBuffering, onPrevious, onTogglePlay, onNext)
        }
        val modeRow = @Composable {
            ModeRow(state, onToggleShuffle, onSound, onCycleRepeat, lyricsShown = showLyrics) {
                haptic.performHapticFeedback(if (showLyrics) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                showLyrics = !showLyrics
            }
        }
        // The cover, or the song's text in its place.
        val stage = @Composable { modifier: Modifier, artAlignment: Alignment ->
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = {
                    (fadeIn(tween(320)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(180))
                },
                modifier = modifier,
                label = "stage"
            ) { lyrics ->
                if (lyrics) {
                    LyricsPane(
                        song = song,
                        durationMs = state.durationMs,
                        positionMs = state.positionMs,
                        loadLyrics = loadLyrics,
                        onSeek = onSeek,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        BreathingArtwork(song, state.isPlaying, alignment = artAlignment)
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(10.dp))
            Grabber(color = Color.White.copy(alpha = 0.45f))
            val layout = LocalWindowLayout.current
            if (layout.isWide && layout.isLandscape) {
                // Tablets and car screens lying wide: cover on the left, controls on the right.
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Both halves lean to the middle, so a very wide screen leaves no gap between them.
                    stage(Modifier.weight(1f), Alignment.CenterEnd)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Column(Modifier.widthIn(max = 520.dp)) {
                            titleRow()
                            Spacer(Modifier.height(22.dp))
                            seekBar()
                            Spacer(Modifier.height(28.dp))
                            transport()
                            Spacer(Modifier.height(28.dp))
                            modeRow()
                        }
                    }
                }
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .widthIn(max = 560.dp)
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(16.dp))
                    stage(Modifier.weight(1f), Alignment.Center)
                    Spacer(Modifier.height(28.dp))
                    titleRow()
                    Spacer(Modifier.height(22.dp))
                    seekBar()
                    Spacer(Modifier.height(24.dp))
                    transport()
                    Spacer(Modifier.height(24.dp))
                    modeRow()
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
        SleepTimerButton(
            sleepLabel,
            onSleepTimer,
            Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 2.dp, end = 20.dp)
        )
    }
}

/**------------------------------------------------------------------------------------------------
 * Side panel player (wide screens)
 *-----------------------------------------------------------------------------------------------*/

/**
 * The player as a card beside the content on tablets and car screens, in the space a phone
 * spends on the mini player. It stays while nothing plays, so the first song does not shift
 * the layout. Tapping the cover opens the full-screen player.
 */
@Composable
fun NowPlayingPanel(
    state: PlayerState,
    isFavorite: Boolean,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMore: () -> Unit,
    onSound: () -> Unit,
    modifier: Modifier = Modifier,
    previewStatus: TrackStatus? = null,
    onAddPreview: () -> Unit = {}
) {
    val song = state.nowPlaying
    if (song == null) {
        Box(
            modifier
                .clip(RoundedRectangle(34.dp))
                .background(TuneTheme.colors.fill),
            contentAlignment = Alignment.Center
        ) {
            EmptyState(Icons.Rounded.MusicNote, "Ничего не играет", "Включите песню, и она появится здесь")
        }
        return
    }
    val artColors by rememberArtworkColors(song.artworkPath, song.title)

    Box(modifier.clip(RoundedRectangle(34.dp))) {
        ArtworkBackground(artColors)
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BreathingArtwork(
                song,
                state.isPlaying,
                Modifier
                    .weight(1f)
                    .pressable(onClick = onExpand, pressedScale = 0.97f)
            )
            Spacer(Modifier.height(20.dp))
            TitleRow(song) {
                if (previewStatus != null) {
                    PreviewButtons(previewStatus, onAddPreview, onMore)
                } else {
                    SongButtons(isFavorite, onToggleFavorite, onMore)
                }
            }
            Spacer(Modifier.height(16.dp))
            SeekBar(state, onSeek)
            Spacer(Modifier.height(12.dp))
            TransportControls(state.isPlaying, state.isBuffering, onPrevious, onTogglePlay, onNext)
            Spacer(Modifier.height(12.dp))
            ModeRow(state, onToggleShuffle, onSound, onCycleRepeat)
        }
    }
}

/** The player is always dark, so the status bar icons go white while it is open. */
@Composable
private fun LightSystemBarIcons() {
    val view = LocalView.current
    val isDarkTheme = TuneTheme.colors.isDark
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !isDarkTheme
            controller?.isAppearanceLightNavigationBars = !isDarkTheme
        }
    }
}

/** The cover shrinks back when paused and springs forward on play, like on iPhone. */
@Composable
private fun BreathingArtwork(
    song: NowPlaying,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center
) {
    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "art-scale"
    )
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = alignment) {
        // As wide as it can be, unless the screen is short: then as tall.
        val side = if (constraints.hasBoundedHeight) minOf(maxWidth, maxHeight) else maxWidth
        AnimatedContent(
            targetState = song,
            transitionSpec = {
                (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith (fadeOut() + scaleOut(targetScale = 1.04f))
            },
            contentKey = { it.mediaId },
            label = "artwork"
        ) { current ->
            Artwork(
                current.artworkPath,
                current.title,
                size = side,
                corner = 16.dp,
                modifier = Modifier
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .shadow(elevation = (30 * scale).dp, shape = RoundedRectangle(16.dp), clip = false)
            )
        }
    }
}

@Composable
private fun TitleRow(song: NowPlaying, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(
                song.title,
                style = TuneTheme.type.title3.copy(color = OnArt),
                maxLines = 1,
                modifier = Modifier.basicMarquee(initialDelayMillis = 2000)
            )
            SingleLine(song.artist, TuneTheme.type.title3.copy(color = OnArtSecondary, fontWeight = null))
        }
        Spacer(Modifier.width(12.dp))
        actions()
    }
}

@Composable
private fun SongButtons(isFavorite: Boolean, onToggleFavorite: () -> Unit, onMore: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircleButton(
            onClick = {
                haptic.performHapticFeedback(if (isFavorite) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onToggleFavorite()
            },
            contentDescription = if (isFavorite) "Убрать из избранного" else "В избранное",
            size = 40.dp,
            container = FillOnArt
        ) {
            AnimatedContent(
                targetState = isFavorite,
                transitionSpec = {
                    scaleIn(spring(0.4f, Spring.StiffnessMedium), initialScale = 0.5f) togetherWith scaleOut(targetScale = 0.5f)
                },
                label = "favorite"
            ) { favorite ->
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    null,
                    tint = OnArt,
                    size = 22.dp
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        MoreButton(onMore)
    }
}

@Composable
private fun PreviewButtons(status: TrackStatus, onAdd: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AddPreviewButton(status, onAdd)
        Spacer(Modifier.width(10.dp))
        MoreButton(onMore)
    }
}

@Composable
private fun MoreButton(onMore: () -> Unit) {
    CircleButton(
        onClick = onMore,
        contentDescription = "Ещё",
        size = 40.dp,
        container = FillOnArt
    ) {
        Icon(Icons.Rounded.MoreHoriz, null, tint = OnArt, size = 22.dp)
    }
}

/** A streamed song is not in the library yet: plus, then a ring while it saves, then a check. */
@Composable
private fun AddPreviewButton(status: TrackStatus, onAdd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val addable = status == TrackStatus.New || status == TrackStatus.Failed
    CircleButton(
        onClick = {
            if (addable) {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onAdd()
            }
        },
        contentDescription = if (status == TrackStatus.Saved) "В медиатеке" else "Добавить в медиатеку",
        size = 40.dp,
        container = FillOnArt
    ) {
        AnimatedContent(
            targetState = status,
            contentKey = { it::class },
            transitionSpec = {
                scaleIn(spring(0.5f, Spring.StiffnessMedium), initialScale = 0.4f) togetherWith scaleOut(targetScale = 0.4f)
            },
            label = "add-preview"
        ) { current ->
            when (current) {
                TrackStatus.New -> Icon(Icons.Rounded.Add, null, tint = OnArt, size = 24.dp)
                TrackStatus.Failed -> Icon(Icons.Rounded.Refresh, null, tint = OnArt, size = 22.dp)
                is TrackStatus.Converting -> ProgressRing(
                    current.progress,
                    size = 22.dp,
                    track = OnArt.copy(alpha = 0.3f),
                    fill = OnArt
                )
                TrackStatus.Saved -> Icon(Icons.Rounded.Check, null, tint = OnArt, size = 22.dp)
            }
        }
    }
}

/** While dragging it shows the target time and seeks on release. */
@Composable
private fun SeekBar(state: PlayerState, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(1)
    val position = if (dragging) (dragValue * duration).toLong() else state.positionMs

    Column(Modifier.fillMaxWidth()) {
        TuneSlider(
            value = { if (dragging) dragValue else state.positionMs.toFloat() / duration },
            onValueChange = { value ->
                dragValue = value
                if (!dragging) onSeek((value * duration).toLong())
            },
            valueRange = 0f..1f,
            activeColor = OnArt,
            trackColor = Color.White.copy(alpha = 0.25f),
            onDragStateChange = { isDragging ->
                // A touch also starts a "drag", so begin from the current spot, not a stale one.
                if (isDragging) dragValue = state.positionMs.toFloat() / duration
                else onSeek((dragValue * duration).toLong())
                dragging = isDragging
            }
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            SingleLine(formatDuration(position), TuneTheme.type.caption.copy(color = OnArtSecondary))
            Spacer(Modifier.weight(1f))
            SingleLine(
                "-" + formatDuration(state.durationMs - position),
                TuneTheme.type.caption.copy(color = OnArtSecondary)
            )
        }
    }
}

@Composable
private fun TransportControls(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TransportIcon(Icons.Rounded.SkipPrevious, "Предыдущая") {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onPrevious()
        }
        CircleButton(
            onClick = onTogglePlay,
            contentDescription = playDescription(isPlaying, isBuffering),
            size = 80.dp,
            container = OnArt
        ) {
            PlayGlyph(isPlaying, isBuffering, tint = Color.Black, size = 44.dp, ringSize = 36.dp)
        }
        TransportIcon(Icons.Rounded.SkipNext, "Следующая") {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onNext()
        }
    }
}

@Composable
private fun TransportIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(64.dp)
            .pressable(onClick = onClick, pressedScale = 0.82f),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = OnArt, size = 44.dp)
    }
}

@Composable
private fun ModeRow(
    state: PlayerState,
    onToggleShuffle: () -> Unit,
    onSound: () -> Unit,
    onCycleRepeat: () -> Unit,
    lyricsShown: Boolean? = null,
    onLyrics: () -> Unit = {}
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ModeButton(Icons.Rounded.Shuffle, "Перемешать", state.shuffle, onToggleShuffle)
        if (lyricsShown != null) ModeButton(Icons.Rounded.Lyrics, "Текст песни", lyricsShown, onLyrics)
        ModeButton(Icons.Rounded.GraphicEq, "Звук", active = false, onSound)
        ModeButton(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            "Повтор",
            state.repeatMode != Player.REPEAT_MODE_OFF,
            onCycleRepeat
        )
    }
}

@Composable
private fun ModeButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit
) {
    CircleButton(
        onClick = onClick,
        contentDescription = description,
        size = 44.dp,
        container = if (active) Color.White.copy(alpha = 0.9f) else FillOnArt
    ) {
        Icon(icon, null, tint = if (active) Color.Black else OnArtSecondary, size = 22.dp)
    }
}

/**------------------------------------------------------------------------------------------------
 * Mini player
 *-----------------------------------------------------------------------------------------------*/

/**
 * The current song. On its own it is a floating card; [docked] it sits inside the dark dock
 * above the tabs. A tap or a swipe up opens the player: the row follows the finger with
 * resistance and springs back if let go early.
 */
@Composable
fun MiniPlayer(
    state: PlayerState,
    modifier: Modifier,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    docked: Boolean = false
) {
    val song = state.nowPlaying ?: return
    val colors = TuneTheme.colors
    val scope = rememberCoroutineScope()
    val lift = remember { Animatable(0f) }
    val expandDistance = with(LocalDensity.current) { 32.dp.toPx() }
    val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
    val titleColor = if (docked) Color.White else colors.label
    val subtitleColor = if (docked) colors.onChrome else colors.secondaryLabel
    val trackColor = if (docked) Color.White.copy(alpha = 0.14f) else colors.separator

    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = lift.value }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    // Upwards only, and heavier the further it goes.
                    scope.launch { lift.snapTo((lift.value + delta * 0.5f).coerceIn(-expandDistance * 1.5f, 0f)) }
                },
                onDragStopped = { velocity ->
                    if (lift.value < -expandDistance || velocity < -1500f) onExpand()
                    lift.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
                }
            )
            .pressable(onClick = onExpand, pressedScale = 0.97f)
            .then(if (docked) Modifier else Modifier.floatingCard(colors.card))
            .drawWithContent {
                drawContent()
                // Progress runs along the bottom edge; in the dock it is a short rounded line.
                val line = 2.dp.toPx()
                val inset = if (docked) 8.dp.toPx() else 0f
                val width = size.width - inset * 2
                val top = size.height - line
                val corner = CornerRadius(line / 2)
                drawRoundRect(trackColor, Offset(inset, top), Size(width, line), corner)
                drawRoundRect(titleColor, Offset(inset, top), Size(width * progress, line), corner)
            }
            .height(if (docked) 60.dp else 64.dp)
            .padding(start = if (docked) 6.dp else 10.dp, end = 4.dp, bottom = if (docked) 4.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(
            targetState = song,
            contentKey = { it.mediaId },
            transitionSpec = {
                (scaleIn(spring(0.8f, Spring.StiffnessMediumLow), initialScale = 0.8f) + fadeIn()) togetherWith
                    (scaleOut(targetScale = 0.8f) + fadeOut())
            },
            label = "mini-art"
        ) { current ->
            Artwork(current.artworkPath, current.title, size = 44.dp, corner = 12.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            SingleLine(song.title, TuneTheme.type.subheadline.copy(color = titleColor, fontWeight = FontWeight.Medium))
            SingleLine(song.artist, TuneTheme.type.footnote.copy(color = subtitleColor))
        }
        PlayButton(state.isPlaying, state.isBuffering, docked, onTogglePlay)
        MiniIcon(Icons.Rounded.SkipNext, "Следующая", titleColor, onNext)
    }
}

private fun Modifier.floatingCard(color: Color): Modifier {
    val shape = RoundedRectangle(20.dp)
    return shadow(16.dp, shape, ambientColor = Color.Black, spotColor = Color.Black.copy(alpha = 0.25f))
        .clip(shape)
        .background(color)
}

/** In the dock, play is the one light circle on the dark material; on a card it is a plain icon. */
@Composable
private fun PlayButton(isPlaying: Boolean, isBuffering: Boolean, docked: Boolean, onClick: () -> Unit) {
    val colors = TuneTheme.colors
    Box(
        Modifier
            .size(44.dp)
            .pressable(onClick = onClick, pressedScale = 0.85f)
            .semantics { contentDescription = playDescription(isPlaying, isBuffering) },
        contentAlignment = Alignment.Center
    ) {
        if (docked) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.chromeBubble),
                contentAlignment = Alignment.Center
            ) {
                PlayGlyph(isPlaying, isBuffering, tint = colors.chrome, size = 24.dp, ringSize = 20.dp)
            }
        } else {
            PlayGlyph(isPlaying, isBuffering, tint = colors.label, size = 28.dp, ringSize = 22.dp)
        }
    }
}

/**
 * Pause, play, or a spinning ring while the song waits for data. The ring replaces the icon
 * so a slow stream never looks paused; a tap still pauses it.
 */
@Composable
private fun PlayGlyph(isPlaying: Boolean, isBuffering: Boolean, tint: Color, size: Dp, ringSize: Dp) {
    val glyph = when {
        isBuffering -> PlayGlyphState.Waiting
        isPlaying -> PlayGlyphState.Pause
        else -> PlayGlyphState.Play
    }
    AnimatedContent(
        targetState = glyph,
        transitionSpec = {
            (scaleIn(spring(0.8f, Spring.StiffnessMedium), initialScale = 0.6f) + fadeIn()) togetherWith
                (scaleOut(targetScale = 0.6f) + fadeOut())
        },
        contentAlignment = Alignment.Center,
        label = "play-glyph"
    ) { state ->
        when (state) {
            PlayGlyphState.Waiting -> ProgressRing(progress = null, size = ringSize, track = tint.copy(alpha = 0.2f), fill = tint)
            PlayGlyphState.Pause -> Icon(Icons.Rounded.Pause, null, tint = tint, size = size)
            PlayGlyphState.Play -> Icon(Icons.Rounded.PlayArrow, null, tint = tint, size = size)
        }
    }
}

private enum class PlayGlyphState { Play, Pause, Waiting }

private fun playDescription(isPlaying: Boolean, isBuffering: Boolean): String = when {
    isBuffering -> "Загрузка, нажмите для паузы"
    isPlaying -> "Пауза"
    else -> "Играть"
}

@Composable
private fun MiniIcon(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .pressable(onClick = onClick, pressedScale = 0.8f),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = tint, size = 28.dp)
    }
}
