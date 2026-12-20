package app.zanime.ui.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.LibraryItem
import app.zanime.data.ListStatus
import app.zanime.data.Shelf
import app.zanime.data.VideoRef
import app.zanime.model.Kind
import app.zanime.model.Media
import app.zanime.model.MediaDetail
import app.zanime.model.OfficialEpisode
import app.zanime.safety.AgeFilter
import app.zanime.ui.Load
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MessagePanel
import app.zanime.ui.components.MetaLine
import app.zanime.ui.components.PosterRail
import app.zanime.ui.components.SectionTitle
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZChip
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.components.pressable
import app.zanime.ui.countryLabel
import app.zanime.ui.dateTime
import app.zanime.ui.formatLabel
import app.zanime.ui.nav.ZNav
import app.zanime.ui.openLink
import app.zanime.ui.sharedCover
import app.zanime.ui.spotifySearch
import app.zanime.ui.statusLabel
import app.zanime.ui.theme.Slant
import app.zanime.ui.theme.SlantBottom
import app.zanime.ui.theme.SmallSlant
import app.zanime.ui.theme.ZColors

private val episodeNumber = Regex("Episode (\\d+)")

@Composable
fun DetailScreen(nav: ZNav, id: Int, from: String) {
    val graph = LocalGraph.current
    val vm = viewModel { DetailViewModel(graph, id) }
    val state by vm.detail.collectAsStateWithLifecycle()
    val anti18 = LocalSettings.current.anti18
    val current = state
    val media = (current as? Load.Ready)?.value?.media ?: vm.preview

    if (media != null && AgeFilter.isHidden(media, anti18)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar("", nav::back)
            MessagePanel(
                title = stringResource(R.string.hidden_title),
                body = stringResource(if (media.isAdult == true) R.string.blocked_adult else R.string.blocked_body),
            )
        }
    } else if (media != null) {
        DetailContent(media, current, from, nav, vm)
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar("", nav::back)
            if (current is Load.Failed) ErrorPanel(current.error, vm::load) else Spinner()
        }
    }
}

@Composable
private fun DetailContent(media: Media, state: Load<MediaDetail>, from: String, nav: ZNav, vm: DetailViewModel) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val anti18 = LocalSettings.current.anti18
    val title = media.title.display(LocalSettings.current.titlePref)
    val list = rememberLazyListState()
    val detail = (state as? Load.Ready)?.value
    var reporting by rememberSaveable { mutableStateOf(false) }
    val collapsed by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }

    val episodesTitle = stringResource(R.string.episodes)
    val whereToWatch = stringResource(R.string.where_to_watch)
    val whereToRead = stringResource(R.string.where_to_read)
    val recommended = stringResource(R.string.recommendations)

    /**
     * Opening an official page is real history; nothing is recorded for just looking. YouTube and
     * Dailymotion links play in Zanime's player, every other official page in its browser window.
     */
    fun openOfficial(url: String, episode: Int) {
        graph.library.put(media.toLibrary(title, Bucket.HISTORY).copy(progress = episode, total = media.episodes))
        nav.open(url, title)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            item(key = "header") { Header(media, from, list) }
            item(key = "actions") { Actions(media, title) }
            item(key = "facts") { Facts(media, detail) }
            if (detail != null) {
                about(detail, media, title, nav)
                trailer(detail, title, nav)
                if (media.kind == Kind.ANIME && detail.officialEpisodes.isNotEmpty()) {
                    item(key = "episodes-title") { SectionTitle(episodesTitle) }
                    items(detail.officialEpisodes) { episode ->
                        EpisodeRow(episode) {
                            val number = episodeNumber.find(episode.title)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                            openOfficial(episode.url, number)
                        }
                    }
                }
                item(key = "where-title") { SectionTitle(if (media.kind == Kind.ANIME) whereToWatch else whereToRead) }
                item(key = "where") { Availability(media, detail) { openOfficial(it, 0) } }
                if (media.kind == Kind.ANIME) {
                    item(key = "soundtrack") {
                        ZButton(
                            stringResource(R.string.soundtrack),
                            { context.openLink(spotifySearch("${media.title.display(app.zanime.model.TitlePref.ROMAJI)} soundtrack")) },
                            icon = R.drawable.ic_music,
                            kind = ButtonKind.Secondary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                        )
                    }
                }
                val related = AgeFilter.visible(detail.recommendations, anti18).distinctBy { it.id }
                if (related.isNotEmpty()) {
                    item(key = "rec-title") { SectionTitle(recommended) }
                    item(key = "rec") { PosterRail(related, "rec", onOpen = { nav.detail(it.id, "rec") }) }
                }
                item(key = "footer") {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ZButton(
                            stringResource(R.string.data_from),
                            { detail.siteUrl?.let { nav.web(it, "AniList") } },
                            kind = ButtonKind.Quiet,
                        )
                        ZButton(stringResource(R.string.report), { reporting = true }, icon = R.drawable.ic_flag, kind = ButtonKind.Quiet)
                    }
                }
            } else if (state is Load.Failed) {
                item(key = "error") { ErrorPanel(state.error, vm::load) }
            } else {
                item(key = "loading") { Spinner(Modifier.fillMaxWidth().padding(40.dp)) }
            }
        }

        AnimatedVisibility(collapsed, enter = fadeIn(), exit = fadeOut()) {
            TopBar(title, nav::back, Modifier.background(ZColors.Ink).statusBarsPadding())
        }
        if (!collapsed) {
            ZIconButton(
                R.drawable.ic_back,
                stringResource(R.string.back),
                nav::back,
                Modifier.statusBarsPadding().padding(8.dp).background(ZColors.Ink.copy(alpha = 0.7f), SmallSlant),
            )
        }
    }

    if (reporting) ReportDialog(media, vm) { reporting = false }
}

