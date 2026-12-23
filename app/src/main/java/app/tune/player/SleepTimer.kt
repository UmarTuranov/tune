package app.tune.player

import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import app.tune.analytics.Analytics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** How long the music takes to fade away when the timer runs out. */
private const val SLEEP_FADE_MS = 20_000L

/** At the end of a song the fade fits into its last seconds. */
private const val END_OF_SONG_FADE_MS = 8_000L
private const val END_WATCH_MS = 200L

/** The pause lands this long before the end, so the next song never starts. */
private const val END_MARGIN_MS = 1_000L

/**------------------------------------------------------------------------------------------------
 * Timer
 *-----------------------------------------------------------------------------------------------*/

@Immutable
sealed interface SleepMode {
    data object Off : SleepMode
    data class At(val endsAt: Long) : SleepMode
    data object EndOfSong : SleepMode
}

/** What the person set; [SleepTimerRunner] in the playback service carries it out. */
class SleepTimer {

    private val _mode = MutableStateFlow<SleepMode>(SleepMode.Off)
    val mode: StateFlow<SleepMode> = _mode.asStateFlow()

    fun start(minutes: Int) {
        _mode.value = SleepMode.At(System.currentTimeMillis() + minutes * 60_000L)
        Analytics.sleepTimer(minutes.toString())
    }

    fun stopAtEndOfSong() {
        _mode.value = SleepMode.EndOfSong
        Analytics.sleepTimer("end_of_song")
    }

    fun cancel() {
        _mode.value = SleepMode.Off
    }
}

/**------------------------------------------------------------------------------------------------
 * Runner
 *-----------------------------------------------------------------------------------------------*/

/**
 * Fades the music out and pauses it when the timer runs out. Lives in the playback
 * service, so it works with Tune closed. Cancelling the timer mid-fade brings the sound back.
 */
class SleepTimerRunner(
    private val timer: SleepTimer,
    private val player: ExoPlayer,
    private val smooth: SmoothPlayer,
    private val scope: CoroutineScope
) {

    fun start() {
        scope.launch {
            timer.mode.collectLatest { mode ->
                when (mode) {
                    SleepMode.Off -> Unit
                    is SleepMode.At -> {
                        delay((mode.endsAt - System.currentTimeMillis() - SLEEP_FADE_MS).coerceAtLeast(0))
                        fadeAndPause(mode, SLEEP_FADE_MS)
                    }
                    SleepMode.EndOfSong -> {
                        while (remainingMs() > END_OF_SONG_FADE_MS + END_MARGIN_MS) delay(END_WATCH_MS)
                        fadeAndPause(mode, (remainingMs() - END_MARGIN_MS).coerceAtLeast(END_WATCH_MS))
                    }
                }
            }
        }
    }

    private suspend fun fadeAndPause(mode: SleepMode, fadeMs: Long) {
        if (!player.playWhenReady) {
            timer.cancel()
            return
        }
        try {
            smooth.pause(fadeMs)
            delay(fadeMs)
            timer.cancel()
        } catch (cancelled: CancellationException) {
            // The timer was turned off or reset while fading: the music stays.
            // The service closing cancels too, and then the timer is as it was.
            if (timer.mode.value != mode) smooth.play()
            throw cancelled
        }
    }

    /** Time left in the current song; large while its length is unknown or it is paused. */
    private fun remainingMs(): Long {
        val duration = player.duration
        if (duration == C.TIME_UNSET || !player.isPlaying) return Long.MAX_VALUE
        return duration - player.currentPosition
    }
}
