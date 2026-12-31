package app.tune.youtube

import android.os.SystemClock
import app.tune.analytics.Analytics
import app.tune.player.BrokenPreview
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

private const val LINK_LIFETIME_MS = 60 * 60 * 1000L
private const val HANDOVER_TIMEOUT_MS = 3_000L

/** A song that breaks off again this soon is not worth another try on its own. */
private const val RESUME_COOLDOWN_MS = 15_000L

/** Listen to a YouTube song before saving it: the player streams it, nothing is downloaded. */
class YouTubePreview(
    private val catalog: YouTubeCatalog,
    private val player: PlayerController,
    private val scope: CoroutineScope
) {

    private class Link(val stream: Stream, val fetchedAt: Long)

    private val links = mutableMapOf<String, Link>()
    private var job: Job? = null
    private var current: YouTubeTrack? = null
    private var resumedAt: Long? = null

    /** The song whose link is being fetched, for a spinner on its row. */
    private val _loadingId = MutableStateFlow<String?>(null)
    val loadingId: StateFlow<String?> = _loadingId.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    init {
        scope.launch { player.brokenPreviews.collect(::resume) }
    }

    /** Starts the song; tapping the one already playing pauses or resumes it instead. */
    fun play(track: YouTubeTrack) {
        if (player.state.value.nowPlaying?.previewVideoId == track.videoId) return player.togglePlay()
        if (_loadingId.value == track.videoId) return
        start(track)
    }

    /** YouTube links die early at times: a fresh one carries on from where the song broke off. */
    private fun resume(broken: BrokenPreview) {
        val track = current?.takeIf { it.videoId == broken.videoId } ?: return
        // A song is already on its way: this one again or a newer pick.
        if (_loadingId.value != null) return
        links.remove(track.videoId)
        val now = SystemClock.elapsedRealtime()
        if (resumedAt?.let { now - it < RESUME_COOLDOWN_MS } == true) {
            _errors.tryEmit("Песня прервалась. Проверьте интернет")
            return
        }
        resumedAt = now
        start(track, broken)
    }

    private fun start(track: YouTubeTrack, broken: BrokenPreview? = null) {
        job?.cancel()
        _loadingId.value = track.videoId
        job = scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            val cached = cachedLink(track.videoId) != null
            val stream = runCatching { link(track.videoId) }.getOrNull()
            // A newer tap took over while this link was loading.
            if (_loadingId.value != track.videoId) return@launch
            if (broken != null && !isStillBroken(broken)) {
                _loadingId.value = null
                return@launch
            }
            if (stream == null) {
                _loadingId.value = null
                Analytics.streamFailed()
                _errors.tryEmit("Не удалось включить. Проверьте интернет")
                return@launch
            }
            StreamHeaders.put(stream.url, stream.headers)
            current = track
            player.playPreview(track, stream.url, broken?.positionMs ?: 0)
            Analytics.streamStarted(SystemClock.elapsedRealtime() - startedAt, cached)
            // Hand the spinner over to the player's own buffering state only once the player
            // has the song, so the row never flashes its idle look in between.
            withTimeoutOrNull(HANDOVER_TIMEOUT_MS) {
                player.state.first { it.nowPlaying?.previewVideoId == track.videoId }
            }
            if (_loadingId.value == track.videoId) _loadingId.value = null
        }
    }

    /** False once a tap on play has revived the song, or another one took its place. */
    private fun isStillBroken(broken: BrokenPreview): Boolean = with(player.state.value) {
        nowPlaying?.previewVideoId == broken.videoId && !isPlaying && !isBuffering
    }

    private suspend fun link(videoId: String): Stream {
        cachedLink(videoId)?.let { return it }
        return catalog.stream(videoId).also { links[videoId] = Link(it, System.currentTimeMillis()) }
    }

    private fun cachedLink(videoId: String): Stream? =
        links[videoId]?.takeIf { System.currentTimeMillis() - it.fetchedAt < LINK_LIFETIME_MS }?.stream
}
