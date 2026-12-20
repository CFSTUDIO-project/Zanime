package app.zanime.ui.official

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zanime.AppGraph
import app.zanime.data.OfficialChannel
import app.zanime.data.OfficialChannels
import app.zanime.data.OfficialVideo
import app.zanime.ui.Load
import app.zanime.ui.fill
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class OfficialViewModel(private val graph: AppGraph) : ViewModel() {
    /** The channels with the ones in the person's language first. */
    val channels: List<OfficialChannel> = OfficialChannels.orderedFor(Locale.getDefault().language)

    private val selectedState = MutableStateFlow(0)
    val selected: StateFlow<Int> = selectedState.asStateFlow()

    private val videosState = MutableStateFlow<Load<List<OfficialVideo>>>(Load.Loading)
    val videos: StateFlow<Load<List<OfficialVideo>>> = videosState.asStateFlow()

    private var running: Job? = null

    init {
        load()
    }

    fun select(index: Int) {
        if (index == selectedState.value || index !in channels.indices) return
        selectedState.value = index
        // Another channel's videos must never stay on screen under this channel's name.
        videosState.value = Load.Loading
        load()
    }

    fun load(force: Boolean = false) {
        val channel = channels[selectedState.value]
        running?.cancel()
        running = viewModelScope.launch { videosState.fill { graph.official.latest(channel, force) } }
    }
}
