package app.tune.ui.player

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SampleSize = 48
private const val BlurRadius = 5
private const val BlurPasses = 3

/**
 * Cover blurred once per song. A tiny image blurred on the CPU and stretched with
 * bilinear filtering looks like a huge blur, yet costs nothing to draw every frame,
 * unlike a live RenderEffect that glass on top would force to re-run.
 */
@Composable
fun rememberBlurredArtwork(path: String?): State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, path) {
        value = path?.let { runCatching { loadBlurred(context, it) }.getOrNull() }
    }
}

private suspend fun loadBlurred(context: Context, path: String): ImageBitmap? {
    val request = ImageRequest.Builder(context)
        .data(path)
        .size(SampleSize)
        .allowHardware(false)
        .build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
    return withContext(Dispatchers.Default) {
        val small = Bitmap.createScaledBitmap(result.image.toBitmap(), SampleSize, SampleSize, true)
        boxBlur(small).asImageBitmap()
    }
}

/** Repeated box blur approximates a gaussian; on 48×48 pixels it takes well under a millisecond. */
private fun boxBlur(source: Bitmap): Bitmap {
    val width = source.width
    val height = source.height
    var pixels = IntArray(width * height).also { source.getPixels(it, 0, width, 0, 0, width, height) }
    repeat(BlurPasses) {
        pixels = blurPass(pixels, width, height, horizontal = true)
        pixels = blurPass(pixels, width, height, horizontal = false)
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

private fun blurPass(input: IntArray, width: Int, height: Int, horizontal: Boolean): IntArray {
    val output = IntArray(input.size)
    val lines = if (horizontal) height else width
    val length = if (horizontal) width else height
    for (line in 0 until lines) {
        for (i in 0 until length) {
            var r = 0
            var g = 0
            var b = 0
            var count = 0
            for (k in -BlurRadius..BlurRadius) {
                val j = (i + k).coerceIn(0, length - 1)
                val pixel = input[if (horizontal) line * width + j else j * width + line]
                r += pixel shr 16 and 0xFF
                g += pixel shr 8 and 0xFF
                b += pixel and 0xFF
                count++
            }
            val index = if (horizontal) line * width + i else i * width + line
            output[index] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
        }
    }
    return output
}
