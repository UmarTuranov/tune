package app.tune.youtube

import androidx.compose.runtime.Immutable
import app.tune.convert.Converter
import app.tune.convert.TrackMetadata
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val MIN_DURATION_MS = 60_000L
private const val MAX_DURATION_MS = 10 * 60_000L

/** About every third link is cut short, so three in a row are rare. */
private const val LINK_ATTEMPTS = 3
private const val LINK_CHECK_TIMEOUT_MS = 5_000
private val lengthParameter = Regex("[?&]clen=(\\d+)")
private val youtubeId = Regex("^[A-Za-z0-9_-]{11}$")

/** Videos that are rarely the song itself. */
private val offTopic = Regex(
    """\b(cover|karaoke|reaction|dance practice|tiktok|tutorial|lesson|nightcore|slowed|sped up|8d|instrumental|""" +
        """\d+\s*hours?)\b|караоке|минус|урок|кавер""",
    RegexOption.IGNORE_CASE
)

/**------------------------------------------------------------------------------------------------
 * Model
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class YouTubeTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationMs: Long
) {
    val url: String get() = urlOf(videoId)

    /** The 16:9 thumbnail: hqdefault has black bars that show in a square crop. */
    val thumbnailUrl: String get() = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"

    val hasSongLength: Boolean get() = durationMs == 0L || durationMs in MIN_DURATION_MS..MAX_DURATION_MS

    companion object {
        fun urlOf(videoId: String) = "https://www.youtube.com/watch?v=$videoId"
    }
}

/** A direct audio link and the headers it must be opened with. */
class Stream(val url: String, val headers: Map<String, String>)

/**------------------------------------------------------------------------------------------------
 * Catalog
 *-----------------------------------------------------------------------------------------------*/

/** Lists of YouTube videos without downloading them: mixes for "For you", results for search. */
class YouTubeCatalog(private val converter: Converter) {

    /**
     * Every run gets its own process id. The library refuses an id it still holds, and it
     * holds one a moment after the process ends, so a reused id failed back-to-back searches.
     */
    private val runIds = AtomicInteger()
    @Volatile private var searchRun: String? = null
    @Volatile private var streamRun: String? = null

    /** Every video has an auto-generated mix (playlist RD<id>) of what YouTube finds similar. */
    suspend fun mix(videoId: String, limit: Int): List<YouTubeTrack> =
        list("https://www.youtube.com/watch?v=$videoId&list=RD$videoId", newRunId("mix"), limit)
            .filterNot { it.id == videoId }
            .map { it.toTrack() }

    /**
     * YouTube search returns covers, reactions and hour-long loops too, so songs come first:
     * YouTube Music's own uploads ("- Topic" channels), then official ones, then the rest.
     */
    suspend fun search(query: String, limit: Int): List<YouTubeTrack> {
        cancelSearch()
        val run = newRunId("search").also { searchRun = it }
        return list("ytsearch$limit:$query", run, limit)
            .filter { it.toTrack().hasSongLength && !offTopic.containsMatchIn(it.rawTitle) }
            .sortedByDescending { it.songScore() }
            .map { it.toTrack() }
    }

    /**
     * A direct link to the song's audio for the player to stream, nothing saved. Links
     * live about six hours; m4a first, as every Android decoder plays it. The link only
     * opens with the headers of the client yt-dlp fetched it as, so they come along.
     *
     * At random YouTube hands out a link that serves only the song's first megabyte and
     * answers 403 to the rest; asking again usually gives a whole one.
     */
    suspend fun stream(videoId: String): Stream {
        converter.ensureEngine()
        streamRun?.let(YoutubeDL.getInstance()::destroyProcessById)
        repeat(LINK_ATTEMPTS) {
            val stream = converter.withFastClient { args -> fetchStream(videoId, args) }
            if (servesWholeSong(stream)) return stream
        }
        error("YouTube gave only cut short links")
    }

    /** Asks for the song's last byte: a cut short link refuses it. */
    private suspend fun servesWholeSong(stream: Stream): Boolean = withContext(Dispatchers.IO) {
        val length = lengthParameter.find(stream.url)?.groupValues?.get(1)?.toLong() ?: return@withContext true
        val connection = URL(stream.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = LINK_CHECK_TIMEOUT_MS
            connection.readTimeout = LINK_CHECK_TIMEOUT_MS
            stream.headers.forEach(connection::setRequestProperty)
            connection.setRequestProperty("Range", "bytes=${length - 1}-")
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun fetchStream(videoId: String, extractorArgs: String?): Stream {
        val request = YoutubeDLRequest(YouTubeTrack.urlOf(videoId)).apply {
            addOption("-f", "bestaudio[ext=m4a]/bestaudio")
            addOption("--no-playlist")
            addOption("--cache-dir", converter.ytDlpCacheDir)
            extractorArgs?.let { addOption("--extractor-args", it) }
            addOption("--print", "%(url)s")
            addOption("--print", "%(http_headers)j")
        }
        val run = newRunId("stream").also { streamRun = it }
        val output = withContext(Dispatchers.IO) { YoutubeDL.getInstance().execute(request, run).out }
        val lines = output.lines().map { it.trim() }
        val url = lines.first { it.startsWith("http") }
        val headers = lines.firstOrNull { it.startsWith("{") }?.let(::parseHeaders).orEmpty()
        return Stream(url, headers)
    }

    private fun parseHeaders(json: String): Map<String, String> {
        val obj = JSONObject(json)
        return obj.keys().asSequence().associateWith { obj.getString(it) }
    }

    /** Cancelling the coroutine does not stop yt-dlp, which only exits when killed. */
    fun cancelSearch() {
        searchRun?.let(YoutubeDL.getInstance()::destroyProcessById)
    }

    private fun newRunId(kind: String) = "$kind-${runIds.incrementAndGet()}"

    private suspend fun list(url: String, processId: String, limit: Int): List<Entry> {
        converter.ensureEngine()
        val request = YoutubeDLRequest(url).apply {
            addOption("--flat-playlist")
            addOption("--cache-dir", converter.ytDlpCacheDir)
            addOption("-J")
            addOption("--playlist-end", limit)
        }
        val output = withContext(Dispatchers.IO) { YoutubeDL.getInstance().execute(request, processId).out }
        val entries = JSONObject(output).optJSONArray("entries") ?: return emptyList()
        return (0 until entries.length()).mapNotNull { entries.optJSONObject(it)?.toEntry() }
    }

    private class Entry(val id: String, val rawTitle: String, val channel: String, val durationMs: Long) {

        fun toTrack(): YouTubeTrack {
            val metadata = TrackMetadata.parse(rawTitle, channel)
            return YouTubeTrack(id, metadata.title, metadata.artist, durationMs)
        }

        fun songScore(): Int = when {
            channel.endsWith(" - Topic") -> 2
            channel.contains("VEVO") || rawTitle.contains("official", ignoreCase = true) -> 1
            else -> 0
        }
    }

    private fun JSONObject.toEntry(): Entry? {
        val id = optString("id").takeIf { youtubeId.matches(it) } ?: return null
        val title = optString("title").takeIf { it.isNotBlank() } ?: return null
        val channel = optString("channel").ifBlank { optString("uploader") }
        return Entry(id, title, channel, (optDouble("duration", 0.0) * 1000).toLong())
    }
}
