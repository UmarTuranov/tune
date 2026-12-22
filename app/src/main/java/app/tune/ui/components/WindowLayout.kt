package app.tune.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Lists never stretch past this; wider screens centre them. */
val ContentMaxWidth: Dp = 1000.dp

/** Width the floating side rail and its margins take on wide screens. */
val SideRailSpace: Dp = NavRailWidth + 32.dp

/** The player card beside the content, and the space it takes with its margin. */
val SidePlayerWidth: Dp = 380.dp
val SidePlayerSpace: Dp = SidePlayerWidth + 24.dp

/**
 * Phone, or a wide screen: a tablet, a phone on its side, a car's dashboard. Wide screens
 * move the tabs to a side rail, so the short height of a car screen stays for content.
 */
@Immutable
data class WindowLayout(
    val isWide: Boolean,
    val isLandscape: Boolean,
    /** Room for the player card beside the content instead of a mini player. */
    val hasSidePlayer: Boolean,
    /** Space the bottom chrome (bar and mini player) takes at the end of every list. */
    val bottomChrome: Dp,
    val playlistColumns: Int
) {
    companion object {
        val Compact = WindowLayout(
            isWide = false,
            isLandscape = false,
            hasSidePlayer = false,
            bottomChrome = 168.dp,
            playlistColumns = 2
        )

        fun of(width: Dp, height: Dp): WindowLayout {
            val isLandscape = width > height
            if (width < 600.dp) return Compact.copy(isLandscape = isLandscape)
            val hasSidePlayer = width >= 1000.dp
            val contentWidth = width - SideRailSpace - if (hasSidePlayer) SidePlayerSpace else 0.dp
            return WindowLayout(
                isWide = true,
                isLandscape = isLandscape,
                hasSidePlayer = hasSidePlayer,
                // The side player leaves nothing floating over the end of a list.
                bottomChrome = if (hasSidePlayer) 32.dp else 96.dp,
                // As many tiles as fit at about 180 dp each.
                playlistColumns = (minOf(contentWidth, ContentMaxWidth) / 180.dp).toInt().coerceIn(3, 6)
            )
        }
    }
}

val LocalWindowLayout = staticCompositionLocalOf { WindowLayout.Compact }
