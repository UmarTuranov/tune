package app.tune.search

import android.util.Log
import androidx.compose.runtime.Immutable
import app.tune.analytics.Analytics
import app.tune.youtube.YouTubeCatalog
import app.tune.youtube.YouTubeTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SongSearch"

/** Asks for more than it shows: off-topic videos and odd lengths are filtered out. */
private const val FETCH_COUNT = 20
private const val RETRY_DELAY_MS = 800L

@Immutable
data class SearchState(
    val query: String = "",
    val results: List<YouTubeTrack> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

/** Song search on YouTube; a new query replaces the one still running. */
class SongSearch(
    private val catalog: YouTubeCatalog,
    private val scope: CoroutineScope
) {

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private var job: Job? = null

    fun search(query: String) {
        val text = query.trim()
        if (text.isEmpty()) return clear()
        // The keyboard's search key repeats a query that typing has already started:
        // restarting it would kill the running search for nothing.
        val current = _state.value
        if (current.query == text && current.error == null && (current.isLoading || current.results.isNotEmpty())) return
        job?.cancel()
        _state.value = SearchState(query = text, isLoading = true)
        job = scope.launch {
            val result = fetch(text)
            _state.update {
                result.fold(
                    onSuccess = { results -> it.copy(results = results, isLoading = false) },
                    onFailure = { _ -> it.copy(isLoading = false, error = "Не удалось найти. Проверьте интернет") }
                )
            }
            result.fold(
                onSuccess = { Analytics.search(it.size) },
                onFailure = { error ->
                    Log.w(TAG, "Search failed", error)
                    Analytics.searchFailed()
                }
            )
        }
    }

    /**
     * Tries twice, so one dropped request on a mobile network does not show an error.
     * A search replaced by a newer one ends here quietly: its killed process is not a failure.
     */
    private suspend fun fetch(text: String): Result<List<YouTubeTrack>> {
        var result = runCatching { catalog.search(text, FETCH_COUNT) }
        if (result.isFailure) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Search failed, retrying", result.exceptionOrNull())
            delay(RETRY_DELAY_MS)
            result = runCatching { catalog.search(text, FETCH_COUNT) }
        }
        currentCoroutineContext().ensureActive()
        return result
    }

    fun clear() {
        job?.cancel()
        catalog.cancelSearch()
        _state.value = SearchState()
    }
}
