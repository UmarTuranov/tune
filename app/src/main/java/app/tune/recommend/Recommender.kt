package app.tune.recommend

import android.content.Context
import androidx.compose.runtime.Immutable
import app.tune.convert.Converter
import app.tune.convert.TrackMetadata
import app.tune.data.Song
import app.tune.data.TuneDao
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.pow

private const val SEED_COUNT = 4
private const val SEED_POOL = 10
private const val PLAY_HALF_LIFE_DAYS = 14.0
private const val ADDED_HALF_LIFE_DAYS = 7.0
private const val FAVORITE_BONUS = 3.0
private const val DAY_MS = 24 * 60 * 60 * 1000.0
private const val MIX_LENGTH = 30
private const val MAX_ITEMS = 40
private const val PARALLEL_MIXES = 2
private const val MIN_DURATION_MS = 60_000L
private const val MAX_DURATION_MS = 10 * 60_000L
private const val STALE_AFTER_MS = 12 * 60 * 60 * 1000L
private val youtubeId = Regex("^[A-Za-z0-9_-]{11}$")

/**------------------------------------------------------------------------------------------------
 * Models
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class Recommendation(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationMs: Long
) {
    val url: String get() = "https://www.youtube.com/watch?v=$videoId"

    /** The 16:9 thumbnail: hqdefault has black bars that show in a square crop. */
    val thumbnailUrl: String get() = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
}

@Immutable
data class RecommendationsState(
    val items: List<Recommendation> = emptyList(),
    val seeds: List<String> = emptyList(),
    val updatedAt: Long = 0,
    val isLoading: Boolean = false,
    val error: String? = null
)

/**------------------------------------------------------------------------------------------------
 * Recommender
 *-----------------------------------------------------------------------------------------------*/

/**
 * "For you" without signing in: every YouTube video has an auto-generated mix
 * (playlist RD<id>) built by YouTube's own recommendations. A few songs from the
 * library seed it, and the mixes are woven into one list of songs not yet saved.
 */
