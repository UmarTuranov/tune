package app.tune.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier

private const val ColorChangeMillis = 700

/** One calm color taken from the cover, flowing into the next song's color. */
@Composable
fun ArtworkBackground(colors: ArtworkColors, modifier: Modifier = Modifier) {
    val base by animateColorAsState(colors.base, tween(ColorChangeMillis), label = "base")
    Spacer(
        modifier
            .fillMaxSize()
            .background(base)
    )
}
