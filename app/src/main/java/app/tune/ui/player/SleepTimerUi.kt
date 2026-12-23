package app.tune.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BedtimeOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tune.player.SleepMode
import app.tune.ui.components.Icon
import app.tune.ui.components.SheetAction
import app.tune.ui.components.SheetDivider
import app.tune.ui.components.SheetHeader
import app.tune.ui.components.pressable
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay

private val SLEEP_CHOICES = listOf(15 to "15 минут", 30 to "30 минут", 45 to "45 минут", 60 to "1 час", 90 to "1,5 часа")

/**------------------------------------------------------------------------------------------------
 * Label
 *-----------------------------------------------------------------------------------------------*/

/** "23 мин", "0:45" in the last minute, "конец песни"; null while the timer is off. Ticks by itself. */
@Composable
fun sleepLabel(mode: SleepMode): String? {
    val now by produceState(System.currentTimeMillis(), mode) {
        while (mode is SleepMode.At) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    return when (mode) {
        SleepMode.Off -> null
        SleepMode.EndOfSong -> "конец песни"
        is SleepMode.At -> {
            val left = ((mode.endsAt - now) / 1_000).coerceAtLeast(0)
            if (left < 60) "0:%02d".format(left) else "${(left + 59) / 60} мин"
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Player button
 *-----------------------------------------------------------------------------------------------*/

/** A moon in the player's corner; while the timer runs it grows into a pill with the time left. */
@Composable
fun SleepTimerButton(label: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val active = label != null
    Row(
        modifier
            .height(36.dp)
            .pressable(onClick = onClick, pressedScale = 0.9f)
            .clip(Capsule())
            .background(if (active) Color.White.copy(alpha = 0.9f) else FillOnArt)
            .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
            .padding(horizontal = 9.dp)
            .semantics { contentDescription = label?.let { "Таймер сна: $it" } ?: "Таймер сна" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Bedtime, null, tint = if (active) Color.Black else OnArtSecondary, size = 18.dp)
        AnimatedVisibility(
            visible = active,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally()
        ) {
            Row {
                Spacer(Modifier.width(6.dp))
                BasicText(
                    label.orEmpty(),
                    style = TuneTheme.type.footnote.copy(color = Color.Black, fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Sheet
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun SleepTimerContent(
    mode: SleepMode,
    onMinutes: (Int) -> Unit,
    onEndOfSong: () -> Unit,
    onOff: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val label = sleepLabel(mode)
    SheetHeader(
        "Таймер сна",
        when (mode) {
            SleepMode.Off -> "Музыка плавно затихнет и остановится"
            SleepMode.EndOfSong -> "Остановится в конце песни"
            is SleepMode.At -> "Остановится через $label"
        }
    )
    SheetDivider()
    SLEEP_CHOICES.forEach { (minutes, title) ->
        SheetAction(title, Icons.Rounded.Timer, {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onMinutes(minutes)
        })
    }
    SheetAction("В конце песни", Icons.Rounded.MusicNote, {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        onEndOfSong()
    })
    if (mode != SleepMode.Off) {
        SheetDivider()
        SheetAction("Выключить таймер", Icons.Rounded.BedtimeOff, onOff, destructive = true)
    }
}
