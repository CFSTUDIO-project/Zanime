package app.zanime.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.LibraryItem
import app.zanime.data.ListStatus
import app.zanime.data.LocalProfile
import app.zanime.data.Shelf
import app.zanime.ui.LocalGraph
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.pressable
import app.zanime.ui.nav.ZNav
import app.zanime.ui.open
import app.zanime.ui.sharedCover
import app.zanime.ui.theme.Anton
import app.zanime.ui.theme.Slant
import app.zanime.ui.theme.SmallSlant
import app.zanime.ui.theme.ZColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException

@Composable
fun ProfileScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val session by graph.auth.session.collectAsStateWithLifecycle()
    val profile by graph.settings.profile.collectAsStateWithLifecycle()
    val items by graph.library.items.collectAsStateWithLifecycle()
    var developer by rememberSaveable { mutableStateOf(false) }
    val userId = session?.account?.userId

    LaunchedEffect(userId) {
        if (userId == null) {
            developer = false
            return@LaunchedEffect
        }
        try {
            graph.cloud.profile(userId)?.let {
                graph.settings.saveProfile(LocalProfile(it.displayName, it.handle.orEmpty(), it.bio.orEmpty()))
            }
            developer = graph.cloud.isDeveloper()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline: the cached profile stays, and the badge only shows once the server confirms it.
        }
    }

    val live = items.filterNot { it.deleted }
    val favorites = live.filter { it.bucket == Bucket.FAVORITE }.sortedByDescending { it.updatedAt }
    val tracked = live.filter { it.bucket == Bucket.TRACKING }
    val name = profile.name.ifBlank { session?.account?.name.orEmpty() }.ifBlank { stringResource(R.string.guest) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(session?.account?.avatar, name)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (profile.handle.isNotBlank()) {
                            Text("@${profile.handle}", style = MaterialTheme.typography.bodyMedium, color = ZColors.Muted)
                        }
                        if (developer) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.developer_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = ZColors.Ink,
                                modifier = Modifier.background(ZColors.Violet, SmallSlant).padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (profile.bio.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(profile.bio, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Count(favorites.size, stringResource(R.string.count_favorites), Modifier.weight(1f))
                    Count(tracked.size, stringResource(R.string.count_list), Modifier.weight(1f))
                    Count(
                        tracked.count { it.status == ListStatus.COMPLETED },
                        stringResource(R.string.count_completed),
                        Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(16.dp))
                ZButton(
                    stringResource(R.string.edit_profile),
                    nav::editProfile,
                    kind = ButtonKind.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (favorites.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.no_favorites),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZColors.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                )
            }
        } else {
            favoriteSection("anime", R.string.favorite_anime, favorites.filter { it.shelf == Shelf.ANIME }, nav)
            favoriteSection("comics", R.string.favorite_comics, favorites.filter { it.shelf == Shelf.COMIC }, nav)
        }
    }
}

private fun LazyGridScope.favoriteSection(key: String, title: Int, items: List<LibraryItem>, nav: ZNav) {
    if (items.isEmpty()) return
    item(key = "$key-title", span = { GridItemSpan(maxLineSpan) }) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 10.dp))
    }
    items(items, key = { it.id }) { item ->
        Column(Modifier.animateItem().pressable(label = item.title, onClick = { nav.open(item) })) {
            Cover(
                item.cover,
                null,
                null,
                Modifier
                    .sharedCover(item.catalogId?.let { "library:$it" })
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.small),
            )
            Spacer(Modifier.height(6.dp))
            Text(item.title, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Avatar(url: String?, name: String) {
    Box(Modifier.size(76.dp).clip(Slant).background(ZColors.VioletDeep), contentAlignment = Alignment.Center) {
        Text(
            name.trim().take(1).uppercase(),
            fontFamily = Anton,
            style = MaterialTheme.typography.displaySmall,
            color = ZColors.Text,
        )
        if (url != null) {
            AsyncImage(url, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Count(value: Int, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier.background(ZColors.Panel, MaterialTheme.shapes.medium).padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(value.toString(), fontFamily = Anton, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.labelMedium, color = ZColors.Muted, maxLines = 1)
    }
}
