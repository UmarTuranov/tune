package app.tune.ui.glass

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import app.tune.ui.theme.TuneTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/** Below Android 12 there is no blur, so glass needs a denser tint to stay readable. */
val isGlassBlurSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

fun Color.forGlass(): Color = if (isGlassBlurSupported) this else copy(alpha = 0.92f)

/**------------------------------------------------------------------------------------------------
 * Static glass surface
 *-----------------------------------------------------------------------------------------------*/

/**
 * True when the backdrop under overlays is already blurred (the player's cover):
 * glass then skips its own blur and lens, which would be invisible but cost every frame.
 */
val LocalBackdropPreBlurred = staticCompositionLocalOf { false }

/** Frosted, refracting glass for panels that don't react to touch: mini player, sheets, dialogs. */
@Composable
fun Modifier.glass(
    backdrop: Backdrop,
    shape: () -> Shape = { Capsule() },
    blurRadius: Dp = 12.dp,
    refraction: Dp = 16.dp,
    tint: Color = TuneTheme.colors.glassContainer,
    shadow: Boolean = true
): Modifier {
    val isDark = TuneTheme.colors.isDark
    val preBlurred = LocalBackdropPreBlurred.current
    return drawBackdrop(
        backdrop = backdrop,
        shape = shape,
        effects = {
            colorControls(brightness = if (isDark) 0f else 0.1f, saturation = 1.6f)
            if (!preBlurred) {
                blur(blurRadius.toPx())
                lens(refraction.toPx(), refraction.toPx() * 2f)
            }
        },
        highlight = { Highlight.Default.copy(alpha = if (isDark) 0.6f else 1f) },
        shadow = if (shadow) ({ Shadow(radius = 20.dp, color = Color.Black.copy(alpha = 0.12f)) }) else null,
        onDrawSurface = { drawRect(tint.forGlass()) }
    )
}

/**------------------------------------------------------------------------------------------------
 * Liquid button
 *-----------------------------------------------------------------------------------------------*/

/** Glass button that stretches toward the finger and lights up under it, like iOS 26 controls. */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = TuneTheme.colors.glassContainer,
    height: Dp = 48.dp,
    horizontalPadding: Dp = 16.dp,
    refractive: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val animationScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val interactiveHighlight = remember(animationScope) { InteractiveHighlight(animationScope) }

    Row(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    if (refractive) {
                        blur(2.dp.toPx())
                        lens(12.dp.toPx(), 24.dp.toPx())
                    }
                },
                layerBlock = {
                    val width = size.width
                    val heightPx = size.height
                    val progress = interactiveHighlight.pressProgress
                    val scale = lerp(1f, 1f + 4.dp.toPx() / heightPx, progress)

                    val maxOffset = size.minDimension
                    val offset = interactiveHighlight.offset
                    translationX = maxOffset * tanh(0.05f * offset.x / maxOffset)
                    translationY = maxOffset * tanh(0.05f * offset.y / maxOffset)

                    val maxDragScale = 4.dp.toPx() / heightPx
                    val angle = atan2(offset.y, offset.x)
                    scaleX = scale + maxDragScale * abs(cos(angle) * offset.x / size.maxDimension) *
                        (width / heightPx).fastCoerceAtMost(1f)
                    scaleY = scale + maxDragScale * abs(sin(angle) * offset.y / size.maxDimension) *
                        (heightPx / width).fastCoerceAtMost(1f)
                },
                onDrawSurface = {
                    if (tint.isSpecified) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.8f))
                    } else {
                        drawRect(surfaceColor.forGlass())
                    }
                }
            )
            .clickable(interactionSource = null, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .then(interactiveHighlight.modifier)
            .then(interactiveHighlight.gestureModifier)
            .height(height)
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Round glass icon button, the iOS 26 toolbar look.
 * [refractive] off skips blur and lens: over an already blurred backdrop they are
 * invisible but cost a shader pass every frame.
 */
@Composable
fun LiquidIconButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = TuneTheme.colors.glassContainer,
    refractive: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    LiquidButton(
        onClick = onClick,
        backdrop = backdrop,
        tint = tint,
        surfaceColor = surfaceColor,
        refractive = refractive,
        height = size,
        horizontalPadding = 0.dp,
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center, content = content)
    }
}
