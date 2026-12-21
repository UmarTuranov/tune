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
 * Colors (iOS system palette)
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class TuneColors(
    val isDark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val background: Color,
    val groupedBackground: Color,
    val card: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val fill: Color,
    val glassContainer: Color,
    val dim: Color,
    val red: Color,
    val green: Color
)

/** Tune is black and white like its icon: the graphite gradient replaces any brand hue. */
val GraphiteLight = Color(0xFF5A5A60)

val Graphite = Color(0xFF2C2C30)

val GraphiteDeep = Color(0xFF0A0A0C)

private val LightColors = TuneColors(
    isDark = false,
    accent = Color(0xFF000000),
    onAccent = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    groupedBackground = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    separator = Color(0x4A3C3C43),
    fill = Color(0x1F767680),
    glassContainer = Color(0xFFFAFAFA).copy(alpha = 0.5f),
    dim = Color(0xFF29293A).copy(alpha = 0.23f),
    red = Color(0xFFFF3B30),
    green = Color(0xFF34C759)
)

private val DarkColors = TuneColors(
    isDark = true,
    accent = Color(0xFFFFFFFF),
    onAccent = Color(0xFF000000),
    background = Color(0xFF000000),
    groupedBackground = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    separator = Color(0x99545458),
    fill = Color(0x3D767680),
    glassContainer = Color(0xFF121212).copy(alpha = 0.4f),
    dim = Color(0xFF000000).copy(alpha = 0.5f),
    red = Color(0xFFFF453A),
    green = Color(0xFF30D158)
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
    largeTitle = style(34, 41, FontWeight.Bold, 0.2.sp),
    title1 = style(28, 34, FontWeight.Bold, 0.2.sp),
    title2 = style(22, 28, FontWeight.Bold, (-0.2).sp),
    title3 = style(20, 25, FontWeight.SemiBold, (-0.3).sp),
    headline = style(17, 22, FontWeight.SemiBold, (-0.4).sp),
    body = style(17, 22, FontWeight.Normal, (-0.4).sp),
    callout = style(16, 21, FontWeight.Normal, (-0.3).sp),
    subheadline = style(15, 20, FontWeight.Normal, (-0.2).sp),
    footnote = style(13, 18, FontWeight.Normal, (-0.1).sp),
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
