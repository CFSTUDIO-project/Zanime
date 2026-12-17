package app.zanime.ui.music

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.Shelf
import app.zanime.model.Media
import app.zanime.model.TitlePref
import app.zanime.safety.AgeFilter
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.Cover
import app.zanime.ui.components.SectionTitle
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.pressable
import app.zanime.ui.openLink
import app.zanime.ui.spotifySearch
import app.zanime.ui.theme.ZColors
import kotlinx.coroutines.CancellationException

private data class Soundtrack(val key: String, val title: String, val cover: String?, val query: String)

/**
 * Zanime plays no music itself. Each row opens a soundtrack search in Spotify, so licensing and
 * playback stay with Spotify.
 */
@Composable
fun MusicScreen() {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val items by graph.library.items.collectAsStateWithLifecycle()
    val anti18 = LocalSettings.current.anti18
    val trending by produceState(emptyList<Media>()) {
        try {
            value = graph.catalog.homeAnime().trending
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The user's own titles still work without the catalog.
        }
    }

    val own = items
        .filter { !it.deleted && it.shelf == Shelf.ANIME && (it.bucket == Bucket.FAVORITE || it.bucket == Bucket.TRACKING) }
        .sortedByDescending { it.updatedAt }
        .distinctBy { it.key }
        .map { Soundtrack(it.key, it.title, it.cover, "${it.title} soundtrack") }
    val popular = AgeFilter.visible(trending, anti18).take(15).map {
        val name = it.title.display(TitlePref.ROMAJI)
        Soundtrack(it.key, it.title.display(LocalSettings.current.titlePref), it.cover, "$name soundtrack")
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.music_title))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(
                    stringResource(R.string.music_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZColors.Muted,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            if (own.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.music_yours)) }
                items(own, key = { "own:${it.key}" }) { SoundtrackRow(it) { context.openLink(spotifySearch(it.query)) } }
            }
            if (popular.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.music_trending)) }
                items(popular, key = { "top:${it.key}" }) { SoundtrackRow(it) { context.openLink(spotifySearch(it.query)) } }
            }
        }
    }
}

@Composable
private fun SoundtrackRow(item: Soundtrack, onOpen: () -> Unit) {
    val action = stringResource(R.string.open_spotify)
    Row(
        Modifier.fillMaxWidth().pressable(label = action, onClick = onOpen).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(item.cover, null, null, Modifier.size(52.dp).clip(MaterialTheme.shapes.extraSmall))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(action, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
        }
        Icon(painterResource(R.drawable.ic_external), contentDescription = null, tint = ZColors.Muted, modifier = Modifier.size(20.dp))
    }
}