private fun Media.toLibrary(title: String, bucket: Bucket) = LibraryItem(
    bucket = bucket,
    key = key,
    title = title,
    cover = cover,
    shelf = if (kind == Kind.ANIME) Shelf.ANIME else Shelf.COMIC,
    updatedAt = 0,
)

@Composable
private fun Header(media: Media, from: String, list: LazyListState) {
    val pref = LocalSettings.current.titlePref
    val still = LocalSettings.current.reduceMotion
    Box(Modifier.fillMaxWidth().height(340.dp)) {
        Box(Modifier.fillMaxWidth().height(260.dp).clip(SlantBottom)) {
            Cover(
                url = media.banner ?: media.cover,
                colorHex = media.coverColor,
                description = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    translationY = if (!still && list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset * 0.4f else 0f
                },
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to ZColors.Ink.copy(alpha = 0.55f),
                        0.45f to Color.Transparent,
                        1f to ZColors.Ink.copy(alpha = 0.9f),
                    ),
                ),
            )
        }
        Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
            Cover(
                url = media.cover,
                colorHex = media.coverColor,
                description = stringResource(R.string.cover_of, media.title.display(pref)),
                modifier = Modifier.sharedCover("$from:${media.id}").size(118.dp, 172.dp).clip(MaterialTheme.shapes.small),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                Text(media.title.display(pref), style = MaterialTheme.typography.headlineMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                media.title.alternates(pref).firstOrNull()?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(8.dp))
                MetaLine(listOfNotNull(formatLabel(media.format), media.year?.toString()))
                media.score?.let {
                    Text(stringResource(R.string.score_source, it), style = MaterialTheme.typography.labelMedium, color = ZColors.Tittle)
                }
            }
        }
    }
}

