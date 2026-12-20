package app.zanime.ui.official

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zanime.R
import app.zanime.data.OfficialVideo
import app.zanime.ui.Load
import app.zanime.ui.LocalGraph
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MetaLine
import app.zanime.ui.components.PlayBadge
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZChip
import app.zanime.ui.components.pressable
import app.zanime.ui.nav.ZNav
import app.zanime.ui.theme.ZColors

/** What the official channels uploaded last, played by YouTube's own player inside Zanime. */
@Composable
fun OfficialScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val vm = viewModel { OfficialViewModel(graph) }
    val selected by vm.selected.collectAsStateWithLifecycle()
    val state by vm.videos.collectAsStateWithLifecycle()
    val channel = vm.channels[selected]

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.official_title), nav::back)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
            item(key = "intro") {
                Text(
                    stringResource(R.string.official_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZColors.Muted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            item(key = "channels") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(vm.channels.size, key = { vm.channels[it].id }) { index ->
                        ZChip(vm.channels[index].name, selected = index == selected, onClick = { vm.select(index) })
                    }
                }
            }
            when (val current = state) {
                Load.Loading -> item(key = "loading") { Spinner(Modifier.fillMaxWidth().height(220.dp)) }
                is Load.Failed -> item(key = "error") { ErrorPanel(current.error, onRetry = { vm.load(force = true) }) }
                is Load.Ready -> {
                    items(current.value, key = { it.id }) { video ->
                        VideoRow(video) { video.ref?.let { nav.video(it, video.title) } }
                    }
                    item(key = "footer") {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                            Text(
                                stringResource(R.string.official_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZColors.Muted,
                            )
                            Spacer(Modifier.height(12.dp))
                            ZButton(
                                stringResource(R.string.official_open_channel, channel.name),
                                onClick = { nav.web(channel.pageUrl, channel.name) },
                                kind = ButtonKind.Secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoRow(video: OfficialVideo, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().pressable(label = video.title, onClick = onOpen).padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Box {
            Cover(
                url = video.thumbnail,
                colorHex = null,
                description = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium),
            )
            PlayBadge(Modifier.align(Alignment.BottomEnd).padding(10.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(video.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        MetaLine(listOfNotNull(video.channel, video.publishedAt?.let { ago(it) }))
    }
}

/** "2 hari yang lalu", in the phone's language. */
private fun ago(millis: Long): String =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
