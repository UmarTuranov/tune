package app.tune.ui.components

import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import app.tune.ui.theme.TuneTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.effect

/** Content under the top edge blurs and fades into the background, strongest at the very top. */
private const val EdgeMaskShader = """
uniform shader content;
uniform float2 size;
layout(color) uniform half4 tint;
uniform float tintStrength;

half4 main(float2 coord) {
    float t = clamp(coord.y / size.y, 0.0, 1.0);
    // Blur stays full through the bar, then dissolves; tint eases out over the whole height.
    float blurAlpha = 1.0 - smoothstep(0.45, 1.0, t);
    float tintAlpha = tintStrength * (1.0 - smoothstep(0.0, 1.0, t));
    half4 blurred = content.eval(coord) * blurAlpha;
    return blurred * (1.0 - tintAlpha) + tint * tintAlpha;
}"""

/** Stops of an ease-out curve, so the fallback gradient has no visible edge. */
private fun easedFade(color: Color, strength: Float): Brush {
    val stops = (0..10).map { i ->
        val t = i / 10f
        val eased = 1f - t * t * (3f - 2f * t)
        t to color.copy(alpha = strength * eased)
    }
    return Brush.verticalGradient(*stops.toTypedArray())
}

/**
 * iOS 26 scroll edge effect: a tall progressive blur with a soft tint behind the status bar
 * and toolbar. Older Android without runtime shaders gets an eased gradient instead.
 */
@Composable
fun ScrollEdgeEffect(backdrop: Backdrop, modifier: Modifier = Modifier) {
    val colors = TuneTheme.colors
    val height = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 112.dp

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Box(
            modifier
                .height(height)
                .background(easedFade(colors.background, 0.96f))
        )
        return
    }

    val tint = colors.background.toArgb()
    val strength = if (colors.isDark) 0.75f else 0.7f
    Box(
        modifier
            .height(height)
            .drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    blur(10.dp.toPx())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val shader = obtainRuntimeShader("ScrollEdgeMask", EdgeMaskShader).apply {
                            setFloatUniform("size", size.width, size.height)
                            setColorUniform("tint", tint)
                            setFloatUniform("tintStrength", strength)
                        }
                        effect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
                    }
                }
            )
    )
}
