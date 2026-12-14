package app.tune.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.tune.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**------------------------------------------------------------------------------------------------
 * State
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class NowPlaying(
    val songId: Long,
    val title: String,
    val artist: String,
    val artworkPath: String?
)

@Immutable
data class PlayerState(
    val nowPlaying: NowPlaying? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF
)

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

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) {
                saveModes(player)
            }
            publish(player)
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

    fun togglePlay() = withController { if (it.isPlaying) it.pause() else it.play() }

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
                    songId = it.mediaId.toLongOrNull() ?: -1,
                    title = it.mediaMetadata.title?.toString().orEmpty(),
                    artist = it.mediaMetadata.artist?.toString().orEmpty(),
                    artworkPath = it.mediaMetadata.artworkUri?.path
                )
            },
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.takeIf { it > 0 } ?: 0,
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
                        durationMs = player.duration.takeIf { d -> d > 0 } ?: it.durationMs
                    )
                }
                delay(PROGRESS_TICK_MS)
            }
        }
    }

    private fun Song.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.fromFile(File(filePath)))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setArtworkUri(artworkPath?.let { Uri.fromFile(File(it)) })
                    .build()
            )
            .build()

    private companion object {
        const val RESTART_THRESHOLD_MS = 3_000L
        const val PROGRESS_TICK_MS = 250L
        const val KEY_SHUFFLE = "shuffle"
        const val KEY_REPEAT = "repeat"
    }
}
