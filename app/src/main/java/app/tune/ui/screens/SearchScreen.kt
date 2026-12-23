package app.tune.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.tune.BuildConfig
import app.tune.convert.AudioFormat
import app.tune.convert.ConversionStage
import app.tune.convert.ConversionTask
import app.tune.convert.extractUrl
import app.tune.search.SearchState
import app.tune.ui.components.Icon
import app.tune.ui.components.PrimaryButton
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SingleLine
import app.tune.ui.components.TrackPlayback
import app.tune.ui.components.TrackRow
import app.tune.ui.components.TrackSkeletonRow
import app.tune.ui.components.TrackStatus
import app.tune.ui.components.placeholderColor
import app.tune.ui.components.pressable
import app.tune.ui.components.trackStatus
import app.tune.ui.theme.TuneTheme
import coil3.compose.AsyncImage
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import app.tune.youtube.YouTubeTrack
import kotlinx.coroutines.delay

private const val SEARCH_DELAY_MS = 600L
private const val MIN_QUERY_LENGTH = 2
private const val SKELETON_ROWS = 5

/** One field for both: a link converts, anything else searches YouTube. */
@Composable
fun SearchScreen(
    search: SearchState,
    tasks: List<ConversionTask>,
    librarySourceIds: Set<String>,
    playbackOf: (videoId: String) -> TrackPlayback,
    format: AudioFormat,
    onFormatChange: (AudioFormat) -> Unit,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onPreview: (YouTubeTrack) -> Unit,
    onTrackMore: (YouTubeTrack) -> Unit,
    onConvert: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onClearFinished: () -> Unit,
    onPlaySong: (Long) -> Unit,
    onPlaySaved: (videoId: String) -> Unit,
    onCheckUpdates: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(search.query) }
    val url = extractUrl(text)
    val query = text.trim().takeIf { url == null && it.length >= MIN_QUERY_LENGTH }

    // Searches as you type, once the typing pauses; a link or an empty field clears the results.
    LaunchedEffect(query) {
        if (query == null) return@LaunchedEffect onClearSearch()
        if (query == search.query) return@LaunchedEffect
        delay(SEARCH_DELAY_MS)
        onSearch(query)
    }

    fun submit() {
        focusManager.clearFocus()
        when {
            url != null -> {
                onConvert(url)
                text = ""
            }
            query != null -> onSearch(query)
        }
    }

    ScrollScaffold(title = "Поиск") {

        item(key = "form") {
            SearchForm(
                text = text,
                isLink = url != null,
                format = format,
                onTextChange = { text = it },
                onFormatChange = onFormatChange,
                onSubmit = ::submit
            )
        }

        if (search.query.isEmpty()) {
            item(key = "hint") { ShareHint() }
        } else {
            searchResults(search, tasks, librarySourceIds, playbackOf, onPreview, onTrackMore, onConvert, onPlaySaved)
        }

        downloads(tasks, onCancel, onDismiss, onClearFinished, onPlaySong)

        item(key = "version") { VersionFooter(onCheckUpdates) }
    }
}

/**------------------------------------------------------------------------------------------------
 * Sections
 *-----------------------------------------------------------------------------------------------*/

private fun LazyListScope.searchResults(
    search: SearchState,
    tasks: List<ConversionTask>,
    librarySourceIds: Set<String>,
    playbackOf: (videoId: String) -> TrackPlayback,
    onPreview: (YouTubeTrack) -> Unit,
    onTrackMore: (YouTubeTrack) -> Unit,
    onConvert: (String) -> Unit,
    onPlaySaved: (videoId: String) -> Unit
) {
    item(key = "results-header") { SectionHeader("Результаты") }
    when {
        search.isLoading -> items(SKELETON_ROWS, key = { "result-skeleton-$it" }) { TrackSkeletonRow() }
        search.error != null -> item(key = "results-error") { SearchNote(search.error) }
        search.results.isEmpty() -> item(key = "results-empty") { SearchNote("Ничего не нашлось") }
        else -> itemsIndexed(search.results, key = { _, item -> "result-${item.videoId}" }) { index, item ->
            val status = trackStatus(item.videoId, tasks, librarySourceIds)
            TrackRow(
                item = item,
                status = status,
                playback = playbackOf(item.videoId),
                showDivider = index < search.results.lastIndex,
                onClick = { if (status == TrackStatus.Saved) onPlaySaved(item.videoId) else onPreview(item) },
                onAdd = { onConvert(item.url) },
                modifier = Modifier.animateItem(),
                onLongClick = { onTrackMore(item) }
            )
        }
    }
}

