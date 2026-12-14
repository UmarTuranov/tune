package app.tune.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tune.BuildConfig
import app.tune.convert.AudioFormat
import app.tune.convert.ConversionStage
import app.tune.convert.ConversionTask
import app.tune.convert.extractUrl
import app.tune.ui.components.Icon
import app.tune.ui.components.LargeTitle
import app.tune.ui.components.PrimaryButton
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SingleLine
import app.tune.ui.components.placeholderBrush
import app.tune.ui.components.pressable
import app.tune.ui.theme.TuneTheme
import coil3.compose.AsyncImage
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

@Composable
fun ConvertScreen(
    tasks: List<ConversionTask>,
    format: AudioFormat,
    onFormatChange: (AudioFormat) -> Unit,
    onConvert: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onClearFinished: () -> Unit,
    onPlaySong: (Long) -> Unit,
    onCheckUpdates: () -> Unit
) {
    val colors = TuneTheme.colors
    val focusManager = LocalFocusManager.current
    var link by rememberSaveable { mutableStateOf("") }
    val url = extractUrl(link)

    fun submit() {
        val target = url ?: return
        onConvert(target)
        link = ""
        focusManager.clearFocus()
    }

    ScrollScaffold(title = "Конвертер") {
        item(key = "title") { LargeTitle("Конвертер") }

        item(key = "form") {
            Column(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedRectangle(28.dp))
                    .background(colors.fill.copy(alpha = colors.fill.alpha * 0.6f))
                    .padding(16.dp)
            ) {
                LinkField(link, onValueChange = { link = it }, onSubmit = ::submit)
                Spacer(Modifier.height(16.dp))
                SingleLine("Формат", TuneTheme.type.footnote.copy(color = colors.secondaryLabel))
                Spacer(Modifier.height(8.dp))
                FormatPicker(format, onFormatChange)
                Spacer(Modifier.height(16.dp))
                PrimaryButton(
                    "Конвертировать",
                    onClick = ::submit,
                    enabled = url != null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item(key = "hint") { ShareHint() }

        if (tasks.isNotEmpty()) {
            item(key = "tasks-header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        "Загрузки",
                        style = TuneTheme.type.title3.copy(color = colors.label),
                        modifier = Modifier.weight(1f)
                    )
                    if (tasks.any { !it.isActive }) {
                        BasicText(
                            "Очистить",
                            style = TuneTheme.type.body.copy(color = colors.accent),
                            modifier = Modifier.clickable(interactionSource = null, indication = null, onClick = onClearFinished)
                        )
                    }
                }
            }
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

        item(key = "version") { VersionFooter(onCheckUpdates) }
    }
}

/**------------------------------------------------------------------------------------------------
 * Form
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun LinkField(value: String, onValueChange: (String) -> Unit, onSubmit: () -> Unit) {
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
        Icon(Icons.Rounded.Link, null, tint = colors.secondaryLabel, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                SingleLine("Ссылка на YouTube", TuneTheme.type.body.copy(color = colors.secondaryLabel))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TuneTheme.type.body.copy(color = colors.label),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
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
                .background(placeholderBrush(task.url))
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
        Icon(icon, description, tint = if (filled) Color.White else colors.secondaryLabel, size = 20.dp)
    }
}
