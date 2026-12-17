package app.zanime.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zanime.AppGraph
import app.zanime.core.AppError
import app.zanime.data.Classic
import app.zanime.data.ComicEpisode
import app.zanime.model.HomeAnime
import app.zanime.model.HomeComics
import app.zanime.ui.Load
import app.zanime.ui.fill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Each shelf loads and fails on its own, so one source being down does not empty the page. */
class HomeViewModel(private val graph: AppGraph) : ViewModel() {
    private val animeState = MutableStateFlow<Load<HomeAnime>>(Load.Loading)
    val anime: StateFlow<Load<HomeAnime>> = animeState.asStateFlow()

    private val comicsState = MutableStateFlow<Load<HomeComics>>(Load.Loading)
    val comics: StateFlow<Load<HomeComics>> = comicsState.asStateFlow()

    private val classicsState = MutableStateFlow<Load<List<Classic>>>(Load.Loading)
    val classics: StateFlow<Load<List<Classic>>> = classicsState.asStateFlow()

    private val freeState = MutableStateFlow<Load<List<ComicEpisode>>>(Load.Loading)
    val free: StateFlow<Load<List<ComicEpisode>>> = freeState.asStateFlow()

    private val busy = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = busy.asStateFlow()

    private val failure = MutableStateFlow<AppError?>(null)
    val refreshProblem: StateFlow<AppError?> = failure.asStateFlow()

    private var animeStarted = false
    private var comicsStarted = false

    fun openAnime() {
        if (animeStarted) return
        animeStarted = true
        loadAnime()
        viewModelScope.launch { classicsState.fill { graph.free.classics() } }
    }

    fun openComics() {
        if (comicsStarted) return
        comicsStarted = true
        loadComics()
        viewModelScope.launch { freeState.fill { graph.free.comics() } }
    }

    fun loadAnime() {
        viewModelScope.launch { animeState.fill { graph.catalog.homeAnime() } }
    }

    fun loadComics() {
        viewModelScope.launch { comicsState.fill { graph.catalog.homeComics() } }
    }

    fun refresh(comicsTab: Boolean) {
        viewModelScope.launch {
            busy.value = true
            failure.value = if (comicsTab) {
                val catalog = comicsState.fill { graph.catalog.homeComics(force = true) }
                val free = freeState.fill { graph.free.comics(force = true) }
                catalog ?: free
            } else {
                val catalog = animeState.fill { graph.catalog.homeAnime(force = true) }
                val films = classicsState.fill { graph.free.classics(force = true) }
                catalog ?: films
            }
            busy.value = false
        }
    }

    fun problemShown() {
        failure.value = null
    }
}