private fun LazyListScope.downloads(
    tasks: List<ConversionTask>,
    onCancel: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onClearFinished: () -> Unit,
    onPlaySong: (Long) -> Unit
) {
    if (tasks.isEmpty()) return
    item(key = "tasks-header") {
        SectionHeader("Загрузки", action = "Очистить".takeIf { tasks.any { !it.isActive } }, onAction = onClearFinished)
    }
    items(tasks, key = { it.id }) { task ->
        TaskCard(
            task = task,
            onCancel = { onCancel(task.id) },
            onDismiss = { onDismiss(task.id) },
            onPlay = { (task.stage as? ConversionStage.Done)?.let { onPlaySong(it.songId) } },
            modifier = Modifier.animateItem()
        )
    }
}

@Composable
private fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    val colors = TuneTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(title, style = TuneTheme.type.title3.copy(color = colors.label), modifier = Modifier.weight(1f))
        if (action != null) {
            BasicText(
                action,
                style = TuneTheme.type.body.copy(color = colors.accent),
                modifier = Modifier.clickable(interactionSource = null, indication = null, onClick = onAction)
            )
        }
    }
}

@Composable
private fun SearchNote(text: String) {
    BasicText(
        text,
        style = TuneTheme.type.subheadline.copy(color = TuneTheme.colors.secondaryLabel),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
    )
}

