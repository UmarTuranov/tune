package app.tune.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TICK_MS = 1_000L
private const val COUNT_AFTER_MS = 30_000L

/**
 * Counts a play once a song has really been listened to: 30 seconds, or half of a
 * shorter one. Skipping on after a few seconds is not a play. Lives in the service,
 * so plays in the background count too.
 */
class PlayCounter(
    private val player: Player,
    private val scope: CoroutineScope,
    private val onPlayed: (songId: Long) -> Unit
) {

    private var listenedMs = 0L
    private var counted = false
    private var tickJob: Job? = null

    /** Every new item starts from zero, a repeat of the same song included. */
    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            listenedMs = 0
            counted = false
        }
    }

    fun start() {
        player.addListener(listener)
        tickJob = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                tick()
            }
        }
    }

    fun release() {
        tickJob?.cancel()
        player.removeListener(listener)
    }

    private fun tick() {
        if (counted || !player.isPlaying) return
        listenedMs += TICK_MS
        val duration = player.duration.takeIf { it > 0 } ?: return
        if (listenedMs < minOf(COUNT_AFTER_MS, duration / 2)) return
        counted = true
        player.currentMediaItem?.mediaId?.toLongOrNull()?.let(onPlayed)
    }
}
