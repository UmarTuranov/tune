package app.tune.player

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAUSE_FADE_MS = 250L
private const val PLAY_FADE_MS = 400L
private const val FRAME_MS = 16L

/**------------------------------------------------------------------------------------------------
 * Volume
 *-----------------------------------------------------------------------------------------------*/

/** The main player's one volume, shared by the crossfade and the pause/play fades. */
class PlayerVolume(private val player: ExoPlayer) {

    var crossfade = 1f
        set(value) {
            field = value
            apply()
        }

    var transport = 1f
        set(value) {
            field = value
            apply()
        }

    private fun apply() {
        player.volume = crossfade * transport
    }
}

/**------------------------------------------------------------------------------------------------
 * Player
 *-----------------------------------------------------------------------------------------------*/

/**
 * What the media session controls: pause fades the sound out before stopping and
 * play fades it in, from the app, the notification and headphone buttons alike.
 * Unplugged headphones and lost audio focus still stop at once, inside ExoPlayer.
 */
@OptIn(UnstableApi::class)
class SmoothPlayer(
    private val player: ExoPlayer,
    private val volume: PlayerVolume,
    private val scope: CoroutineScope
) : ForwardingPlayer(player) {

    private var fadeJob: Job? = null

    /** True while a pause fades out: to everyone watching, the player has already paused. */
    private var pausing = false

    override fun play() {
        fadeJob?.cancel()
        pausing = false
        // A pause that is still fading out just turns back up from where it is.
        if (!player.playWhenReady) volume.transport = 0f
        super.play()
        fadeJob = scope.launch { fadeTo(1f, PLAY_FADE_MS) }
    }

    override fun pause() = pause(PAUSE_FADE_MS)

    /** A pause with a fade of [fadeMs]; the sleep timer takes a long one. */
    fun pause(fadeMs: Long) {
        if (pausing || !player.playWhenReady) return
        fadeJob?.cancel()
        pausing = true
        fadeJob = scope.launch {
            fadeTo(0f, fadeMs)
            pausing = false
            super.pause()
            // Back to full, or a resume from inside ExoPlayer (audio focus regained) would be silent.
            volume.transport = 1f
        }
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) play() else pause()
    }

    override fun getPlayWhenReady(): Boolean = !pausing && super.getPlayWhenReady()

    override fun isPlaying(): Boolean = !pausing && super.isPlaying()

    override fun release() {
        fadeJob?.cancel()
        super.release()
    }

    private suspend fun fadeTo(target: Float, durationMs: Long) {
        val start = volume.transport
        val steps = (durationMs / FRAME_MS).coerceAtLeast(1)
        for (step in 1..steps) {
            val progress = step.toFloat() / steps
            // Ease-out: the ear hears loudness logarithmically, so a linear ramp sounds abrupt.
            val eased = 1f - (1f - progress) * (1f - progress)
            volume.transport = start + (target - start) * eased
            delay(FRAME_MS)
        }
        volume.transport = target
    }
}