@Composable
private fun Actions(media: Media, title: String) {
    val graph = LocalGraph.current
    val items by graph.library.items.collectAsStateWithLifecycle()
    val favorite = items.any { it.bucket == Bucket.FAVORITE && it.key == media.key && !it.deleted }
    val tracking = items.firstOrNull { it.bucket == Bucket.TRACKING && it.key == media.key && !it.deleted }
    var menu by remember { mutableStateOf(false) }
    val total = if (media.kind == Kind.ANIME) media.episodes else media.chapters

    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ZButton(
                stringResource(if (favorite) R.string.favorited else R.string.favorite),
                { graph.library.toggleFavorite(media.toLibrary(title, Bucket.FAVORITE)) },
                icon = if (favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                kind = if (favorite) ButtonKind.Secondary else ButtonKind.Primary,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.weight(1f)) {
                val label = tracking?.status?.let { statusName(it, media.kind) } ?: stringResource(R.string.add_to_list)
                ZButton(
                    label,
                    { menu = true },
                    icon = if (tracking != null) R.drawable.ic_check else R.drawable.ic_plus,
                    kind = ButtonKind.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    ListStatus.entries.forEach { status ->
                        DropdownMenuItem(
                            text = { Text(statusName(status, media.kind)) },
                            onClick = {
                                menu = false
                                val item = tracking ?: media.toLibrary(title, Bucket.TRACKING)
                                val progress = if (status == ListStatus.COMPLETED && total != null) total else item.progress
                                graph.library.put(item.copy(status = status, progress = progress, total = total))
                            },
                        )
                    }
                    if (tracking != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.list_remove)) },
                            onClick = {
                                menu = false
                                graph.library.remove(Bucket.TRACKING, media.key)
                            },
                        )
                    }
                }
            }
        }
        if (tracking != null && tracking.status != ListStatus.PLANNED) {
            Spacer(Modifier.height(8.dp))
            ProgressStepper(media.kind, tracking) { graph.library.put(it) }
        }
    }
}

@Composable
private fun statusName(status: ListStatus, kind: Kind): String = stringResource(
    when (status) {
        ListStatus.CURRENT -> if (kind == Kind.ANIME) R.string.list_watching else R.string.list_reading
        ListStatus.PLANNED -> R.string.list_planned
        ListStatus.COMPLETED -> R.string.list_completed
        ListStatus.ON_HOLD -> R.string.list_on_hold
    },
)

@Composable
private fun ProgressStepper(kind: Kind, item: LibraryItem, onChange: (LibraryItem) -> Unit) {
    val total = item.total
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(if (kind == Kind.ANIME) R.string.progress_episodes else R.string.progress_chapters),
            style = MaterialTheme.typography.bodyMedium,
            color = ZColors.Muted,
            modifier = Modifier.weight(1f),
        )
        ZIconButton(R.drawable.ic_minus, stringResource(R.string.decrease), {
            if (item.progress > 0) onChange(item.copy(progress = item.progress - 1, status = ListStatus.CURRENT))
        })
        Text(
            if (total != null) "${item.progress} / $total" else item.progress.toString(),
            style = MaterialTheme.typography.titleMedium,
        )
        ZIconButton(R.drawable.ic_plus, stringResource(R.string.increase), {
            if (total == null || item.progress < total) {
                val next = item.progress + 1
                val status = if (next == total) ListStatus.COMPLETED else ListStatus.CURRENT
                onChange(item.copy(progress = next, status = status))
            }
        })
    }
}

