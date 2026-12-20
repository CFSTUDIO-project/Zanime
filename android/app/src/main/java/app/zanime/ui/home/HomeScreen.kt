package app.zanime.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.Classic
import app.zanime.data.ComicEpisode
import app.zanime.data.OfficialVideo
import app.zanime.data.LibraryItem
import app.zanime.data.Shelf
import app.zanime.model.CatalogFilters
import app.zanime.model.HomeAnime
import app.zanime.model.HomeComics
import app.zanime.model.Kind
import app.zanime.model.Media
import app.zanime.safety.AgeFilter
import app.zanime.ui.Load
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MetaLine
import app.zanime.ui.components.PlayBadge
import app.zanime.ui.components.PosterRail
import app.zanime.ui.components.RailPlaceholder
import app.zanime.ui.components.RankRow
import app.zanime.ui.components.SectionTitle
import app.zanime.ui.components.ZChip
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.components.ZTabs
import app.zanime.ui.components.pressable
import app.zanime.ui.components.shimmer
import app.zanime.ui.errorMessageRes
import app.zanime.ui.formatLabel
import app.zanime.ui.nav.ZNav
import app.zanime.ui.open
import app.zanime.ui.progressLabel
import app.zanime.ui.sharedCover
import app.zanime.ui.theme.SlantBottom
import app.zanime.ui.theme.ZColors
import app.zanime.ui.toast
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val vm = viewModel { HomeViewModel(graph) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val items by graph.library.items.collectAsStateWithLifecycle()
    val anime by vm.anime.collectAsStateWithLifecycle()
    val comics by vm.comics.collectAsStateWithLifecycle()
    val classics by vm.classics.collectAsStateWithLifecycle()
    val official by vm.official.collectAsStateWithLifecycle()
    val free by vm.free.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val problem by vm.refreshProblem.collectAsStateWithLifecycle()
    val animeList = rememberLazyListState()
    val comicsList = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(tab) { if (tab == 0) vm.openAnime() else vm.openComics() }
    LaunchedEffect(problem) {
        problem?.let {
            context.toast(context.getString(errorMessageRes(it)))
            vm.problemShown()
        }
    }

    // "Continue" only ever shows things that were really opened.
    val history = remember(items) {
        items.filter { it.bucket == Bucket.HISTORY && !it.deleted }.sortedByDescending { it.updatedAt }.take(12)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Header(onSearch = { nav.search() })
        ZTabs(
            labels = listOf(stringResource(R.string.home_tab_anime), stringResource(R.string.home_tab_comics)),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refresh(tab == 1) },
            modifier = Modifier.fillMaxSize(),
        ) {
            val still = LocalSettings.current.reduceMotion
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    if (still) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 10 * direction }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(tween(260)) { -it / 10 * direction })
                    }
                },
                label = "feed",
            ) { page ->
                if (page == 0) {
                    AnimeFeed(anime, classics, official, history.filter { it.shelf == Shelf.ANIME }, animeList, nav, vm::loadAnime)
                } else {
                    ComicsFeed(comics, free, history.filter { it.shelf == Shelf.COMIC }, comicsList, nav, vm::loadComics)
                }
            }
        }
    }
}

@Composable
private fun Header(onSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Zanime" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.brand_mark), contentDescription = null, modifier = Modifier.height(26.dp))
            Spacer(Modifier.width(3.dp))
            Text("anime", style = MaterialTheme.typography.titleLarge, fontSize = 24.sp)
        }
        ZIconButton(R.drawable.ic_search, stringResource(R.string.search), onSearch)
    }
}

@Composable
private fun AnimeFeed(
    state: Load<HomeAnime>,
    classics: Load<List<Classic>>,
    official: Load<List<OfficialVideo>>,
    history: List<LibraryItem>,
    list: LazyListState,
    nav: ZNav,
    onRetry: () -> Unit,
) {
    val anti18 = LocalSettings.current.anti18
    val titles = FeedTitles(
        resume = stringResource(R.string.continue_watching),
        trending = stringResource(R.string.rail_trending),
        season = stringResource(R.string.rail_season),
        official = stringResource(R.string.rail_official),
        classics = stringResource(R.string.rail_classics),
        top = stringResource(R.string.rail_top),
        genres = stringResource(R.string.rail_genres),
    )
    LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        if (state is Load.Ready) {
            val home = state.value
            val trending = AgeFilter.visible(home.trending, anti18)
            item(key = "hero") { Hero(trending.take(5), "hero") { nav.detail(it.id, "hero") } }
            continueSection(titles.resume, history, nav)
            mediaRail("trending", titles.trending, trending.drop(5), nav)
            mediaRail("season", titles.season, AgeFilter.visible(home.seasonal, anti18), nav)
            officialSection(titles.official, official, nav)
            classicsSection(titles.classics, classics, nav)
            rankedSection(titles.top, AgeFilter.visible(home.top, anti18).take(10), nav)
            genreSection(titles.genres, Kind.ANIME, nav)
        } else {
            if (state is Load.Failed) {
                item(key = "error") { ErrorPanel(state.error, onRetry) }
            } else {
                item(key = "loading") { LoadingFeed() }
            }
            continueSection(titles.resume, history, nav)
            officialSection(titles.official, official, nav)
            classicsSection(titles.classics, classics, nav)
        }
    }
}