/**------------------------------------------------------------------------------------------------
 * Form
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun SearchForm(
    text: String,
    isLink: Boolean,
    format: AudioFormat,
    onTextChange: (String) -> Unit,
    onFormatChange: (AudioFormat) -> Unit,
    onSubmit: () -> Unit
) {
    val colors = TuneTheme.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedRectangle(28.dp))
            .background(colors.fill.copy(alpha = colors.fill.alpha * 0.6f))
            .padding(16.dp)
    ) {
        QueryField(text, isLink, onValueChange = onTextChange, onSubmit = onSubmit)
        Spacer(Modifier.height(16.dp))
        SingleLine("Формат", TuneTheme.type.footnote.copy(color = colors.secondaryLabel))
        Spacer(Modifier.height(8.dp))
        FormatPicker(format, onFormatChange)
        // The button only matters for a link: search runs by itself.
        AnimatedVisibility(
            visible = isLink,
            enter = fadeIn() + expandVertically(spring(0.85f, Spring.StiffnessMediumLow)),
            exit = fadeOut() + shrinkVertically(spring(0.85f, Spring.StiffnessMediumLow))
        ) {
            PrimaryButton(
                "Конвертировать",
                onClick = onSubmit,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun QueryField(value: String, isLink: Boolean, onValueChange: (String) -> Unit, onSubmit: () -> Unit) {
    val colors = TuneTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedRectangle(16.dp))
            .background(colors.background)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Crossfade(isLink, label = "field-icon") { link ->
            Icon(
                if (link) Icons.Rounded.Link else Icons.Rounded.Search,
                null,
                tint = if (link) colors.accent else colors.secondaryLabel,
                size = 22.dp
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                SingleLine("Песня или ссылка", TuneTheme.type.body.copy(color = colors.secondaryLabel))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TuneTheme.type.body.copy(color = colors.label),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = if (isLink) ImeAction.Go else ImeAction.Search),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }, onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        AnimatedContent(
            targetState = value.isEmpty(),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "field-action"
        ) { empty ->
            if (empty) {
                Row(
                    Modifier
                        .height(36.dp)
                        .pressable(onClick = {
                            readClipboard(context)?.let {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                onValueChange(it)
                            }
                        })
                        .clip(Capsule())
                        .background(colors.accent.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, tint = colors.accent, size = 16.dp)
                    Spacer(Modifier.width(5.dp))
                    BasicText("Вставить", style = TuneTheme.type.subheadline.copy(color = colors.accent))
                }
            } else {
                Box(
                    Modifier
                        .size(36.dp)
                        .clickable(interactionSource = null, indication = null) { onValueChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Cancel, "Очистить", tint = colors.tertiaryLabel, size = 20.dp)
                }
            }
        }
    }
}

private fun readClipboard(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
}

/** iOS segmented control with a thumb that springs between options. */
@Composable
private fun FormatPicker(selected: AudioFormat, onSelect: (AudioFormat) -> Unit) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current
    val options = AudioFormat.entries
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(Capsule())
            .background(colors.fill)
            .padding(3.dp)
    ) {
        val segment = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            segment * selected.ordinal,
            spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
            label = "thumb"
        )
        Box(
            Modifier
                .offset(x = thumbOffset)
                .width(segment)
                .fillMaxHeight()
                .shadow(3.dp, Capsule())
                .clip(Capsule())
                .background(if (colors.isDark) Color(0xFF636366) else Color.White)
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEach { option ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = null, indication = null, role = Role.Tab) {
                            if (option != selected) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(option)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        option.label,
                        style = TuneTheme.type.subheadline.copy(
                            color = colors.label,
                            fontWeight = if (option == selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareHint() {
    val colors = TuneTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.IosShare, null, tint = colors.secondaryLabel, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        BasicText(
            "Быстрее: в YouTube нажмите «Поделиться» и выберите Tune — песня сохранится сама",
            style = TuneTheme.type.footnote.copy(color = colors.secondaryLabel)
        )
    }
}

@Composable
private fun VersionFooter(onCheckUpdates: () -> Unit) {
    val colors = TuneTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 32.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SingleLine("Tune ${BuildConfig.VERSION_NAME}", TuneTheme.type.footnote.copy(color = colors.tertiaryLabel))
        BasicText(
            "Проверить обновления",
            style = TuneTheme.type.footnote.copy(color = colors.accent),
            modifier = Modifier
                .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onCheckUpdates)
                .padding(8.dp)
        )
    }
}

/**------------------------------------------------------------------------------------------------
 * Task card
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun TaskCard(
    task: ConversionTask,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TuneTheme.colors
    val stage = task.stage
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedRectangle(22.dp))
            .background(colors.fill.copy(alpha = colors.fill.alpha * 0.6f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(width = 76.dp, height = 56.dp)
                .clip(RoundedRectangle(12.dp))
                .background(placeholderColor(task.url))
        ) {
            if (task.thumbnailUrl != null) {
                AsyncImage(task.thumbnailUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            SingleLine(task.title ?: "Получаю данные…", TuneTheme.type.callout.copy(color = colors.label))
            SingleLine(
                task.artist ?: task.url,
                TuneTheme.type.footnote.copy(color = colors.secondaryLabel)
            )
            Spacer(Modifier.height(6.dp))
            StageLine(stage)
        }
        Spacer(Modifier.width(8.dp))
        TaskAction(stage, onCancel, onDismiss, onPlay)
    }
}

@Composable
private fun StageLine(stage: ConversionStage) {
    val colors = TuneTheme.colors
    when (stage) {
        ConversionStage.Preparing -> ProgressLine(null, "Подготовка…")
        is ConversionStage.Downloading -> ProgressLine(
            stage.progress,
            buildString {
                append("Загрузка ${(stage.progress * 100).toInt()}%")
                if (stage.etaSeconds > 0) append(" · ещё ${stage.etaSeconds} с")
            }
        )
        ConversionStage.Converting -> ProgressLine(null, "Конвертация в аудио…")
        is ConversionStage.Done -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, tint = colors.green, size = 14.dp)
            Spacer(Modifier.width(4.dp))
            SingleLine(
                if (stage.alreadyExisted) "Уже в медиатеке" else "Сохранено в медиатеку",
                TuneTheme.type.footnote.copy(color = colors.green)
            )
        }
        is ConversionStage.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = colors.red, size = 14.dp)
            Spacer(Modifier.width(4.dp))
            SingleLine(stage.message, TuneTheme.type.footnote.copy(color = colors.red))
        }
    }
}

/** Thin capsule progress; without a known value it shows a breathing indeterminate fill. */
@Composable
private fun ProgressLine(progress: Float?, label: String) {
    val colors = TuneTheme.colors
    val animated by animateFloatAsState(progress ?: 0f, spring(stiffness = Spring.StiffnessLow), label = "progress")
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(Capsule())
                .background(colors.fill)
        ) {
            if (progress != null) {
                Box(
                    Modifier
                        .fillMaxWidth(animated.coerceAtLeast(0.02f))
                        .fillMaxHeight()
                        .clip(Capsule())
                        .background(colors.accent)
                )
            } else {
                IndeterminateFill(colors.accent)
            }
        }
        Spacer(Modifier.height(4.dp))
        SingleLine(label, TuneTheme.type.caption.copy(color = colors.secondaryLabel))
    }
}

@Composable
private fun IndeterminateFill(color: Color) {
    val transition = rememberInfiniteTransition(label = "indeterminate")
    val shift by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing)),
        label = "shift"
    )
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
    ) {
        Box(
            Modifier
                .offset(x = maxWidth * shift)
                .width(maxWidth * 0.35f)
                .fillMaxHeight()
                .clip(Capsule())
                .background(color)
        )
    }
}

@Composable
private fun TaskAction(stage: ConversionStage, onCancel: () -> Unit, onDismiss: () -> Unit, onPlay: () -> Unit) {
    val colors = TuneTheme.colors
    val (icon, description, action) = when (stage) {
        is ConversionStage.Done -> Triple(Icons.Rounded.PlayArrow, "Слушать", onPlay)
        is ConversionStage.Failed -> Triple(Icons.Rounded.Close, "Убрать", onDismiss)
        else -> Triple(Icons.Rounded.Close, "Отменить", onCancel)
    }
    val filled = stage is ConversionStage.Done
    Box(
        Modifier
            .size(36.dp)
            .pressable(onClick = action)
            .clip(Capsule())
            .background(if (filled) colors.accent else colors.fill),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = if (filled) colors.onAccent else colors.secondaryLabel, size = 20.dp)
    }
}
