package app.zanime.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zanime.R
import app.zanime.model.CatalogFilters
import app.zanime.model.Kind
import app.zanime.model.Media
import app.zanime.model.SearchRequest
import app.zanime.safety.AgeFilter
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MessagePanel
import app.zanime.ui.components.MetaLine
import app.zanime.ui.components.ScoreBadge
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZChip
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.components.ZTabs
import app.zanime.ui.components.pressable
import app.zanime.ui.countryLabel
import app.zanime.ui.errorMessage
import app.zanime.ui.formatLabel
import app.zanime.ui.nav.ZNav
import app.zanime.ui.sharedCover
import app.zanime.ui.statusLabel
import app.zanime.ui.theme.Slant
import app.zanime.ui.theme.ZColors

@Composable
fun SearchScreen(nav: ZNav, genre: String?, tag: String?, kind: Kind?) {
    val graph = LocalGraph.current
    val vm = viewModel {
        SearchViewModel(graph, SearchRequest(genres = setOfNotNull(genre), tags = setOfNotNull(tag), kind = kind))
    }
    val request by vm.request.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        if (request.isBlank) focus.requestFocus()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ZIconButton(R.drawable.ic_back, stringResource(R.string.back), nav::back)
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(Slant).background(ZColors.Panel2).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_search), null, tint = ZColors.Muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                val hint = stringResource(R.string.search_hint)
                BasicTextField(
                    value = vm.text,
                    onValueChange = vm::type,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = ZColors.Text),
                    cursorBrush = SolidColor(ZColors.Violet),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        vm.saveTerm()
                        keyboard?.hide()
                    }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    decorationBox = { field ->
                        Box {
                            if (vm.text.isEmpty()) {
                                Text(hint, style = MaterialTheme.typography.bodyLarge, color = ZColors.Muted, maxLines = 1)
                            }
                            field()
                        }
                    },
                )
                if (vm.text.isNotEmpty()) {
                    ZIconButton(R.drawable.ic_close, stringResource(R.string.clear), { vm.type("") }, tint = ZColors.Muted)
                }
            }
            Box {
                ZIconButton(R.drawable.ic_filter, stringResource(R.string.filters), {
                    keyboard?.hide()
                    filtersOpen = true
                })
                if (request.activeFilterCount > 0) {
                    Text(
                        request.activeFilterCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = ZColors.Ink,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .background(ZColors.Violet, MaterialTheme.shapes.extraSmall)
                            .padding(horizontal = 5.dp),
                    )
                }
            }
        }
        ZTabs(
            labels = listOf(
                stringResource(R.string.tab_all),
                stringResource(R.string.tab_anime),
                stringResource(R.string.tab_comics),
            ),
            selected = when (request.kind) {
                null -> 0
                Kind.ANIME -> 1
                Kind.MANGA -> 2
            },
            onSelect = { index ->
                val next = listOf(null, Kind.ANIME, Kind.MANGA)[index]
                vm.change(request.copy(kind = next, format = null))
            },
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        if (request.isBlank) {
            SearchStart(onTerm = { vm.type(it) }, onGenre = { vm.change(request.copy(genres = setOf(it))) })
        } else {
            Results(vm, results, request, nav)
        }
    }

    if (filtersOpen) {
        FilterSheet(
            request = request,
            onApply = {
                filtersOpen = false
                vm.change(it)
            },
            onDismiss = { filtersOpen = false },
        )
    }
}

@Composable
private fun SearchStart(onTerm: (String) -> Unit, onGenre: (String) -> Unit) {
    val graph = LocalGraph.current
    val recent = LocalSettings.current.recentSearches
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        if (recent.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.recent_searches), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                ZButton(
                    stringResource(R.string.clear),
                    { graph.settings.update { it.copy(recentSearches = emptyList()) } },
                    kind = ButtonKind.Quiet,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { term -> ZChip(term, selected = false, onClick = { onTerm(term) }) }
            }
            Spacer(Modifier.height(24.dp))
        }
        Text(stringResource(R.string.rail_genres), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogFilters.genres.forEach { genre -> ZChip(genre, selected = false, onClick = { onGenre(genre) }) }
        }
    }
}

@Composable
private fun Results(vm: SearchViewModel, results: SearchResults, request: SearchRequest, nav: ZNav) {
    val anti18 = LocalSettings.current.anti18
    val visible = remember(results.items, anti18) { AgeFilter.visible(results.items, anti18) }
    val hidden = results.items.size - visible.size
    val error = results.error

    // Keep going if the filter removed most of a page.
    LaunchedEffect(results.page, visible.size) {
        if (visible.size < 8 && results.page in 1..4) vm.loadMore()
    }

    when {
        results.items.isEmpty() && results.loading -> Spinner()
        results.items.isEmpty() && error != null -> ErrorPanel(error, vm::retry)
        results.items.isEmpty() -> MessagePanel(
            title = stringResource(R.string.no_results),
            body = stringResource(R.string.no_results_body),
        )
        visible.isEmpty() && !results.hasNext -> MessagePanel(
            title = stringResource(R.string.hidden_title),
            body = stringResource(R.string.hidden_count, hidden),
        )
        else -> {
            val list = rememberLazyListState()
            var shownFor by rememberSaveable { mutableStateOf(request.toString()) }
            LaunchedEffect(request) {
                if (shownFor != request.toString()) {
                    list.scrollToItem(0)
                    shownFor = request.toString()
                }
            }
            val nearEnd by remember {
                derivedStateOf {
                    val info = list.layoutInfo
                    (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 4
                }
            }
            LaunchedEffect(nearEnd, results.page) {
                if (nearEnd) vm.loadMore()
            }
            LazyColumn(state = list, contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
                items(visible, key = { it.id }) { media ->
                    ResultRow(media) {
                        vm.saveTerm()
                        nav.detail(media.id, "search")
                    }
                }
                item(key = "footer") {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (results.loading) Spinner(Modifier.size(48.dp))
                        if (error != null) {
                            Text(errorMessage(error), color = ZColors.Muted, style = MaterialTheme.typography.bodySmall)
                            ZButton(stringResource(R.string.retry), vm::retry, kind = ButtonKind.Quiet)
                        }
                        if (hidden > 0) {
                            Text(
                                stringResource(R.string.hidden_count, hidden),
                                style = MaterialTheme.typography.bodySmall,
                                color = ZColors.Muted,
                            )
                        }
                        Text(
                            stringResource(R.string.data_from),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZColors.Faint,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(media: Media, onOpen: () -> Unit) {
    val pref = LocalSettings.current.titlePref
    val title = media.title.display(pref)
    Row(Modifier.fillMaxWidth().pressable(label = title, onClick = onOpen).padding(horizontal = 20.dp, vertical = 10.dp)) {
        Cover(
            url = media.cover,
            colorHex = media.coverColor,
            description = null,
            modifier = Modifier.sharedCover("search:${media.id}").size(82.dp, 118.dp).clip(MaterialTheme.shapes.small),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            media.title.alternates(pref).firstOrNull()?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            MetaLine(
                listOfNotNull(
                    formatLabel(media.format),
                    countryLabel(media.country.takeIf { media.kind == Kind.MANGA }),
                    statusLabel(media.status),
                    media.year?.toString(),
                ),
            )
            if (media.genres.isNotEmpty()) {
                Text(
                    media.genres.take(3).joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = ZColors.Tittle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            media.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            media.score?.let {
                Spacer(Modifier.height(6.dp))
                ScoreBadge(it)
            }
        }
    }
}
