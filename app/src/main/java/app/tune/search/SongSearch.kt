package app.tune.search

import androidx.compose.runtime.Immutable
import app.tune.analytics.Analytics
import app.tune.youtube.YouTubeCatalog
import app.tune.youtube.YouTubeTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Asks for more than it shows: off-topic videos and odd lengths are filtered out. */
private const val FETCH_COUNT = 20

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
        job?.cancel()
        _state.value = SearchState(query = text, isLoading = true)
        job = scope.launch {
            val result = runCatching { catalog.search(text, FETCH_COUNT) }
            // A newer search killed this one's process: its failure is not the user's problem.
            if (_state.value.query != text) return@launch
            _state.update {
                result.fold(
                    onSuccess = { results -> it.copy(results = results, isLoading = false) },
                    onFailure = { _ -> it.copy(isLoading = false, error = "Не удалось найти. Проверьте интернет") }
                )
            }
            result.fold(onSuccess = { Analytics.search(it.size) }, onFailure = { Analytics.searchFailed() })
        }
    }

    fun clear() {
        job?.cancel()
        catalog.cancelSearch()
        _state.value = SearchState()
    }
}
