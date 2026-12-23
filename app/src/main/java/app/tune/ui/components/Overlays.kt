package app.tune.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.launch

/**------------------------------------------------------------------------------------------------
 * Sheet
 *-----------------------------------------------------------------------------------------------*/

/**
 * Bottom sheet on a solid surface with a grab handle. It follows a downward drag
 * and closes once pulled far or flung, like Android sheets do.
 */
@Composable
fun BottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val dismissDistance = with(LocalDensity.current) { 120.dp.toPx() }
    LaunchedEffect(visible) { if (visible) offset.snapTo(0f) }

    Scrim(visible, onDismiss)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(spring(0.9f, Spring.StiffnessMediumLow)) { it },
            exit = slideOutVertically(spring(1f, Spring.StiffnessMedium)) { it }
        ) {
            Column(
                Modifier
                    // A sheet across a whole tablet or car screen reads poorly; keep it phone-wide.
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = offset.value }
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            scope.launch { offset.snapTo((offset.value + delta).coerceAtLeast(0f)) }
                        },
                        onDragStopped = { velocity ->
                            if (offset.value > dismissDistance || velocity > 2000f) {
                                onDismiss()
                            } else {
                                offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
                            }
                        }
                    )
                    .clip(SheetShape)
                    .background(TuneTheme.colors.card)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = 12.dp)
            ) {
                Grabber(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp, bottom = 6.dp)
                )
                content()
            }
        }
    }
    if (visible) BackHandler(onBack = onDismiss)
}

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Composable
fun SheetHeader(title: String, subtitle: String? = null, leading: (@Composable () -> Unit)? = null) {
    val colors = TuneTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            SingleLine(title, TuneTheme.type.headline.copy(color = colors.label))
            if (subtitle != null) SingleLine(subtitle, TuneTheme.type.subheadline.copy(color = colors.secondaryLabel))
        }
    }
}

@Composable
fun SheetAction(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    destructive: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = TuneTheme.colors
    val tint = if (destructive) colors.red else colors.label
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedRectangle(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp)
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, size = 22.dp)
        Spacer(Modifier.width(16.dp))
        BasicText(title, style = TuneTheme.type.body.copy(color = tint), modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun SheetDivider() {
    Box(
        Modifier
            .padding(horizontal = 22.dp, vertical = 6.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(TuneTheme.colors.separator)
    )
}

/**------------------------------------------------------------------------------------------------
 * Dialog
 *-----------------------------------------------------------------------------------------------*/

/** Centered alert with a text field, used for naming playlists and editing songs. */
@Composable
fun InputDialog(
    visible: Boolean,
    title: String,
    message: String?,
    initialValue: String,
    placeholder: String,
    confirmText: String,
    onConfirm: (first: String, second: String?) -> Unit,
    onDismiss: () -> Unit,
    secondField: Pair<String, String>? = null,
    suggestions: List<String> = emptyList()
) {
    // Starts hidden so a freshly shown dialog still animates in.
    val transition = remember { MutableTransitionState(false) }
    transition.targetState = visible
    Scrim(transition, onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visibleState = transition,
            enter = scaleIn(spring(0.7f, Spring.StiffnessMedium), initialScale = 1.15f) + fadeIn(tween(160)),
            exit = scaleOut(tween(160), targetScale = 0.95f) + fadeOut(tween(160))
        ) {
            DialogCard(
                title, message, initialValue, placeholder, confirmText,
                secondField, suggestions, onDismiss, onConfirm
            )
        }
    }
    if (visible) BackHandler(onBack = onDismiss)
}

@Composable
private fun DialogCard(
    title: String,
    message: String?,
    initialValue: String,
    placeholder: String,
    confirmText: String,
    secondField: Pair<String, String>?,
    suggestions: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String?) -> Unit
) {
    val colors = TuneTheme.colors
    var first by remember { mutableStateOf(TextFieldValue(initialValue, TextRange(initialValue.length))) }
    var second by remember { mutableStateOf(secondField?.second.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        Modifier
            .padding(horizontal = 32.dp)
            .widthIn(max = 420.dp)
            .clip(RoundedRectangle(28.dp))
            .background(colors.card)
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BasicText(title, style = TuneTheme.type.headline.copy(color = colors.label, textAlign = TextAlign.Center))
        if (message != null) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                message,
                style = TuneTheme.type.footnote.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center)
            )
        }
        Spacer(Modifier.height(16.dp))
        DialogField(first.text.isEmpty(), placeholder) {
            BasicTextField(
                value = first,
                onValueChange = { first = it },
                singleLine = true,
                textStyle = TuneTheme.type.body.copy(color = colors.label),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
            )
        }
        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            NameSuggestions(suggestions, selected = first.text.trim()) { name ->
                first = TextFieldValue(name, TextRange(name.length))
            }
        }
        if (secondField != null) {
            Spacer(Modifier.height(8.dp))
            DialogField(second.isEmpty(), secondField.first) {
                BasicTextField(
                    value = second,
                    onValueChange = { second = it },
                    singleLine = true,
                    textStyle = TuneTheme.type.body.copy(color = colors.label),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DialogButton("Отменить", filled = false, Modifier.weight(1f), onClick = onDismiss)
            DialogButton(
                confirmText,
                filled = true,
                modifier = Modifier.weight(1f),
                enabled = first.text.isNotBlank()
            ) {
                onConfirm(first.text, secondField?.let { second })
            }
        }
    }
}

