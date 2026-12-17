package app.zanime.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zanime.AppGraph
import app.zanime.core.AppError
import app.zanime.core.toAppError
import app.zanime.model.Media
import app.zanime.model.SearchRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SearchResults(
    val items: List<Media> = emptyList(),
    val loading: Boolean = false,
    val error: AppError? = null,
    val page: Int = 0,
    val hasNext: Boolean = false,
)

class SearchViewModel(private val graph: AppGraph, initial: SearchRequest) : ViewModel() {
    /** Held as Compose state so typing never lags behind the keyboard. */
    var text by mutableStateOf(initial.text)
        private set

    private val requestState = MutableStateFlow(initial)
    val request: StateFlow<SearchRequest> = requestState.asStateFlow()

    private val resultState = MutableStateFlow(SearchResults())
    val results: StateFlow<SearchResults> = resultState.asStateFlow()

    private var job: Job? = null

    init {
        run(debounce = false)
    }

    fun type(value: String) {
        text = value
        change(requestState.value.copy(text = value), debounce = true)
    }

    fun change(next: SearchRequest, debounce: Boolean = false) {
        if (next == requestState.value) return
        text = next.text
        requestState.value = next
        run(debounce)
    }

    private fun run(debounce: Boolean) {
        job?.cancel()
        val wanted = requestState.value
        if (wanted.isBlank) {
            resultState.value = SearchResults()
            return
        }
        resultState.value = SearchResults(loading = true)
        job = viewModelScope.launch {
            // Waiting for a pause in typing keeps requests well under the source's limit.
            if (debounce) delay(400)
            resultState.value = try {
                val page = graph.catalog.search(wanted, 1)
                SearchResults(items = page.items.distinctBy { it.id }, page = 1, hasNext = page.hasNext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SearchResults(error = e.toAppError())
            }
        }
    }

    fun loadMore() {
        val current = resultState.value
        if (current.loading || !current.hasNext || current.error != null) return
        fetchAfter(current)
    }

    fun retry() {
        val current = resultState.value
        if (current.items.isEmpty()) run(debounce = false) else fetchAfter(current.copy(error = null))
    }

    private fun fetchAfter(current: SearchResults) {
        val wanted = requestState.value
        resultState.value = current.copy(loading = true, error = null)
        job = viewModelScope.launch {
            resultState.value = try {
                val page = graph.catalog.search(wanted, current.page + 1)
                SearchResults(
                    items = (current.items + page.items).distinctBy { it.id },
                    page = current.page + 1,
                    hasNext = page.hasNext,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                current.copy(loading = false, error = e.toAppError())
            }
        }
    }

    fun saveTerm() {
        graph.settings.addRecentSearch(requestState.value.text)
    }
}
