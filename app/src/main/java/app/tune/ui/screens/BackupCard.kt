package app.tune.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.tune.storage.BackupNudge
import app.tune.ui.components.Icon
import app.tune.ui.components.pressable
import app.tune.ui.components.songCountLabel
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

/** Asks for a backup when the library has outgrown the last one, or never had one. */
@Composable
fun BackupCard(nudge: BackupNudge, onBackup: () -> Unit, onSnooze: () -> Unit, modifier: Modifier = Modifier) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current
    val (title, message, button) = when (nudge) {
        is BackupNudge.FirstCopy -> Triple(
            "Нет резервной копии",
            "Файл в пару килобайт вернёт всю медиатеку на новом телефоне",
            "Создать"
        )
        is BackupNudge.Outdated -> Triple(
            "${songCountLabel(nudge.missing)} не в копии",
            "Обновите копию: ${nudge.place.substringBefore(" · ")}",
            "Обновить"
        )
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedRectangle(20.dp))
            .background(colors.card)
            .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Backup, null, tint = colors.accent, size = 22.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // The count rolls instead of jumping while songs keep arriving.
            AnimatedContent(title, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "backup-title") {
                BasicText(it, style = TuneTheme.type.headline.copy(color = colors.label))
            }
            Spacer(Modifier.height(2.dp))
            BasicText(message, style = TuneTheme.type.footnote.copy(color = colors.secondaryLabel))
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .height(34.dp)
                .pressable(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onBackup()
                })
                .clip(Capsule())
                .background(colors.accent)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(button, style = TuneTheme.type.subheadline.copy(color = colors.onAccent))
        }
        Box(
            Modifier
                .size(36.dp)
                .pressable(onClick = onSnooze),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, "Не сейчас", tint = colors.tertiaryLabel, size = 18.dp)
        }
    }
}
