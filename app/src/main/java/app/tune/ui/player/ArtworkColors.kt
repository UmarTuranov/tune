package app.tune.ui.player

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import app.tune.ui.components.placeholderColor
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SampleSize = 96
private const val MaxBaseBrightness = 0.3f

/** The cover's deep color, toned down so white text stays readable on top of it. */
@Immutable
data class ArtworkColors(val base: Color)

/** Color of the cover, or of the title's placeholder sleeve when the song has none. */
@Composable
fun rememberArtworkColors(path: String?, seed: String): State<ArtworkColors> {
    val context = LocalContext.current
    val fallback = fallbackColors(seed)
    return produceState(fallback, path, seed) {
        value = path?.let { runCatching { loadColors(context, it) }.getOrNull() } ?: fallback
    }
}

private suspend fun loadColors(context: Context, path: String): ArtworkColors? {
    val request = ImageRequest.Builder(context)
        .data(path)
        .size(SampleSize)
        .allowHardware(false)
        .build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
    return withContext(Dispatchers.Default) {
        val palette = Palette.from(result.image.toBitmap()).maximumColorCount(16).generate()
        val dominant = palette.dominantSwatch?.rgb ?: return@withContext null
        val base = palette.darkMutedSwatch?.rgb ?: palette.darkVibrantSwatch?.rgb ?: dominant
        ArtworkColors(base = Color(base).toned(MaxBaseBrightness))
    }
}

private fun fallbackColors(seed: String): ArtworkColors {
    return ArtworkColors(base = placeholderColor(seed).toned(MaxBaseBrightness))
}

/** Caps brightness and lifts saturation a little, so dark colors don't turn muddy gray. */
private fun Color.toned(maxBrightness: Float): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(toArgb(), hsv)
    hsv[1] = (hsv[1] * 1.15f).coerceAtMost(1f)
    hsv[2] = hsv[2].coerceAtMost(maxBrightness)
    return Color(AndroidColor.HSVToColor(hsv))
}
