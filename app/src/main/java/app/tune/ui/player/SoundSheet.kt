package app.tune.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tune.audio.EqualizerBands
import app.tune.audio.EqualizerPreset
import app.tune.audio.EqualizerState
import app.tune.audio.SoundSettings
import app.tune.ui.components.SheetDivider
import app.tune.ui.components.SingleLine
import app.tune.ui.components.pressable
import app.tune.ui.glass.LiquidSlider
import app.tune.ui.theme.TuneTheme
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private const val MAX_CROSSFADE_SECONDS = 12
private val BandHeight = 168.dp
private val TrackWidth = 6.dp
private val KnobSize = 24.dp

/**------------------------------------------------------------------------------------------------
 * Sheet
 *-----------------------------------------------------------------------------------------------*/

/** Equalizer and crossfade, opened from the player. */
@Composable
fun SoundContent(sound: SoundSettings, backdrop: Backdrop) {
    val equalizer by sound.equalizer.collectAsStateWithLifecycle()
    val crossfade by sound.crossfadeSeconds.collectAsStateWithLifecycle()

    SettingRow("Эквалайзер") {
        Toggle(checked = equalizer.enabled, onCheckedChange = sound::setEqualizerEnabled)
    }
    PresetChips(equalizer, onPick = sound::applyPreset)
    Spacer(Modifier.height(14.dp))
    EqualizerBars(equalizer, onGainChange = sound::setGain)
    Spacer(Modifier.height(8.dp))
    SheetDivider()
    CrossfadeSetting(crossfade, backdrop, onChange = sound::setCrossfadeSeconds)
}

@Composable
private fun SettingRow(title: String, trailing: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(title, style = TuneTheme.type.headline.copy(color = TuneTheme.colors.label), modifier = Modifier.weight(1f))
        trailing()
    }
}

/** iOS switch: the thumb springs across and the track fades to green. */
@Composable
private fun Toggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current
    val track by animateColorAsState(if (checked) colors.green else colors.fill, label = "toggle-track")
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "toggle-thumb"
    )
    Box(
        Modifier
            .size(width = 51.dp, height = 31.dp)
            .pressable(
                onClick = {
                    haptic.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onCheckedChange(!checked)
                },
                pressedScale = 0.94f,
                role = Role.Switch
            )
            .clip(Capsule())
            .background(track),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(27.dp)
                .shadow(3.dp, Capsule())
                .background(Color.White, Capsule())
        )
    }
}

@Composable
private fun PresetChips(equalizer: EqualizerState, onPick: (EqualizerPreset) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val selected = equalizer.preset.takeIf { equalizer.enabled }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EqualizerPreset.entries.forEach { preset ->
            PresetChip(preset.title, selected = preset == selected) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onPick(preset)
            }
        }
    }
}

@Composable
private fun PresetChip(title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = TuneTheme.colors
    val background by animateColorAsState(if (selected) colors.accent else colors.fill, label = "chip")
    val text by animateColorAsState(if (selected) colors.onAccent else colors.label, label = "chip-text")
    Box(
        Modifier
            .pressable(onClick = onClick, pressedScale = 0.92f)
            .clip(Capsule())
            .background(background)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        SingleLine(title, TuneTheme.type.subheadline.copy(color = text))
    }
}

/**------------------------------------------------------------------------------------------------
 * Equalizer bars
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun EqualizerBars(equalizer: EqualizerState, onGainChange: (Int, Float) -> Unit) {
    val alpha by animateFloatAsState(if (equalizer.enabled) 1f else 0.45f, label = "eq-alpha")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .graphicsLayer { this.alpha = alpha },
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        EqualizerBands.labels.forEachIndexed { band, label ->
            BandSlider(
                label = label,
                gain = equalizer.gains[band],
                onGainChange = { onGainChange(band, it) }
            )
        }
    }
}

/**
 * Vertical band: drag to set the gain, double tap to reset it. A tick of haptics marks
 * 0 dB and the ends, and presets glide the knob into place instead of jumping.
 */