/** Ready names the user can tap instead of typing. */
@Composable
private fun NameSuggestions(names: List<String>, selected: String, onPick: (String) -> Unit) {
    val colors = TuneTheme.colors
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        names.forEach { name ->
            val isSelected = name == selected
            val background by animateColorAsState(if (isSelected) colors.accent else colors.fill, label = "chip")
            val text by animateColorAsState(if (isSelected) colors.onAccent else colors.label, label = "chipText")
            BasicText(
                name,
                style = TuneTheme.type.subheadline.copy(color = text),
                modifier = Modifier
                    .pressable(onClick = { onPick(name) })
                    .clip(Capsule())
                    .background(background)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun DialogField(isEmpty: Boolean, placeholder: String, field: @Composable BoxScope.() -> Unit) {
    val colors = TuneTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedRectangle(14.dp))
            .background(colors.fill)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (isEmpty) BasicText(placeholder, style = TuneTheme.type.body.copy(color = colors.secondaryLabel))
        field()
    }
}

@Composable
private fun DialogButton(
    text: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = TuneTheme.colors
    Box(
        modifier
            .height(48.dp)
            .pressable(onClick = { if (enabled) onClick() })
            .clip(Capsule())
            .background(if (filled) colors.accent.copy(alpha = if (enabled) 1f else 0.4f) else colors.fill),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text,
            style = TuneTheme.type.body.copy(
                color = if (filled) colors.onAccent else colors.label,
                fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Normal
            )
        )
    }
}

/**------------------------------------------------------------------------------------------------
 * Scrim
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun Scrim(visible: Boolean, onDismiss: () -> Unit) {
    Scrim(remember { MutableTransitionState(visible) }.apply { targetState = visible }, onDismiss)
}

@Composable
private fun Scrim(state: MutableTransitionState<Boolean>, onDismiss: () -> Unit) {
    AnimatedVisibility(state, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(TuneTheme.colors.dim)
                .clickable(interactionSource = null, indication = null, onClick = onDismiss)
        )
    }
}

/** Small round handle shown at the top of draggable sheets. */
@Composable
fun Grabber(modifier: Modifier = Modifier, color: Color = TuneTheme.colors.tertiaryLabel) {
    Box(
        modifier
            .size(width = 36.dp, height = 5.dp)
            .clip(Capsule())
            .background(color)
    )
}
