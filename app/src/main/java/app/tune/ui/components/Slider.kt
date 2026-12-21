package app.tune.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tune.ui.theme.TuneTheme

private val TrackHeight = 4.dp
private val ThumbRadius = 7.dp

/**
 * Flat slider: a thin track and a round thumb that grows under the finger.
 * The value is read while drawing, so a moving song position redraws it without recomposing.
 * [onDragStateChange] reports the start and end of a drag; taps jump straight to the spot.
 */
@Composable
fun TuneSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    activeColor: Color = TuneTheme.colors.accent,
    trackColor: Color = TuneTheme.colors.fill,
    thumbColor: Color = activeColor,
    onDragStateChange: (Boolean) -> Unit = {}
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnDragStateChange by rememberUpdatedState(onDragStateChange)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    var pressed by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (pressed) 1.45f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "thumb"
    )
    val span = valueRange.endInclusive - valueRange.start

    fun valueAt(x: Float, width: Int): Float {
        val fraction = (x / width).coerceIn(0f, 1f)
        return valueRange.start + span * if (isLtr) fraction else 1f - fraction
    }

    Spacer(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(valueRange, isLtr) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { currentOnValueChange(valueAt(it.x, size.width)) }
                )
            }
            .pointerInput(valueRange, isLtr) {
                var dragValue = 0f
                val stop = {
                    pressed = false
                    currentOnDragStateChange(false)
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        pressed = true
                        currentOnDragStateChange(true)
                        dragValue = valueAt(offset.x, size.width)
                        currentOnValueChange(dragValue)
                    },
                    onDragEnd = stop,
                    onDragCancel = stop
                ) { change, amount ->
                    change.consume()
                    val delta = amount / size.width * span * if (isLtr) 1f else -1f
                    dragValue = (dragValue + delta).coerceIn(valueRange)
                    currentOnValueChange(dragValue)
                }
            }
            .drawBehind {
                val fraction = ((value() - valueRange.start) / span).coerceIn(0f, 1f)
                val track = TrackHeight.toPx()
                val top = (size.height - track) / 2
                val radius = CornerRadius(track / 2)
                val filled = size.width * fraction
                val start = if (isLtr) 0f else size.width - filled
                drawRoundRect(trackColor, Offset(0f, top), Size(size.width, track), radius)
                drawRoundRect(activeColor, Offset(start, top), Size(filled, track), radius)
                val thumbX = if (isLtr) filled else size.width - filled
                drawCircle(thumbColor, ThumbRadius.toPx() * thumbScale, Offset(thumbX, size.height / 2))
            }
    )
}
