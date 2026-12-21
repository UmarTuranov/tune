package app.tune.player

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val WATCH_TICK_MS = 100L
private const val PREROLL_MS = 1_500L
private const val MIN_LEAD_MS = 300L
private const val FADE_FRAME_MS = 30L

/**
 * Overlaps the end of a song with the start of the next one.
 *
 * ExoPlayer plays one item at a time, so a hidden [tail] player takes over the last
 * seconds of the current song while [main], the one the media session shows, already
 * moves on to the next song and fades in. The session never sees the tail player.
 */
class Crossfader(
    private val main: ExoPlayer,
    private val volume: PlayerVolume,
    private val createTail: () -> ExoPlayer,
    private val fadeMs: () -> Long,
    private val scope: CoroutineScope
) {

    private var tail: ExoPlayer? = null
    private var watchJob: Job? = null
    private var fadeJob: Job? = null
    private var expectingOwnSeek = false

    /** Pausing or seeking by hand cancels the fade: the old song's tail must not keep playing. */
    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) cancel()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK) return
            if (expectingOwnSeek) expectingOwnSeek = false else cancel()
        }
    }

    fun start() {
        main.addListener(listener)
        watchJob = scope.launch {
            while (isActive) {
                delay(WATCH_TICK_MS)
                if (fadeJob == null) maybeStartFade()
            }
        }
    }

    fun release() {
        watchJob?.cancel()
        cancel()
        main.removeListener(listener)
    }

    private fun maybeStartFade() {
        val fade = fadeMs()
        val duration = main.duration
        val canFade = fade > 0 &&
            main.isPlaying &&
            main.hasNextMediaItem() &&
            main.repeatMode != Player.REPEAT_MODE_ONE &&
            duration != C.TIME_UNSET &&
            duration >= fade * 3
        if (!canFade) return
        // Start only shortly before the fade point; a seek right into it plays the usual way.
        val untilFade = duration - fade - main.currentPosition
        if (untilFade in MIN_LEAD_MS..PREROLL_MS) {
            fadeJob = scope.launch { crossfade(switchAtMs = duration - fade, fadeMs = fade) }
        }
    }

    private suspend fun crossfade(switchAtMs: Long, fadeMs: Long) {
        try {
            val item = main.currentMediaItem ?: return
            val tailPlayer = createTail().also { tail = it }
            tailPlayer.setMediaItem(item, switchAtMs)
            tailPlayer.prepare()

            while (main.currentPosition < switchAtMs) {
                delay((switchAtMs - main.currentPosition).coerceIn(5, 50))
            }

            tailPlayer.play()
            volume.crossfade = 0f
            expectingOwnSeek = true
            main.seekToNextMediaItem()

            val startedAt = SystemClock.elapsedRealtime()
            do {
                val progress = ((SystemClock.elapsedRealtime() - startedAt).toFloat() / fadeMs).coerceAtMost(1f)
                // Equal-power curves keep the loudness steady through the middle of the fade.
                volume.crossfade = sin(progress * PI / 2).toFloat()
                // A pause fading out mid-crossfade must take the tail down with it.
                tailPlayer.volume = cos(progress * PI / 2).toFloat() * volume.transport
                delay(FADE_FRAME_MS)
            } while (progress < 1f)
        } finally {
            tail?.release()
            tail = null
            volume.crossfade = 1f
            fadeJob = null
        }
    }

    private fun cancel() {
        fadeJob?.cancel()
    }
}
