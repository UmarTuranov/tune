package app.tune.widget

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "WidgetSync"
private const val ART_SIZE_PX = 320
private const val DEBOUNCE_MS = 150L

/** What the widget shows of the player; null while nothing is queued. */
data class WidgetSnapshot(val title: String, val artist: String, val artwork: Uri?, val isPlaying: Boolean)

/**
 * Mirrors the player onto the Home screen widget. Runs in the playback service, so the
 * widget follows the music with Tune closed; when the service ends, the widget offers My wave.
 */
class WidgetSync(private val context: Context, private val player: Player, private val scope: CoroutineScope) {

    private val artDir = File(context.filesDir, "widget")
    private var pushJob: Job? = null
    private var artFor: Uri? = null
    private var artFile: File? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val relevant = events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_MEDIA_METADATA_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_TIMELINE_CHANGED
            )
            if (relevant) schedulePush()
        }
    }

    fun start() {
        player.addListener(listener)
        schedulePush()
    }

    /** [outlive] keeps running after the service's own scope is gone. */
    fun release(outlive: CoroutineScope) {
        player.removeListener(listener)
        pushJob?.cancel()
        outlive.launch { publish(null) }
    }

    private fun schedulePush() {
        pushJob?.cancel()
        pushJob = scope.launch {
            // A skip changes several things at once: one update for all of them.
            delay(DEBOUNCE_MS)
            val item = player.currentMediaItem
            val snapshot = item?.let {
                WidgetSnapshot(
                    title = it.mediaMetadata.title?.toString().orEmpty(),
                    artist = it.mediaMetadata.artist?.toString().orEmpty(),
                    artwork = it.mediaMetadata.artworkUri,
                    isPlaying = player.playWhenReady
                )
            }
            publish(snapshot)
        }
    }

    private suspend fun publish(snapshot: WidgetSnapshot?) {
        val art = snapshot?.artwork?.let { artworkFile(it) }
        runCatching {
            GlanceAppWidgetManager(context).getGlanceIds(TuneWidget::class.java).forEach { id ->
                updateAppWidgetState(context, id) { prefs -> WidgetState.write(prefs, snapshot, art) }
            }
            TuneWidget().updateAll(context)
        }.onFailure { Log.w(TAG, "Widget update failed", it) }
    }

    /** A small copy of the cover the widget can read without the network; one at a time. */
    private suspend fun artworkFile(uri: Uri): File? {
        if (uri == artFor) return artFile
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(ART_SIZE_PX)
            .allowHardware(false)
            .build()
        val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        val file = bitmap?.let { save(it) }
        artFor = uri
        artFile = file
        return file
    }

    private fun save(bitmap: Bitmap): File? = runCatching {
        artDir.mkdirs()
        artDir.listFiles()?.forEach { it.delete() }
        // A new name each time: the launcher would otherwise keep showing the old picture.
        File(artDir, "art-${System.currentTimeMillis()}.jpg").also { file ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        }
    }.getOrNull()
}