@Composable
private fun ComicsFeed(
    state: Load<HomeComics>,
    free: Load<List<ComicEpisode>>,
    history: List<LibraryItem>,
    list: LazyListState,
    nav: ZNav,
    onRetry: () -> Unit,
) {
    val anti18 = LocalSettings.current.anti18
    val resume = stringResource(R.string.continue_reading)
    val trendingTitle = stringResource(R.string.rail_trending)
    val manhwa = stringResource(R.string.rail_manhwa)
    val manhua = stringResource(R.string.rail_manhua)
    val freeTitle = stringResource(R.string.rail_free)
    val seeAll = stringResource(R.string.see_all)
    val topTitle = stringResource(R.string.rail_top)
    val genres = stringResource(R.string.rail_genres)
    LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        val freeSection: LazyListScope.() -> Unit = {
            if (free is Load.Ready) {
                item(key = "free-title") { SectionTitle(freeTitle, action = seeAll, onAction = nav::comics) }
                item(key = "free") { EpisodeRail(free.value, nav) }
            }
        }
        if (state is Load.Ready) {
            val home = state.value
            val trending = AgeFilter.visible(home.trending, anti18)
            item(key = "hero") { Hero(trending.take(5), "comic-hero") { nav.detail(it.id, "comic-hero") } }
            continueSection(resume, history, nav)
            mediaRail("comic-trending", trendingTitle, trending.drop(5), nav)
            freeSection()
            mediaRail("manhwa", manhwa, AgeFilter.visible(home.manhwa, anti18), nav)
            mediaRail("manhua", manhua, AgeFilter.visible(home.manhua, anti18), nav)
            rankedSection(topTitle, AgeFilter.visible(home.top, anti18).take(10), nav)
            genreSection(genres, Kind.MANGA, nav)
        } else {
            if (state is Load.Failed) {
                item(key = "error") { ErrorPanel(state.error, onRetry) }
            } else {
                item(key = "loading") { LoadingFeed() }
            }
            continueSection(resume, history, nav)
            freeSection()
        }
    }
}

private data class FeedTitles(
    val resume: String,
    val trending: String,
    val season: String,
    val official: String,
    val classics: String,
    val top: String,
    val genres: String,
)

private fun LazyListScope.continueSection(title: String, history: List<LibraryItem>, nav: ZNav) {
    if (history.isEmpty()) return
    item(key = "continue-title") { SectionTitle(title) }
    item(key = "continue") { ContinueRail(history) { nav.open(it) } }
}

private fun LazyListScope.mediaRail(key: String, title: String, media: List<Media>, nav: ZNav) {
    if (media.isEmpty()) return
    item(key = "$key-title") { SectionTitle(title) }
    item(key = key) { PosterRail(media.distinctBy { it.id }, key, onOpen = { nav.detail(it.id, key) }) }
}

private fun LazyListScope.classicsSection(title: String, classics: Load<List<Classic>>, nav: ZNav) {
    if (classics !is Load.Ready) return
    item(key = "classics-title") { SectionTitle(title, action = stringResource(R.string.see_all), onAction = nav::classics) }
    item(key = "classics") { ClassicsRail(classics.value) { nav.player(it.key) } }
}

private fun LazyListScope.officialSection(title: String, official: Load<List<OfficialVideo>>, nav: ZNav) {
    if (official !is Load.Ready) return
    item(key = "official-title") { SectionTitle(title, action = stringResource(R.string.see_all), onAction = nav::official) }
    item(key = "official") {
        OfficialRail(official.value.take(10)) { video -> video.ref?.let { nav.video(it, video.title) } }
    }
}

private fun LazyListScope.rankedSection(title: String, media: List<Media>, nav: ZNav) {
    if (media.isEmpty()) return
    item(key = "top-title") { SectionTitle(title) }
    itemsIndexed(media.distinctBy { it.id }, key = { _, it -> "top-${it.id}" }) { index, item ->
        RankRow(index + 1, item) { nav.detail(item.id, "rank") }
    }
}

private fun LazyListScope.genreSection(title: String, kind: Kind, nav: ZNav) {
    item(key = "genres-title") { SectionTitle(title) }
    item(key = "genres") {
        FlowRow(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CatalogFilters.genres.forEach { genre ->
                ZChip(genre, selected = false, onClick = { nav.search(genre = genre, kind = kind) })
            }
        }
    }
}

@Composable
private fun LoadingFeed() {
    Column {
        Box(Modifier.fillMaxWidth().height(300.dp).clip(SlantBottom).shimmer())
        Spacer(Modifier.height(24.dp))
        RailPlaceholder()
        Spacer(Modifier.height(24.dp))
        RailPlaceholder()
    }
}

