package app.zanime.ui.classics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.Classic
import app.zanime.ui.Load
import app.zanime.ui.LocalGraph
import app.zanime.ui.clock
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MetaLine
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.pressable
import app.zanime.ui.nav.ZNav
import app.zanime.ui.theme.ZColors

/** Public-domain animation that can be watched in the app. */
@Composable
fun ClassicsScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val vm = viewModel { ClassicsViewModel(graph) }
    val state by vm.classics.collectAsStateWithLifecycle()
    val items by graph.library.items.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.rail_classics), nav::back)
        when (val current = state) {
            Load.Loading -> Spinner()
            is Load.Failed -> ErrorPanel(current.error, vm::load)
            is Load.Ready -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
                item {
                    Text(
                        stringResource(R.string.classics_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZColors.Muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                items(current.value, key = { it.key }) { classic ->
                    val resume = items.firstOrNull { it.bucket == Bucket.HISTORY && it.key == classic.key && !it.deleted }
                    ClassicCard(classic, resume?.progress ?: 0) { nav.player(classic.key) }
                }
            }
        }
    }
}

@Composable
private fun ClassicCard(classic: Classic, resumeAt: Int, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().pressable(label = classic.title, onClick = onOpen).padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Box {
            Cover(
                url = classic.thumbnail,
                colorHex = null,
                description = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium),
            )
            classic.durationSeconds?.let {
                Text(
                    clock(it),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(classic.title, style = MaterialTheme.typography.titleMedium)
        MetaLine(listOfNotNull(classic.year.toString(), stringResource(R.string.directed_by, classic.director)))
        if (resumeAt > 0) {
            Text(
                stringResource(R.string.resume_at, clock(resumeAt)),
                style = MaterialTheme.typography.bodySmall,
                color = ZColors.Tittle,
            )
        }
    }
}
