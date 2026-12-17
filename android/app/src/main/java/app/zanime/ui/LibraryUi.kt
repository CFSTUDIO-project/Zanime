package app.zanime.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.LibraryItem
import app.zanime.data.Shelf
import app.zanime.ui.nav.ZNav

private val comicNumber = Regex("^pc:ep(\\d+)")

/** Where the user got to, in the words that fit the kind of item. */
@Composable
fun progressLabel(item: LibraryItem): String {
    val total = item.total
    return when {
        item.bucket == Bucket.TRACKING && total != null -> stringResource(R.string.progress_of, item.progress, total)
        item.progress <= 0 && !item.key.startsWith("pc:") -> stringResource(R.string.opened)
        // Page 0 is the episode's title strip, so it counts as being on page 1.
        item.key.startsWith("pc:") && total != null ->
            stringResource(R.string.page_of, item.progress.coerceIn(1, total.coerceAtLeast(1)), total)
        item.key.startsWith("wm:") -> stringResource(R.string.progress_at, clock(item.progress))
        item.shelf == Shelf.ANIME -> stringResource(R.string.progress_episode, item.progress)
        else -> stringResource(R.string.progress_chapter, item.progress)
    }
}

fun ZNav.open(item: LibraryItem) {
    val id = item.catalogId
    val episode = comicNumber.find(item.key)?.groupValues?.get(1)?.toIntOrNull()
    when {
        id != null -> detail(id, "library")
        episode != null -> reader(episode)
        item.key.startsWith("wm:") -> player(item.key)
    }
}
