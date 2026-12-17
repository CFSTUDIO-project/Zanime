package app.zanime.ui.comics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zanime.AppGraph
import app.zanime.data.ComicEpisode
import app.zanime.ui.Load
import app.zanime.ui.fill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ComicsViewModel(private val graph: AppGraph) : ViewModel() {
    private val state = MutableStateFlow<Load<List<ComicEpisode>>>(Load.Loading)
    val episodes: StateFlow<Load<List<ComicEpisode>>> = state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { state.fill { graph.free.comics() } }
    }
}