/** Facts the source actually provided. Nothing is filled in with guesses. */
@Composable
private fun Facts(media: Media, detail: MediaDetail?) {
    val format = formatLabel(media.format)
    val status = statusLabel(media.status)
    val origin = countryLabel(media.country)
    val facts = listOfNotNull(
        format?.let { stringResource(R.string.fact_format) to it },
        status?.let { stringResource(R.string.fact_status) to it },
        media.year?.let { stringResource(R.string.fact_year) to it.toString() },
        media.episodes?.let { stringResource(R.string.fact_episodes) to it.toString() },
        media.chapters?.let { stringResource(R.string.fact_chapters) to it.toString() },
        detail?.volumes?.let { stringResource(R.string.fact_volumes) to it.toString() },
        detail?.duration?.let { stringResource(R.string.fact_duration) to stringResource(R.string.duration_minutes, it) },
        detail?.studios?.firstOrNull()?.let { stringResource(R.string.fact_studio) to it },
        origin?.let { stringResource(R.string.fact_origin) to it },
        stringResource(R.string.fact_age) to
            stringResource(if (media.isAdult == true) R.string.age_adult else R.string.age_not_provided),
    )
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .background(ZColors.Panel, MaterialTheme.shapes.medium)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        facts.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = ZColors.Muted)
                        Text(value, style = MaterialTheme.typography.titleSmall)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun LazyListScope.about(detail: MediaDetail, media: Media, title: String, nav: ZNav) {
    val airingAt = detail.nextAiringAt
    val episode = detail.nextEpisode
    if (airingAt != null && episode != null) {
        item(key = "next") {
            Text(
                stringResource(R.string.next_episode, episode, dateTime(airingAt * 1000)),
                style = MaterialTheme.typography.bodyMedium,
                color = ZColors.Periwinkle,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            )
        }
    }
    item(key = "genres") {
        FlowRow(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            media.genres.forEach { genre ->
                ZChip(genre, selected = false, onClick = { nav.search(genre = genre, kind = media.kind) })
            }
        }
    }
    item(key = "synopsis") {
        var open by rememberSaveable { mutableStateOf(false) }
        Column(Modifier.animateContentSize()) {
            SectionTitle(stringResource(R.string.synopsis))
            val text = media.description
            Text(
                text ?: stringResource(R.string.no_synopsis),
                style = MaterialTheme.typography.bodyMedium,
                color = if (text == null) ZColors.Muted else ZColors.Text,
                maxLines = if (open) Int.MAX_VALUE else 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (text != null && text.length > 280) {
                ZButton(
                    stringResource(if (open) R.string.read_less else R.string.read_more),
                    { open = !open },
                    kind = ButtonKind.Quiet,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            val alternates = (media.title.alternates(app.zanime.model.TitlePref.ROMAJI) + detail.synonyms)
                .filter { it != title }.distinct().take(5)
            if (alternates.isNotEmpty()) {
                Text(
                    stringResource(R.string.alternate_names),
                    style = MaterialTheme.typography.labelMedium,
                    color = ZColors.Muted,
                    modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                )
                Text(
                    alternates.joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}

/** The catalog's official trailer, played by its own host's embedded player. */
private fun LazyListScope.trailer(detail: MediaDetail, title: String, nav: ZNav) {
    val trailer = detail.trailer ?: return
    val ref = VideoRef.trailer(trailer.site, trailer.id) ?: return
    item(key = "trailer-title") { SectionTitle(stringResource(R.string.trailer)) }
    item(key = "trailer") {
        val heading = stringResource(R.string.trailer_of, title)
        TrailerCard(ref, trailer.thumbnail) { nav.video(ref, heading) }
    }
}

@Composable
private fun TrailerCard(ref: VideoRef, thumbnail: String?, onPlay: () -> Unit) {
    val label = stringResource(R.string.trailer_play)
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .pressable(label = label, onClick = onPlay)
            .clip(MaterialTheme.shapes.medium),
    ) {
        Cover(thumbnail ?: ref.thumbnail, null, null, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.5f to Color.Transparent, 1f to ZColors.Ink.copy(alpha = 0.75f)),
            ),
        )
        Box(
            Modifier.align(Alignment.Center).size(68.dp, 48.dp).clip(Slant).background(ZColors.Violet),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_play), contentDescription = null, tint = ZColors.Ink, modifier = Modifier.size(26.dp))
        }
        Text(
            ref.site.label,
            style = MaterialTheme.typography.labelMedium,
            color = ZColors.Text,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
}

@Composable
private fun EpisodeRow(episode: OfficialEpisode, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(label = episode.title, onClick = onOpen).padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(episode.thumbnail, null, null, Modifier.size(120.dp, 68.dp).clip(MaterialTheme.shapes.small))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(episode.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.watch_on, episode.site), style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
        }
    }
}

/** Says plainly that Zanime has no licensed copy, and points to official services. */
@Composable
private fun Availability(media: Media, detail: MediaDetail, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(
            stringResource(R.string.content_unavailable),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            stringResource(
                when {
                    detail.officialLinks.isEmpty() -> R.string.no_official_links
                    media.kind == Kind.ANIME -> R.string.unavailable_anime
                    else -> R.string.unavailable_comic
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = ZColors.Muted,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            detail.officialLinks.forEach { link ->
                val name = if (link.language != null) "${link.site} (${link.language})" else link.site
                ZButton(name, { onOpen(link.url) }, icon = R.drawable.ic_external, kind = ButtonKind.Secondary)
            }
        }
    }
}