class Recommender(
    context: Context,
    private val dao: TuneDao,
    private val converter: Converter,
    private val scope: CoroutineScope
) {

    private val cacheFile = File(context.filesDir, "recommendations.json")
    private val prefs = context.getSharedPreferences("recommendations", Context.MODE_PRIVATE)
    private val mixLimit = Semaphore(PARALLEL_MIXES)

    // A few kilobytes, read at once so the tab opens with the last list and no refresh race.
    private val _state = MutableStateFlow(readCache() ?: RecommendationsState())
    val state: StateFlow<RecommendationsState> = _state.asStateFlow()

    /** Also when empty: the library may have got its first songs since the last try. */
    fun refreshIfStale() {
        val current = _state.value
        if (current.items.isEmpty() || System.currentTimeMillis() - current.updatedAt > STALE_AFTER_MS) refresh()
    }

    fun refresh() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true, error = null) }
        scope.launch(Dispatchers.IO) {
            val result = runCatching { build() }
            _state.update { current ->
                result.fold(
                    onSuccess = { it },
                    onFailure = { error -> current.copy(isLoading = false, error = error.message ?: "Не удалось загрузить") }
                )
            }
            result.onSuccess(::writeCache)
        }
    }

    /** "Not interested": the song never comes back. */
    fun hide(videoId: String) {
        val hidden = hiddenIds() + videoId
        prefs.edit().putStringSet(KEY_HIDDEN, hidden).apply()
        _state.update { state -> state.copy(items = state.items.filterNot { it.videoId == videoId }) }
        scope.launch(Dispatchers.IO) { writeCache(_state.value) }
    }

    private suspend fun build(): RecommendationsState {
        val library = dao.allSongs()
        val seeds = pickSeeds(library)
        if (seeds.isEmpty()) {
            return RecommendationsState(updatedAt = System.currentTimeMillis())
        }
        converter.ensureEngine()
        val mixes = withContext(Dispatchers.IO) {
            seeds.map { seed -> async { mixLimit.withPermit { runCatching { fetchMix(seed.sourceId) }.getOrNull() } } }
                .awaitAll()
        }
        check(mixes.any { it != null }) { "Не удалось загрузить подборку. Проверьте интернет" }

        val skip = library.map { it.sourceId }.toHashSet() + hiddenIds()
        return RecommendationsState(
            items = weave(mixes.filterNotNull(), skip),
            seeds = seeds.map { it.title },
            updatedAt = System.currentTimeMillis()
        )
    }

    /** The songs most worth building on, then a random few of them so each refresh differs. */
    private fun pickSeeds(library: List<Song>): List<Song> {
        val now = System.currentTimeMillis()
        return library
            .filter { youtubeId.matches(it.sourceId) }
            .sortedByDescending { seedScore(it, now) }
            .take(SEED_POOL)
            .shuffled()
            .take(SEED_COUNT)
    }

    /**
     * Plays count most and fade with a two-week half-life: ten plays this week beat fifty
     * half a year ago. Favorites and fresh additions get a bump, so a new library works too.
     */
    private fun seedScore(song: Song, now: Long): Double {
        val plays = song.lastPlayedAt?.let { song.playCount * halfLife(now - it, PLAY_HALF_LIFE_DAYS) } ?: 0.0
        val favorite = if (song.isFavorite) FAVORITE_BONUS else 0.0
        return plays + favorite + halfLife(now - song.addedAt, ADDED_HALF_LIFE_DAYS)
    }

    private fun halfLife(ageMs: Long, halfLifeDays: Double): Double =
        0.5.pow(ageMs.coerceAtLeast(0) / DAY_MS / halfLifeDays)

    private fun fetchMix(videoId: String): List<Recommendation> {
        val request = YoutubeDLRequest("https://www.youtube.com/watch?v=$videoId&list=RD$videoId").apply {
            addOption("--flat-playlist")
            addOption("-J")
            addOption("--playlist-end", MIX_LENGTH)
        }
        val response = YoutubeDL.getInstance().execute(request, "mix-$videoId")
        val entries = JSONObject(response.out).optJSONArray("entries") ?: return emptyList()
        return (0 until entries.length())
            .mapNotNull { entries.optJSONObject(it)?.toRecommendation() }
            .filterNot { it.videoId == videoId }
    }

    private fun JSONObject.toRecommendation(): Recommendation? {
        val id = optString("id").takeIf { youtubeId.matches(it) } ?: return null
        val rawTitle = optString("title").takeIf { it.isNotBlank() } ?: return null
        val channel = optString("channel").ifBlank { optString("uploader") }
        val metadata = TrackMetadata.parse(rawTitle, channel)
        return Recommendation(id, metadata.title, metadata.artist, (optDouble("duration", 0.0) * 1000).toLong())
    }

    /** Takes one song from each mix in turn, so the list is not four blocks of one artist. */
    private fun weave(mixes: List<List<Recommendation>>, skip: Set<String>): List<Recommendation> {
        val seen = HashSet(skip)
        val result = mutableListOf<Recommendation>()
        val longest = mixes.maxOfOrNull { it.size } ?: 0
        for (index in 0 until longest) {
            for (mix in mixes) {
                val item = mix.getOrNull(index) ?: continue
                val fits = item.durationMs == 0L || item.durationMs in MIN_DURATION_MS..MAX_DURATION_MS
                if (fits && seen.add(item.videoId)) result += item
            }
        }
        return result.take(MAX_ITEMS)
    }

    private fun hiddenIds(): Set<String> = prefs.getStringSet(KEY_HIDDEN, emptySet()).orEmpty()

    /**--------------------------------------------------------------------------------------------
     * Cache
     *-------------------------------------------------------------------------------------------*/

    private fun writeCache(state: RecommendationsState) {
        val items = JSONArray()
        state.items.forEach {
            items.put(
                JSONObject()
                    .put("id", it.videoId)
                    .put("title", it.title)
                    .put("artist", it.artist)
                    .put("duration", it.durationMs)
            )
        }
        val json = JSONObject()
            .put("updatedAt", state.updatedAt)
            .put("seeds", JSONArray(state.seeds))
            .put("items", items)
        runCatching { cacheFile.writeText(json.toString()) }
    }

    private fun readCache(): RecommendationsState? = runCatching {
        val json = JSONObject(cacheFile.readText())
        val items = json.getJSONArray("items")
        val seeds = json.getJSONArray("seeds")
        RecommendationsState(
            items = (0 until items.length()).map { index ->
                val item = items.getJSONObject(index)
                Recommendation(item.getString("id"), item.getString("title"), item.getString("artist"), item.getLong("duration"))
            },
            seeds = (0 until seeds.length()).map { seeds.getString(it) },
            updatedAt = json.getLong("updatedAt")
        )
    }.getOrNull()

    private companion object {
        const val KEY_HIDDEN = "hidden_ids"
    }
}
