package app.zanime.ui.comics

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zanime.R
import app.zanime.data.Bucket
import app.zanime.data.ComicEpisode
import app.zanime.data.LibraryItem
import app.zanime.data.PepperCarrot
import app.zanime.data.Shelf
import app.zanime.ui.Load
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MessagePanel
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.nav.ZNav
import app.zanime.ui.openLink
import app.zanime.ui.theme.ZColors
import coil3.compose.AsyncImage
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive

private enum class AutoScroll { OFF, RUNNING, PAUSED }

@Composable
fun ReaderScreen(nav: ZNav, episode: Int) {
    val graph = LocalGraph.current
    val vm = viewModel { ComicsViewModel(graph) }
    val state by vm.episodes.collectAsStateWithLifecycle()
    val current = state
    val comic = (current as? Load.Ready)?.value?.firstOrNull { it.number == episode }

    if (comic != null) {
        val next = (current as Load.Ready).value.firstOrNull { it.number > episode }
        Reader(comic, next, nav)
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(stringResource(R.string.comics_title), nav::back)
            when (current) {
                Load.Loading -> Spinner()
                is Load.Failed -> ErrorPanel(current.error, vm::load)
                is Load.Ready -> MessagePanel(stringResource(R.string.content_unavailable), stringResource(R.string.error_404))
            }
        }
    }
}

@Composable
private fun Reader(comic: ComicEpisode, next: ComicEpisode?, nav: ZNav) {
    val graph = LocalGraph.current
    val settings = LocalSettings.current
    val context = LocalContext.current
    val language = comic.language(settings.comicLanguage)
    val start = remember(comic.key) {
        val saved = graph.library.find(Bucket.HISTORY, comic.key)?.progress ?: 0
        if (saved >= comic.pages) 0 else saved
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    var bars by rememberSaveable { mutableStateOf(true) }
    var scrolling by rememberSaveable { mutableStateOf(AutoScroll.OFF) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var speed by remember { mutableFloatStateOf(settings.autoScrollSpeed) }

    // The page at the top of the screen, or the last page once the end is in view.
    val page by remember(comic.key) {
        derivedStateOf {
            when {
                list.layoutInfo.totalItemsCount > 0 && !list.canScrollForward -> comic.pages
                else -> list.firstVisibleItemIndex.coerceAtMost(comic.pages)
            }
        }
    }

    fun saveProgress(at: Int) {
        graph.library.put(
            LibraryItem(
                bucket = Bucket.HISTORY,
                key = comic.key,
                title = "Pepper&Carrot: ${comic.title}",
                cover = comic.pageUrl(language, 1),
                shelf = Shelf.COMIC,
                progress = at,
                total = comic.pages,
                updatedAt = 0,
            ),
        )
    }

    LaunchedEffect(comic.key) {
        snapshotFlow { page }.distinctUntilChanged().collectLatest {
            delay(600)
            saveProgress(it)
        }
    }
    DisposableEffect(comic.key) { onDispose { saveProgress(page) } }

    KeepAwake()
    SystemBars(visible = bars)
    AutoScroller(list, scrolling, speed) { scrolling = it }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { bars = !bars } }
                .pointerInput(Unit) { detectPinch { zoom = (zoom * it).coerceIn(1f, 3f) } },
        ) {
            val contentWidth = maxWidth * zoom
            Box(Modifier.horizontalScroll(rememberScrollState(), enabled = zoom > 1f)) {
                LazyColumn(Modifier.width(contentWidth).fillMaxHeight(), state = list) {
                    items(comic.pageCount) { index -> ComicPage(comic.pageUrl(language, index), index, comic.pages) }
                    item { EndOfEpisode(next, nav) { context.openLink(PepperCarrot.LICENSE_URL) } }
                }
            }
        }

        AnimatedVisibility(
            bars,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
        ) {
            TopBar(
                comic.title,
                nav::back,
                Modifier.background(ZColors.Ink.copy(alpha = 0.94f)).statusBarsPadding(),
            ) {
                LanguageMenu(comic.languages, language) { code -> graph.settings.update { it.copy(comicLanguage = code) } }
            }
        }

        AnimatedVisibility(
            bars,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            Controls(
                page = page,
                pages = comic.pages,
                scrolling = scrolling,
                speed = speed,
                zoomed = zoom > 1f,
                onScrolling = {
                    scrolling = it
                    if (it == AutoScroll.RUNNING) bars = false
                },
                onSpeed = { speed = it },
                onSpeedSettled = { graph.settings.update { it.copy(autoScrollSpeed = speed) } },
                onZoom = { zoom = if (zoom > 1f) 1f else 1.6f },
            )
        }
    }
}

