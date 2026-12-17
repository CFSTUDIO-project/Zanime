package app.zanime.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.LibraryItem
import app.zanime.data.ListStatus
import app.zanime.data.Shelf
import app.zanime.ui.LocalGraph
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Cover
import app.zanime.ui.components.MessagePanel
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZChip
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.components.ZTabs
import app.zanime.ui.components.pressable
import app.zanime.ui.nav.Routes
import app.zanime.ui.nav.ZNav
import app.zanime.ui.open
import app.zanime.ui.progressLabel
import app.zanime.ui.sharedCover
import app.zanime.ui.theme.ZColors

/** Index 0 is viewing history; the others are the statuses of the user's list. */
private val filters: List<ListStatus?> = listOf(null) + ListStatus.entries

@Composable
fun HistoryScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val items by graph.library.items.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    val shelf = if (tab == 0) Shelf.ANIME else Shelf.COMIC
    val status = filters[filter]
    val bucket = if (status == null) Bucket.HISTORY else Bucket.TRACKING
    val shown = items
        .filter { it.bucket == bucket && !it.deleted && it.shelf == shelf && (status == null || it.status == status) }
        .sortedByDescending { it.updatedAt }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.history_title)) {
            if (status == null && items.any { it.bucket == Bucket.HISTORY && !it.deleted }) {
                ZIconButton(R.drawable.ic_trash, stringResource(R.string.clear_history), { confirmClear = true })
            }
        }
        ZTabs(
            listOf(stringResource(R.string.home_tab_anime), stringResource(R.string.home_tab_comics)),
            tab,
            { tab = it },
            Modifier.padding(horizontal = 20.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filters.size) { index ->
                ZChip(filterLabel(filters[index], shelf), selected = index == filter, onClick = { filter = index })
            }
        }
        if (shown.isEmpty()) {
            MessagePanel(
                title = stringResource(R.string.history_empty),
                body = stringResource(R.string.history_empty_body),
                action = stringResource(R.string.browse),
                onAction = { nav.tab(Routes.HOME) },
                modifier = Modifier.padding(top = 24.dp),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(shown, key = { it.id }) { item ->
                    LibraryRow(
                        item,
                        onOpen = { nav.open(item) },
                        onRemove = { graph.library.remove(item.bucket, item.key) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    if (confirmClear) {
        ClearHistoryDialog(onConfirm = { graph.library.clear(Bucket.HISTORY) }, onDismiss = { confirmClear = false })
    }
}

@Composable
private fun filterLabel(status: ListStatus?, shelf: Shelf): String = stringResource(
    when (status) {
        null -> R.string.filter_history
        ListStatus.CURRENT -> if (shelf == Shelf.ANIME) R.string.list_watching else R.string.list_reading
        ListStatus.PLANNED -> R.string.list_planned
        ListStatus.COMPLETED -> R.string.list_completed
        ListStatus.ON_HOLD -> R.string.list_on_hold
    },
)

@Composable
private fun LibraryRow(item: LibraryItem, onOpen: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().pressable(label = item.title, onClick = onOpen).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(
            item.cover,
            null,
            null,
            Modifier.sharedCover(item.catalogId?.let { "library:$it" }).size(58.dp, 82.dp).clip(MaterialTheme.shapes.extraSmall),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(progressLabel(item), style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
        }
        ZIconButton(R.drawable.ic_close, stringResource(R.string.remove), onRemove, tint = ZColors.Muted)
    }
}

@Composable
fun ClearHistoryDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_history)) },
        text = { Text(stringResource(R.string.clear_history_body)) },
        confirmButton = {
            ZButton(stringResource(R.string.clear), {
                onConfirm()
                onDismiss()
            })
        },
        dismissButton = { ZButton(stringResource(R.string.cancel), onDismiss, kind = ButtonKind.Quiet) },
    )
}
