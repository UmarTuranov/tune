package app.tune.recommend

import android.content.Context
import androidx.compose.runtime.Immutable
import app.tune.analytics.Analytics
import app.tune.data.Song
import app.tune.data.TuneDao
import app.tune.youtube.YouTubeCatalog
import app.tune.youtube.YouTubeTrack
import java.io.File
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

private const val SEED_COUNT = 4
private const val SEED_POOL = 10
private const val PLAY_HALF_LIFE_DAYS = 14.0
private const val ADDED_HALF_LIFE_DAYS = 7.0
private const val FAVORITE_BONUS = 3.0
private const val DAY_MS = 24 * 60 * 60 * 1000.0
private const val MIX_LENGTH = 30
private const val MAX_ITEMS = 40
private const val PARALLEL_MIXES = 2
private const val STALE_AFTER_MS = 12 * 60 * 60 * 1000L
private val youtubeId = Regex("^[A-Za-z0-9_-]{11}$")

/**------------------------------------------------------------------------------------------------
 * Models
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class RecommendationsState(
    val items: List<YouTubeTrack> = emptyList(),
    val seeds: List<String> = emptyList(),
    val updatedAt: Long = 0,
    val isLoading: Boolean = false,
    val error: String? = null
)

/**------------------------------------------------------------------------------------------------
 * Recommender
 *-----------------------------------------------------------------------------------------------*/

/**
 * "For you" without signing in: a few songs from the library seed YouTube's own
 * mixes, and the mixes are woven into one list of songs not yet saved.
 */
class Recommender(
    context: Context,
    private val dao: TuneDao,
    private val catalog: YouTubeCatalog,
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
            result.onSuccess { state ->
                writeCache(state)
                Analytics.forYouRefreshed(state.items.size)
            }
        }
    }

    /** "Not interested": the song never comes back. */
    fun hide(videoId: String) {
        Analytics.forYouHidden()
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
        val mixes = coroutineScope {
            seeds.map { seed ->
                async { mixLimit.withPermit { runCatching { catalog.mix(seed.sourceId, MIX_LENGTH) }.getOrNull() } }
            }.awaitAll()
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

    /** Takes one song from each mix in turn, so the list is not four blocks of one artist. */
    private fun weave(mixes: List<List<YouTubeTrack>>, skip: Set<String>): List<YouTubeTrack> {
        val seen = HashSet(skip)
        val result = mutableListOf<YouTubeTrack>()
        val longest = mixes.maxOfOrNull { it.size } ?: 0
        for (index in 0 until longest) {
            for (mix in mixes) {
                val item = mix.getOrNull(index) ?: continue
                if (item.hasSongLength && seen.add(item.videoId)) result += item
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
                YouTubeTrack(item.getString("id"), item.getString("title"), item.getString("artist"), item.getLong("duration"))
            },
            seeds = (0 until seeds.length()).map { seeds.getString(it) },
            updatedAt = json.getLong("updatedAt")
        )
    }.getOrNull()

    private companion object {
        const val KEY_HIDDEN = "hidden_ids"
    }
}