/** The five titles trending now, one page each, with the banner drifting behind the cover. */
@Composable
private fun Hero(media: List<Media>, rail: String, onOpen: (Media) -> Unit) {
    if (media.isEmpty()) return
    val pager = rememberPagerState { media.size }
    if (!LocalSettings.current.reduceMotion) {
        LaunchedEffect(pager, media.size) {
            while (true) {
                delay(6000)
                if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % media.size)
            }
        }
    }
    Column(Modifier.padding(top = 4.dp)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height(300.dp)) { page ->
            HeroPage(media[page], rail, page, pager, onOpen)
        }
        Row(Modifier.padding(start = 20.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(media.size) { index ->
                val selected = pager.currentPage == index
                val width by animateDpAsState(if (selected) 22.dp else 8.dp, label = "dot")
                Box(
                    Modifier
                        .size(width, 4.dp)
                        .background(if (selected) ZColors.Violet else ZColors.Line),
                )
            }
        }
    }
}

@Composable
private fun HeroPage(media: Media, rail: String, page: Int, pager: PagerState, onOpen: (Media) -> Unit) {
    val title = media.title.display(LocalSettings.current.titlePref)
    val still = LocalSettings.current.reduceMotion
    Box(Modifier.fillMaxSize().pressable(label = title) { onOpen(media) }) {
        Box(Modifier.fillMaxSize().clip(SlantBottom)) {
            Cover(
                url = media.banner ?: media.cover,
                colorHex = media.coverColor,
                description = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                    scaleX = 1.16f
                    scaleY = 1.16f
                    translationX = if (still) 0f else offset * size.width * 0.13f
                },
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.1f to ZColors.Ink.copy(alpha = 0.25f), 1f to ZColors.Ink.copy(alpha = 0.96f)),
                ),
            )
        }
        // The gutter line along the slanted edge.
        Canvas(Modifier.fillMaxSize()) {
            drawLine(
                brush = Brush.horizontalGradient(listOf(ZColors.Violet, Color.Transparent)),
                start = Offset(0f, size.height - 1.dp.toPx()),
                end = Offset(size.width, size.height - SlantBottom.rise.toPx()),
                strokeWidth = 2.dp.toPx(),
            )
        }
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 34.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Cover(
                url = media.cover,
                colorHex = media.coverColor,
                description = null,
                modifier = Modifier
                    .sharedCover("$rail:${media.id}")
                    .size(98.dp, 142.dp)
                    .clip(MaterialTheme.shapes.small),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                MetaLine(
                    listOfNotNull(
                        formatLabel(media.format),
                        media.year?.toString(),
                        media.score?.let { stringResource(R.string.score_short, it) },
                    ),
                )
                Text(
                    media.genres.take(3).joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = ZColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ContinueRail(history: List<LibraryItem>, onOpen: (LibraryItem) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(history, key = { it.key }) { item ->
            Row(
                Modifier
                    .width(248.dp)
                    .pressable(label = item.title) { onOpen(item) }
                    .clip(MaterialTheme.shapes.medium)
                    .background(ZColors.Panel)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(item.cover, null, null, Modifier.size(52.dp, 72.dp).clip(MaterialTheme.shapes.extraSmall))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(progressLabel(item), style = MaterialTheme.typography.bodySmall, color = ZColors.Muted, maxLines = 1)
                    val total = item.total
                    if (total != null && total > 0) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (item.progress.toFloat() / total).coerceIn(0f, 1f) },
                            color = ZColors.Violet,
                            trackColor = ZColors.Line,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicsRail(classics: List<Classic>, onOpen: (Classic) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(classics, key = { it.file }) { classic ->
            Column(Modifier.width(220.dp).pressable(label = classic.title) { onOpen(classic) }) {
                Box {
                    Cover(
                        classic.thumbnail,
                        null,
                        null,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small),
                    )
                    PlayBadge(Modifier.align(Alignment.BottomEnd).padding(8.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(classic.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(classic.year.toString(), style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
            }
        }
    }
}

@Composable
private fun OfficialRail(videos: List<OfficialVideo>, onOpen: (OfficialVideo) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(videos, key = { it.id }) { video ->
            Column(Modifier.width(220.dp).pressable(label = video.title) { onOpen(video) }) {
                Box {
                    Cover(
                        video.thumbnail,
                        null,
                        null,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small),
                    )
                    PlayBadge(Modifier.align(Alignment.BottomEnd).padding(8.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(video.channel, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EpisodeRail(episodes: List<ComicEpisode>, nav: ZNav) {
    val language = LocalSettings.current.comicLanguage
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(episodes.asReversed().take(12), key = { it.id }) { episode ->
            Column(Modifier.width(200.dp).pressable(label = episode.title) { nav.reader(episode.number) }) {
                Cover(
                    episode.pageUrl(language, 0),
                    null,
                    null,
                    Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(MaterialTheme.shapes.small),
                )
                Spacer(Modifier.height(8.dp))
                Text(episode.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.episode_number, episode.number),
                    style = MaterialTheme.typography.bodySmall,
                    color = ZColors.Muted,
                )
            }
        }
    }
}
