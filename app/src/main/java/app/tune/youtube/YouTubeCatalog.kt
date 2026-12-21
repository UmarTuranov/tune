package app.tune.youtube

import androidx.compose.runtime.Immutable
import app.tune.convert.Converter
import app.tune.convert.TrackMetadata
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val MIN_DURATION_MS = 60_000L
private const val MAX_DURATION_MS = 10 * 60_000L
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
    val url: String get() = "https://www.youtube.com/watch?v=$videoId"

    /** The 16:9 thumbnail: hqdefault has black bars that show in a square crop. */
    val thumbnailUrl: String get() = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"

    val hasSongLength: Boolean get() = durationMs == 0L || durationMs in MIN_DURATION_MS..MAX_DURATION_MS
}

/**------------------------------------------------------------------------------------------------
 * Catalog
 *-----------------------------------------------------------------------------------------------*/

/** Lists of YouTube videos without downloading them: mixes for "For you", results for search. */
class YouTubeCatalog(private val converter: Converter) {

    /** Every video has an auto-generated mix (playlist RD<id>) of what YouTube finds similar. */
    suspend fun mix(videoId: String, limit: Int): List<YouTubeTrack> =
        list("https://www.youtube.com/watch?v=$videoId&list=RD$videoId", "mix-$videoId", limit)
            .filterNot { it.id == videoId }
            .map { it.toTrack() }

    /**
     * YouTube search returns covers, reactions and hour-long loops too, so songs come first:
     * YouTube Music's own uploads ("- Topic" channels), then official ones, then the rest.
     */
    suspend fun search(query: String, limit: Int): List<YouTubeTrack> {
        cancelSearch()
        return list("ytsearch$limit:$query", SEARCH_PROCESS, limit)
            .filter { it.toTrack().hasSongLength && !offTopic.containsMatchIn(it.rawTitle) }
            .sortedByDescending { it.songScore() }
            .map { it.toTrack() }
    }

    /** Cancelling the coroutine does not stop yt-dlp, which only exits when killed. */
    fun cancelSearch() {
        YoutubeDL.getInstance().destroyProcessById(SEARCH_PROCESS)
    }

    private suspend fun list(url: String, processId: String, limit: Int): List<Entry> {
        converter.ensureEngine()
        val request = YoutubeDLRequest(url).apply {
            addOption("--flat-playlist")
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

    private companion object {
        const val SEARCH_PROCESS = "search"
    }
}
