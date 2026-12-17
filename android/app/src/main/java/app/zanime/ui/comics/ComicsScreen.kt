package app.zanime.ui.comics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.ComicEpisode
import app.zanime.data.LibraryItem
import app.zanime.data.PepperCarrot
import app.zanime.ui.Load
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.pressable
import app.zanime.ui.nav.ZNav
import app.zanime.ui.openLink
import app.zanime.ui.progressLabel
import app.zanime.ui.theme.ZColors

/** The open-licensed webcomic, newest episode first. */
@Composable
fun ComicsScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val vm = viewModel { ComicsViewModel(graph) }
    val state by vm.episodes.collectAsStateWithLifecycle()
    val items by graph.library.items.collectAsStateWithLifecycle()
    val language = LocalSettings.current.comicLanguage

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.comics_title), nav::back)
        when (val current = state) {
            Load.Loading -> Spinner()
            is Load.Failed -> ErrorPanel(current.error, vm::load)
            is Load.Ready -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
                item {
                    Text(
                        stringResource(R.string.comics_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZColors.Muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                items(current.value.asReversed(), key = { it.id }) { episode ->
                    val read = items.firstOrNull { it.bucket == Bucket.HISTORY && it.key == episode.key && !it.deleted }
                    EpisodeCard(episode, language, read) { nav.reader(episode.number) }
                }
                item {
                    ZButton(
                        stringResource(R.string.attribution),
                        { context.openLink(PepperCarrot.HOME) },
                        kind = ButtonKind.Quiet,
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeCard(episode: ComicEpisode, preferred: String, read: LibraryItem?, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().pressable(label = episode.title, onClick = onOpen).padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Cover(
            url = episode.pageUrl(episode.language(preferred), 0),
            colorHex = null,
            description = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(2.4f).clip(MaterialTheme.shapes.medium),
        )
        Spacer(Modifier.height(10.dp))
        Text(episode.title, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.episode_number, episode.number),
                style = MaterialTheme.typography.bodySmall,
                color = ZColors.Muted,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (read != null) progressLabel(read) else stringResource(R.string.page_count, episode.pages),
                style = MaterialTheme.typography.bodySmall,
                color = if (read != null) ZColors.Tittle else ZColors.Muted,
            )
        }
    }
}
