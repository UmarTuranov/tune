package app.tune.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**------------------------------------------------------------------------------------------------
 * Colors (flat palette in the spirit of ChatGPT for Android)
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class TuneColors(
    val isDark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val background: Color,
    /** Raised surfaces: sheets, dialogs, toasts. */
    val card: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    /** Soft fill for chips, fields and round buttons. */
    val fill: Color,
    val dim: Color,
    /** The floating tab bar: a dark pill in both themes, with a light bubble on the open tab. */
    val chrome: Color,
    val onChrome: Color,
    val chromeBubble: Color,
    val red: Color,
    val green: Color
)

/** Tune is black and white like its icon: graphite stands in for any brand hue. */
val Graphite = Color(0xFF2C2C30)

private val LightColors = TuneColors(
    isDark = false,
    accent = Color(0xFF0D0D0D),
    onAccent = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    label = Color(0xFF0D0D0D),
    secondaryLabel = Color(0xFF5D5D5D),
    tertiaryLabel = Color(0xFF8F8F8F),
    separator = Color(0xFFE5E5E5),
    fill = Color(0xFFF4F4F4),
    dim = Color(0x66000000),
    chrome = Color(0xFF141414),
    onChrome = Color(0x99FFFFFF),
    chromeBubble = Color(0xFFFFFFFF),
    red = Color(0xFFE02E2A),
    green = Color(0xFF10A37F)
)

private val DarkColors = TuneColors(
    isDark = true,
    accent = Color(0xFFECECEC),
    onAccent = Color(0xFF0D0D0D),
    background = Color(0xFF212121),
    card = Color(0xFF2F2F2F),
    label = Color(0xFFECECEC),
    secondaryLabel = Color(0xFFB4B4B4),
    tertiaryLabel = Color(0xFF8F8F8F),
    separator = Color(0xFF3A3A3A),
    fill = Color(0xFF303030),
    dim = Color(0x99000000),
    chrome = Color(0xFF383838),
    onChrome = Color(0x99FFFFFF),
    chromeBubble = Color(0xFFECECEC),
    red = Color(0xFFF15B57),
    green = Color(0xFF19C37D)
)

/**------------------------------------------------------------------------------------------------
 * Typography (iOS text styles)
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class TuneTypography(
    val largeTitle: TextStyle,
    val title1: TextStyle,
    val title2: TextStyle,
    val title3: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val callout: TextStyle,
    val subheadline: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle
)

private fun style(size: Int, lineHeight: Int, weight: FontWeight, tracking: TextUnit) =
    TextStyle(fontSize = size.sp, lineHeight = lineHeight.sp, fontWeight = weight, letterSpacing = tracking)

private val Typography = TuneTypography(
    largeTitle = style(30, 36, FontWeight.SemiBold, (-0.4).sp),
    title1 = style(28, 34, FontWeight.SemiBold, (-0.3).sp),
    title2 = style(22, 28, FontWeight.SemiBold, 0.sp),
    title3 = style(20, 25, FontWeight.SemiBold, 0.sp),
    headline = style(17, 22, FontWeight.SemiBold, 0.sp),
    body = style(17, 22, FontWeight.Normal, 0.sp),
    callout = style(16, 21, FontWeight.Normal, 0.sp),
    subheadline = style(15, 20, FontWeight.Normal, 0.sp),
    footnote = style(13, 18, FontWeight.Normal, 0.sp),
    caption = style(12, 16, FontWeight.Medium, 0.sp)
)

/**------------------------------------------------------------------------------------------------
 * Theme
 *-----------------------------------------------------------------------------------------------*/

private val LocalTuneColors = staticCompositionLocalOf { LightColors }

object TuneTheme {
    val colors: TuneColors
        @Composable @ReadOnlyComposable get() = LocalTuneColors.current

    val type: TuneTypography
        @Composable @ReadOnlyComposable get() = Typography
}

@Composable
fun TuneTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    val selection = TextSelectionColors(handleColor = colors.accent, backgroundColor = colors.accent.copy(alpha = 0.3f))
    CompositionLocalProvider(
        LocalTuneColors provides colors,
        LocalTextSelectionColors provides selection,
        content = content
    )
}