@Composable
private fun BandSlider(label: String, gain: Float, onGainChange: (Float) -> Unit) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current
    val currentGain by rememberUpdatedState(gain)
    val currentOnGainChange by rememberUpdatedState(onGainChange)
    val shown = remember { Animatable(gain) }
    var dragging by remember { mutableStateOf(false) }
    var dragGain by remember { mutableFloatStateOf(gain) }

    LaunchedEffect(gain, dragging) {
        if (dragging) shown.snapTo(gain)
        else shown.animateTo(gain, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow))
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SingleLine(formatGain(gain), TuneTheme.type.caption.copy(color = colors.secondaryLabel))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .width(44.dp)
                .height(BandHeight)
                .semantics { contentDescription = "$label: ${formatGain(gain)} дБ" }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        currentOnGainChange(0f)
                    })
                }
                .pointerInput(Unit) {
                    val travel = size.height - KnobSize.toPx()
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragGain = currentGain
                            dragging = true
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false }
                    ) { change, dragAmount ->
                        change.consume()
                        val previous = dragGain
                        dragGain = (dragGain - dragAmount / travel * 2 * EqualizerBands.MAX_GAIN_DB)
                            .coerceIn(-EqualizerBands.MAX_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
                        if (crossesDetent(previous, dragGain)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        currentOnGainChange(dragGain)
                    }
                }
                .drawBehind {
                    val knob = KnobSize.toPx()
                    val track = TrackWidth.toPx()
                    val travel = size.height - knob
                    val centerY = size.height / 2
                    val knobY = centerY - shown.value / EqualizerBands.MAX_GAIN_DB * travel / 2
                    val trackX = (size.width - track) / 2
                    val radius = CornerRadius(track / 2)

                    drawRoundRect(colors.fill, Offset(trackX, knob / 2), Size(track, travel), radius)
                    drawRect(colors.separator, Offset(trackX - 4.dp.toPx(), centerY - 0.5f), Size(track + 8.dp.toPx(), 1f))
                    drawRoundRect(
                        colors.accent,
                        Offset(trackX, minOf(centerY, knobY)),
                        Size(track, abs(knobY - centerY)),
                        radius
                    )
                    drawCircle(Color.Black.copy(alpha = 0.14f), knob / 2 + 1.dp.toPx(), Offset(size.width / 2, knobY + 1.dp.toPx()))
                    drawCircle(Color.White, knob / 2, Offset(size.width / 2, knobY))
                }
        )
        Spacer(Modifier.height(8.dp))
        SingleLine(label, TuneTheme.type.caption.copy(color = colors.secondaryLabel))
    }
}

/** True when the drag passes 0 dB or hits an end, where a haptic tick helps. */
private fun crossesDetent(from: Float, to: Float): Boolean {
    val max = EqualizerBands.MAX_GAIN_DB
    val crossedZero = from != 0f && (to == 0f || sign(from) != sign(to))
    val hitEnd = abs(to) == max && abs(from) != max
    return crossedZero || hitEnd
}

private fun formatGain(gain: Float): String {
    val rounded = (gain * 2).roundToInt() / 2f
    val text = if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString().replace('.', ',')
    return if (rounded > 0) "+$text" else text
}

/**------------------------------------------------------------------------------------------------
 * Crossfade
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun CrossfadeSetting(seconds: Int, backdrop: Backdrop, onChange: (Int) -> Unit) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current
    // The slider must follow the finger freely; only what we store is whole seconds.
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(seconds.toFloat()) }
    Column(Modifier.padding(horizontal = 22.dp, vertical = 6.dp)) {
        Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("Кроссфейд", style = TuneTheme.type.headline.copy(color = colors.label), modifier = Modifier.weight(1f))
            SingleLine(
                if (seconds == 0) "Выкл." else "$seconds с",
                TuneTheme.type.body.copy(color = colors.secondaryLabel)
            )
        }
        LiquidSlider(
            value = { if (dragging) dragValue else seconds.toFloat() },
            onValueChange = { value ->
                dragValue = value
                val rounded = value.roundToInt()
                if (rounded != seconds) {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onChange(rounded)
                }
            },
            valueRange = 0f..MAX_CROSSFADE_SECONDS.toFloat(),
            visibilityThreshold = 0.01f,
            backdrop = backdrop,
            onDragStateChange = { isDragging ->
                // On release the knob glides to the whole second it stopped near.
                if (isDragging) dragValue = seconds.toFloat()
                dragging = isDragging
            }
        )
        Spacer(Modifier.height(4.dp))
        SingleLine(
            "Конец песни плавно перетекает в начало следующей",
            TuneTheme.type.footnote.copy(color = colors.secondaryLabel)
        )
    }
}
