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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val WATCH_TICK_MS = 100L
private const val PREROLL_MS = 2_500L
private const val MIN_LEAD_MS = 500L
private const val FADE_FRAME_MS = 30L
private const val POLL_MS = 10L
private const val HANDOFF_MS = 300L
private const val START_TIMEOUT_MS = 1_000L
private const val MAX_LAG_MS = 250L
private const val INITIAL_START_DELAY_MS = 150L
private const val MAX_START_DELAY_MS = 800L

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

    /**
     * How far [main] has moved on by the time a freshly started tail is heard: polling
     * jitter plus the phone's audio start-up. Learned from each crossfade, so the tail
     * starts that much ahead and both play the same moment when they swap.
     */
    private var startDelayMs = INITIAL_START_DELAY_MS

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
        // Start only shortly before the handoff; a seek right into it plays the usual way.
        val handoffAt = duration - fade - HANDOFF_MS
        val untilHandoff = handoffAt - main.currentPosition
        if (untilHandoff in MIN_LEAD_MS..PREROLL_MS) {
            fadeJob = scope.launch { crossfade(handoffAt = handoffAt, fadeMs = fade) }
        }
    }

    /**
     * Three steps, so the music never stops: the tail starts the old song's end muted
     * while [main] still plays it; once the tail is audibly running the two swap over
     * [HANDOFF_MS]; only then does the now silent [main] jump to the next song and fade in.
     * Phones start a new audio track at different speeds, so each step waits for the
     * previous one instead of trusting a timer; a tail that is too late cancels the fade
     * and the song changes the usual way.
     */
    private suspend fun crossfade(handoffAt: Long, fadeMs: Long) {
        try {
            val item = main.currentMediaItem ?: return
            val tailPlayer = createTail().also { tail = it }
            val headStart = startDelayMs
            tailPlayer.volume = 0f
            tailPlayer.setMediaItem(item, handoffAt + headStart)
            tailPlayer.prepare()

            waitUntil { main.currentPosition >= handoffAt }
            if (tailPlayer.playbackState != Player.STATE_READY) return
            tailPlayer.play()
            val running = waitUntil(START_TIMEOUT_MS) {
                tailPlayer.isPlaying && tailPlayer.currentPosition > handoffAt + headStart
            }
            val lag = main.currentPosition - tailPlayer.currentPosition
            if (running) learnStartDelay(measured = headStart + lag)
            // Far behind, the swap would audibly jump back: better no crossfade at all.
            if (!running || abs(lag) > MAX_LAG_MS) return

            ramp(HANDOFF_MS) { progress ->
                volume.crossfade = cos(progress * PI / 2).toFloat()
                tailPlayer.volume = sin(progress * PI / 2).toFloat() * volume.transport
            }

            expectingOwnSeek = true
            main.seekToNextMediaItem()
            ramp(fadeMs) { progress ->
                // Equal-power curves keep the loudness steady through the middle of the fade.
                volume.crossfade = sin(progress * PI / 2).toFloat()
                // A pause fading out mid-crossfade must take the tail down with it.
                tailPlayer.volume = cos(progress * PI / 2).toFloat() * volume.transport
            }
        } finally {
            tail?.release()
            tail = null
            volume.crossfade = 1f
            fadeJob = null
        }
    }

    private fun learnStartDelay(measured: Long) {
        startDelayMs = ((startDelayMs + measured) / 2).coerceIn(0, MAX_START_DELAY_MS)
    }

    /** Polls [condition] every few milliseconds; false if [timeoutMs] runs out first. */
    private suspend fun waitUntil(timeoutMs: Long? = null, condition: () -> Boolean): Boolean {
        val deadline = timeoutMs?.let { SystemClock.elapsedRealtime() + it }
        while (!condition()) {
            if (deadline != null && SystemClock.elapsedRealtime() >= deadline) return false
            delay(POLL_MS)
        }
        return true
    }

    private suspend fun ramp(durationMs: Long, apply: (progress: Float) -> Unit) {
        val startedAt = SystemClock.elapsedRealtime()
        do {
            val progress = ((SystemClock.elapsedRealtime() - startedAt).toFloat() / durationMs).coerceAtMost(1f)
            apply(progress)
            delay(FADE_FRAME_MS)
        } while (progress < 1f)
    }

    private fun cancel() {
        fadeJob?.cancel()
    }
}