/** Two fingers zoom; one finger is left to scrolling. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectPinch(onZoom: (Float) -> Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
                val change = event.calculateZoom()
                if (change != 1f) onZoom(change)
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

/** Scrolls at a steady speed; touching the page pauses it. */
@Composable
private fun AutoScroller(list: LazyListState, state: AutoScroll, speed: Float, onState: (AutoScroll) -> Unit) {
    val density = LocalDensity.current
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged && state == AutoScroll.RUNNING) onState(AutoScroll.PAUSED) }
    LaunchedEffect(state, speed) {
        if (state != AutoScroll.RUNNING) return@LaunchedEffect
        val perSecond = with(density) { speed.dp.toPx() }
        var last = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            val step = perSecond * ((now - last) / 1_000_000_000f)
            last = now
            try {
                list.scrollBy(step)
            } catch (e: CancellationException) {
                // A finger on the screen takes priority over this scroll.
                if (!isActive) throw e
            }
            if (!list.canScrollForward) {
                onState(AutoScroll.OFF)
                break
            }
        }
    }
}

@Composable
private fun ComicPage(url: String, index: Int, pages: Int) {
    var ratio by rememberSaveable(url) { mutableFloatStateOf(if (index == 0) 2.4f else 0.71f) }
    var failed by remember(url) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(ZColors.Panel), contentAlignment = Alignment.Center) {
        if (failed) {
            Text(
                stringResource(R.string.page_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = ZColors.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxSize().clickable { failed = false }.padding(32.dp),
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = stringResource(R.string.page_of, index.coerceAtLeast(1), pages),
                contentScale = ContentScale.FillWidth,
                onSuccess = { state ->
                    val image = state.result.image
                    if (image.width > 0 && image.height > 0) ratio = image.width.toFloat() / image.height
                },
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun EndOfEpisode(next: ComicEpisode?, nav: ZNav, onLicense: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (next != null) {
            Text(next.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            ZButton(stringResource(R.string.next_episode_button), { nav.nextEpisode(next.number) })
        } else {
            Text(stringResource(R.string.caught_up), style = MaterialTheme.typography.titleMedium)
        }
        ZButton(stringResource(R.string.attribution), onLicense, kind = ButtonKind.Quiet)
    }
}

@Composable
private fun LanguageMenu(codes: List<String>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (codes.size < 2) return
    Box {
        ZIconButton(R.drawable.ic_globe, stringResource(R.string.language), { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            codes.sortedBy { languageName(it) }.forEach { code ->
                DropdownMenuItem(
                    text = {
                        Text(languageName(code), color = if (code == selected) ZColors.Tittle else ZColors.Text)
                    },
                    onClick = {
                        open = false
                        onSelect(code)
                    },
                )
            }
        }
    }
}

/** "fr" becomes "français": each language named in itself, or its code if unknown. */
private fun languageName(code: String): String {
    val locale = Locale.forLanguageTag(code.replace('_', '-'))
    val name = locale.getDisplayName(locale)
    return if (name.isBlank()) code else name
}

@Composable
private fun Controls(
    page: Int,
    pages: Int,
    scrolling: AutoScroll,
    speed: Float,
    zoomed: Boolean,
    onScrolling: (AutoScroll) -> Unit,
    onSpeed: (Float) -> Unit,
    onSpeedSettled: () -> Unit,
    onZoom: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(ZColors.Ink.copy(alpha = 0.94f)).navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.page_of, page.coerceIn(1, pages), pages),
                style = MaterialTheme.typography.labelMedium,
                color = ZColors.Muted,
                modifier = Modifier.weight(1f),
            )
            ZIconButton(
                if (zoomed) R.drawable.ic_minus else R.drawable.ic_zoom,
                stringResource(if (zoomed) R.string.zoom_out else R.string.zoom_in),
                onZoom,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (scrolling) {
                AutoScroll.OFF -> ZButton(
                    stringResource(R.string.auto_scroll),
                    { onScrolling(AutoScroll.RUNNING) },
                    icon = R.drawable.ic_play,
                    kind = ButtonKind.Secondary,
                )
                AutoScroll.RUNNING -> ZButton(
                    stringResource(R.string.scroll_pause),
                    { onScrolling(AutoScroll.PAUSED) },
                    icon = R.drawable.ic_pause,
                    kind = ButtonKind.Secondary,
                )
                AutoScroll.PAUSED -> ZButton(
                    stringResource(R.string.scroll_resume),
                    { onScrolling(AutoScroll.RUNNING) },
                    icon = R.drawable.ic_play,
                )
            }
            if (scrolling != AutoScroll.OFF) {
                ZIconButton(R.drawable.ic_stop, stringResource(R.string.scroll_stop), { onScrolling(AutoScroll.OFF) })
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.speed) + " " + speed.roundToInt(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZColors.Muted,
                )
                Slider(value = speed, onValueChange = onSpeed, onValueChangeFinished = onSpeedSettled, valueRange = 20f..160f)
            }
        }
    }
}

@Composable
private fun KeepAwake() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun SystemBars(visible: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val controller = remember(window) { WindowCompat.getInsetsController(window, window.decorView) }
    DisposableEffect(visible) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
