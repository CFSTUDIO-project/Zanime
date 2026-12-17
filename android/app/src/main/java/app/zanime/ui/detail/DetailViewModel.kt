package app.zanime.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zanime.AppGraph
import app.zanime.model.Kind
import app.zanime.model.Media
import app.zanime.model.MediaDetail
import app.zanime.ui.Load
import app.zanime.ui.fill
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DetailViewModel(private val graph: AppGraph, private val id: Int) : ViewModel() {
    private val state = MutableStateFlow<Load<MediaDetail>>(Load.Loading)
    val detail: StateFlow<Load<MediaDetail>> = state.asStateFlow()

    /** What a list already showed about this title, so the header appears at once. */
    val preview: Media? = graph.catalog.peek(id)

    private var job: Job? = null

    init {
        load()
    }

    fun load() {
        job?.cancel()
        job = viewModelScope.launch { state.fill { graph.catalog.detail(id) } }
    }

    val canReportHere: Boolean get() = graph.auth.configured && graph.auth.session.value != null

    suspend fun report(category: String, media: Media, details: String) {
        val kind = if (media.kind == Kind.ANIME) "anime" else "manga"
        graph.cloud.submitReport(category, "title", "$kind:${media.id}", details)
    }
}
