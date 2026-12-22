package app.tune.youtube

import android.os.SystemClock
import app.tune.analytics.Analytics
import app.tune.player.PlayerController
import app.tune.player.StreamHeaders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Long enough for an intro and a verse: the preview opens near the first chorus. */
private const val CHORUS_FRACTION = 0.3
private const val MIN_SKIP_DURATION_MS = 90_000L
private const val LINK_LIFETIME_MS = 60 * 60 * 1000L
private const val HANDOVER_TIMEOUT_MS = 3_000L

/** Listen to a YouTube song before saving it: the player streams it, nothing is downloaded. */
class YouTubePreview(
    private val catalog: YouTubeCatalog,
    private val player: PlayerController,
    private val scope: CoroutineScope
) {

    private class Link(val stream: Stream, val fetchedAt: Long)

    private val links = mutableMapOf<String, Link>()
    private var job: Job? = null

    /** The song whose link is being fetched, for a spinner on its row. */
    private val _loadingId = MutableStateFlow<String?>(null)
    val loadingId: StateFlow<String?> = _loadingId.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    /** Starts the song; tapping the one already playing pauses or resumes it instead. */
    fun play(track: YouTubeTrack) {
        if (player.state.value.nowPlaying?.previewVideoId == track.videoId) return player.togglePlay()
        if (_loadingId.value == track.videoId) return
        job?.cancel()
        _loadingId.value = track.videoId
        job = scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            val cached = cachedLink(track.videoId) != null
            val stream = runCatching { link(track.videoId) }.getOrNull()
            // A newer tap took over while this link was loading.
            if (_loadingId.value != track.videoId) return@launch
            if (stream == null) {
                _loadingId.value = null
                Analytics.streamFailed()
                _errors.tryEmit("Не удалось включить. Проверьте интернет")
                return@launch
            }
            StreamHeaders.put(stream.url, stream.headers)
            player.playPreview(track, stream.url, startPosition(track.durationMs))
            Analytics.streamStarted(SystemClock.elapsedRealtime() - startedAt, cached)
            // Hand the spinner over to the player's own buffering state only once the player
            // has the song, so the row never flashes its idle look in between.
            withTimeoutOrNull(HANDOVER_TIMEOUT_MS) {
                player.state.first { it.nowPlaying?.previewVideoId == track.videoId }
            }
            if (_loadingId.value == track.videoId) _loadingId.value = null
        }
    }

    private suspend fun link(videoId: String): Stream {
        cachedLink(videoId)?.let { return it }
        return catalog.stream(videoId).also { links[videoId] = Link(it, System.currentTimeMillis()) }
    }

    private fun cachedLink(videoId: String): Stream? =
        links[videoId]?.takeIf { System.currentTimeMillis() - it.fetchedAt < LINK_LIFETIME_MS }?.stream

    private fun startPosition(durationMs: Long): Long =
        if (durationMs < MIN_SKIP_DURATION_MS) 0 else (durationMs * CHORUS_FRACTION).toLong() / 1000 * 1000
}
