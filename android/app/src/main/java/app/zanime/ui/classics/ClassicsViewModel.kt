package app.zanime.ui.classics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zanime.AppGraph
import app.zanime.data.Classic
import app.zanime.ui.Load
import app.zanime.ui.fill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ClassicsViewModel(private val graph: AppGraph) : ViewModel() {
    private val state = MutableStateFlow<Load<List<Classic>>>(Load.Loading)
    val classics: StateFlow<Load<List<Classic>>> = state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { state.fill { graph.free.classics() } }
    }
}
