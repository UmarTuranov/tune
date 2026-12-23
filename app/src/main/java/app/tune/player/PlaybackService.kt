package app.tune.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.tune.MainActivity
import app.tune.TuneApp
import app.tune.audio.EqualizerProcessor
import app.tune.audio.EqualizerState
import app.tune.widget.WidgetSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Keeps music playing in the background and shows the system media notification. */
class PlaybackService : MediaSessionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaSession? = null
    private var crossfader: Crossfader? = null
    private var playCounter: PlayCounter? = null
    private var widgetSync: WidgetSync? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as TuneApp
        val sound = app.sound
        val player = buildPlayer(sound.equalizer, isMain = true)
        playCounter = PlayCounter(player, scope) { songId ->
            scope.launch(Dispatchers.IO) { app.database.dao().recordPlay(songId, System.currentTimeMillis()) }
        }.also { it.start() }
        val volume = PlayerVolume(player)
        crossfader = Crossfader(
            main = player,
            volume = volume,
            createTail = { buildPlayer(sound.equalizer, isMain = false) },
            // Stopping at the end of a song needs that end, not a fade into the next one.
            fadeMs = {
                if (app.sleepTimer.mode.value == SleepMode.EndOfSong) 0 else sound.crossfadeSeconds.value * 1_000L
            },
            scope = scope
        ).also { it.start() }

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val smooth = SmoothPlayer(player, volume, scope)
        SleepTimerRunner(app.sleepTimer, player, smooth, scope).start()
        session = MediaSession.Builder(this, smooth)
            .setSessionActivity(openApp)
            .build()
        widgetSync = WidgetSync(this, smooth, scope).also { it.start() }
    }

    /** Only the main player owns audio focus; the crossfade tail would otherwise pause it. */
    private fun buildPlayer(equalizer: StateFlow<EqualizerState>, isMain: Boolean): ExoPlayer =
        ExoPlayer.Builder(this, EqualizerRenderersFactory(this, equalizer))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                isMain
            )
            .setHandleAudioBecomingNoisy(isMain)
            .setMediaSourceFactory(DefaultMediaSourceFactory(StreamHeaders.dataSourceFactory(this)))
            .build()

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        widgetSync?.release(outlive = (application as TuneApp).appScope)
        widgetSync = null
        crossfader?.release()
        crossfader = null
        playCounter?.release()
        playCounter = null
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}

/** Puts [EqualizerProcessor] into the audio sink; each player needs its own instance. */
@OptIn(UnstableApi::class)
private class EqualizerRenderersFactory(
    context: Context,
    private val equalizer: StateFlow<EqualizerState>
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(EqualizerProcessor(equalizer)))
            .build()
}
