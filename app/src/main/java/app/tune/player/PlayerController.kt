package app.tune.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.tune.data.Song
import app.tune.youtube.YouTubeTrack
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

private const val PREVIEW_PREFIX = "yt:"

/**------------------------------------------------------------------------------------------------
 * State
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class NowPlaying(
    val mediaId: String,
    val title: String,
    val artist: String,
    /** A file path for saved songs, a web address for previews. */
    val artworkPath: String?
) {
    val songId: Long get() = mediaId.toLongOrNull() ?: -1

    /** Set while a YouTube song plays without being saved. */
    val previewVideoId: String? get() = mediaId.removePrefix(PREVIEW_PREFIX).takeIf { it != mediaId }
}

@Immutable
data class PlayerState(
    val nowPlaying: NowPlaying? = null,
    val isPlaying: Boolean = false,
    /** Asked to play but still waiting for data, e.g. a stream on a slow network. */
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    /** 0 while unknown. */
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF
) {
    /** How much of the song has played, 0..1. An unknown length reads as the start, not the end. */
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** A streamed song that broke off at [positionMs]: the link died or the network went away. */
class BrokenPreview(val videoId: String, val positionMs: Long)

/**------------------------------------------------------------------------------------------------
 * Controller
 *-----------------------------------------------------------------------------------------------*/

/** UI-side handle to [PlaybackService]: sends commands and mirrors the player's state. */
class PlayerController(
    private val context: Context,
    private val scope: CoroutineScope
) {

    private val prefs = context.getSharedPreferences("player", Context.MODE_PRIVATE)
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _brokenPreviews = MutableSharedFlow<BrokenPreview>(extraBufferCapacity = 1)
    val brokenPreviews: SharedFlow<BrokenPreview> = _brokenPreviews.asSharedFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) {
                saveModes(player)
            }
            publish(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            // On pause it can wait: play prepares the song anew and lands here again if need be.
            if (controller?.playWhenReady != true) return
            val videoId = state.value.nowPlaying?.previewVideoId ?: return
            _brokenPreviews.tryEmit(BrokenPreview(videoId, state.value.positionMs))
        }
    }

    fun connect() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                val connected = future.get()
                controller = connected
                restoreModes(connected)
                connected.addListener(listener)
                publish(connected)
                pending.forEach { it(connected) }
                pending.clear()
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    /** [forceShuffle] turns shuffle on; otherwise the mode the user picked stays as it is. */
    fun play(queue: List<Song>, startIndex: Int = 0, forceShuffle: Boolean = false) = withController { player ->
        if (forceShuffle) player.shuffleModeEnabled = true
        val start = if (forceShuffle) queue.indices.random() else startIndex
        player.setMediaItems(queue.map { it.toMediaItem() }, start, 0L)
        player.prepare()
        player.play()
    }

    /** Plays a YouTube song from the web, alone, without adding it to the library. */
    fun playPreview(track: YouTubeTrack, streamUrl: String, startMs: Long) = withController { player ->
        val item = MediaItem.Builder()
            .setMediaId(PREVIEW_PREFIX + track.videoId)
            .setUri(streamUrl)
            .setMediaMetadata(metadata(track.title, track.artist, track.durationMs, Uri.parse(track.thumbnailUrl)))
            .build()
        player.setMediaItem(item, startMs)
        player.prepare()
        player.play()
    }

    /** Goes by intent, not by sound: a song still buffering counts as playing, so a tap pauses it. */
    fun togglePlay() = withController {
        when {
            it.playbackState == Player.STATE_ENDED -> {
                it.seekTo(0)
                it.play()
            }
            // Stopped by an error: it still "wants" to play, but only a new prepare starts it.
            it.playbackState == Player.STATE_IDLE -> {
                it.prepare()
                it.play()
            }
            it.playWhenReady -> it.pause()
            else -> it.play()
        }
    }

    /** Songs in the queue; 0 when the service started afresh, e.g. from the widget. */
    suspend fun queueSize(): Int = suspendCancellableCoroutine { continuation ->
        withController { continuation.resume(it.mediaItemCount) }
    }

    fun next() = withController { it.seekToNextMediaItem() }

    fun previous() = withController {
        if (it.currentPosition > RESTART_THRESHOLD_MS) it.seekTo(0) else it.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) = withController {
        it.seekTo(positionMs)
        _state.update { state -> state.copy(positionMs = positionMs) }
    }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    private fun restoreModes(player: Player) {
        player.shuffleModeEnabled = prefs.getBoolean(KEY_SHUFFLE, false)
        player.repeatMode = prefs.getInt(KEY_REPEAT, Player.REPEAT_MODE_OFF)
    }

    private fun saveModes(player: Player) {
        prefs.edit()
            .putBoolean(KEY_SHUFFLE, player.shuffleModeEnabled)
            .putInt(KEY_REPEAT, player.repeatMode)
            .apply()
    }

    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playNext(song: Song) = withController {
        val index = if (it.mediaItemCount == 0) 0 else it.currentMediaItemIndex + 1
        it.addMediaItem(index, song.toMediaItem())
        if (it.mediaItemCount == 1) {
            it.prepare()
            it.play()
        }
    }

    /** Drops a deleted song from the queue so the player never opens a missing file. */
    fun remove(songId: Long) = withController { player ->
        (player.mediaItemCount - 1 downTo 0)
            .filter { player.getMediaItemAt(it).mediaId == songId.toString() }
            .forEach { player.removeMediaItem(it) }
    }

    private fun withController(action: (MediaController) -> Unit) {
        val current = controller
        if (current != null) {
            action(current)
        } else {
            pending += action
            connect()
        }
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        _state.value = PlayerState(
            nowPlaying = item?.let {
                NowPlaying(
                    mediaId = it.mediaId,
                    title = it.mediaMetadata.title?.toString().orEmpty(),
                    artist = it.mediaMetadata.artist?.toString().orEmpty(),
                    artworkPath = it.mediaMetadata.artworkUri?.let { uri ->
                        if (uri.scheme == "file") uri.path else uri.toString()
                    }
                )
            },
            isPlaying = player.isPlaying,
            isBuffering = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.knownDurationMs(),
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode
        )
        trackProgress(player)
    }

    private fun trackProgress(player: Player) {
        progressJob?.cancel()
        if (!player.isPlaying) return
        progressJob = scope.launch {
            while (isActive) {
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition,
                        durationMs = player.knownDurationMs()
                    )
                }
                delay(PROGRESS_TICK_MS)
            }
        }
    }

    /** Until the player has read the length from the audio, the one from the song's details. */
    @OptIn(UnstableApi::class)
    private fun Player.knownDurationMs(): Long =
        duration.takeIf { it > 0 } ?: currentMediaItem?.mediaMetadata?.durationMs ?: 0

    private fun Song.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.fromFile(File(filePath)))
            .setMediaMetadata(metadata(title, artist, durationMs, artworkPath?.let { Uri.fromFile(File(it)) }))
            .build()

    @OptIn(UnstableApi::class)
    private fun metadata(title: String, artist: String, durationMs: Long, artwork: Uri?): MediaMetadata =
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setDurationMs(durationMs.takeIf { it > 0 })
            .setArtworkUri(artwork)
            .build()

    private companion object {
        const val RESTART_THRESHOLD_MS = 3_000L
        const val PROGRESS_TICK_MS = 250L
        const val KEY_SHUFFLE = "shuffle"
        const val KEY_REPEAT = "repeat"
    }
}
