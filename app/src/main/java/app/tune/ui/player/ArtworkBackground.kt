package app.tune.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val ColorChangeMillis = 900
private val Scrim = Color.Black.copy(alpha = 0.18f)

/** One soft color spot drifting along its own slow Lissajous curve; speeds in radians per second. */
private class Blob(val speedX: Float, val speedY: Float, val phase: Float, val radius: Float)

private val blobs = listOf(
    Blob(speedX = 0.33f, speedY = 0.21f, phase = 0f, radius = 0.85f),
    Blob(speedX = 0.18f, speedY = 0.30f, phase = 2.1f, radius = 0.75f),
    Blob(speedX = 0.27f, speedY = 0.15f, phase = 4.2f, radius = 0.8f),
    Blob(speedX = 0.15f, speedY = 0.24f, phase = 5.3f, radius = 0.7f)
)

/**
 * Living background in the cover's colors, like Apple Music: soft spots drift while
 * the song plays, freeze on pause and flow into the next song's colors.
 * Only the draw phase reads the clock, so the drift never recomposes anything.
 */
@Composable
fun ArtworkBackground(colors: ArtworkColors, isPlaying: Boolean, modifier: Modifier = Modifier) {
    val base by animateColorAsState(colors.base, tween(ColorChangeMillis), label = "base")
    val blobColors = colors.blobs.mapIndexed { index, color ->
        animateColorAsState(color, tween(ColorChangeMillis), label = "blob-$index")
    }
    val time = rememberDriftTime(running = isPlaying)

    Spacer(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(base)
                blobs.forEachIndexed { index, blob ->
                    drawBlob(blob, blobColors[index].value, time.floatValue)
                }
                drawRect(Scrim)
            }
    )
}

private fun DrawScope.drawBlob(blob: Blob, color: Color, time: Float) {
    val center = Offset(
        x = size.width * (0.5f + 0.4f * sin(blob.speedX * time + blob.phase)),
        y = size.height * (0.5f + 0.4f * cos(blob.speedY * time + blob.phase))
    )
    val radius = max(size.width, size.height) * blob.radius * (1f + 0.08f * sin(time * 0.3f + blob.phase))
    drawCircle(
        brush = Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius),
        radius = radius,
        center = center
    )
}

/** Seconds of playback, advanced every frame only while [running]. */
@Composable
private fun rememberDriftTime(running: Boolean): FloatState {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                time.floatValue += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }
    return time
}
