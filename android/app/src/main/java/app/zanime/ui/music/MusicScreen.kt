package app.zanime.ui.music

import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.R
import app.zanime.core.AppError
import app.zanime.core.Connectivity
import app.zanime.data.Bucket
import app.zanime.data.EmbedHtml
import app.zanime.data.SavedSong
import app.zanime.data.Shelf
import app.zanime.data.SpotifyLink
import app.zanime.data.SpotifyType
import app.zanime.model.Media
import app.zanime.model.TitlePref
import app.zanime.safety.AgeFilter
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.Cover
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MessagePanel
import app.zanime.ui.components.OverlayVisibility
import app.zanime.ui.components.SectionTitle
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.components.pressable
import app.zanime.ui.components.shimmer
import app.zanime.ui.openLink
import app.zanime.ui.spotifySearch
import app.zanime.ui.theme.Slant
import app.zanime.ui.theme.ZColors
import app.zanime.ui.toast
import app.zanime.ui.web.harden
import app.zanime.ui.web.webError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LOAD_TIMEOUT_MS = 15_000L
private const val EMBED_PREFIX = "https://open.spotify.com/embed/"

/** Pauses plain media in the page. The Spotify player lives in its own frame, which only onPause() can reach. */
private const val PAUSE_SCRIPT = "try{document.querySelectorAll('audio,video').forEach(function(m){m.pause()})}catch(e){}"

private sealed interface Load {
    data object Loading : Load
    data object Ready : Load

    /** Spotify has no such item, or its owner switched embedding off. */
    data object Missing : Load

    data class Failed(val error: AppError) : Load
}

private fun spotifyHost(host: String) = host == "spotify.com" || host.endsWith(".spotify.com")

private fun typeLabel(type: SpotifyType): Int = when (type) {
    SpotifyType.TRACK -> R.string.music_type_track
    SpotifyType.ALBUM -> R.string.music_type_album
    SpotifyType.PLAYLIST -> R.string.music_type_playlist
    SpotifyType.ARTIST -> R.string.music_type_artist
    SpotifyType.SHOW -> R.string.music_type_show
    SpotifyType.EPISODE -> R.string.music_type_episode
}

/**
 * One Spotify embed. The WebView lives here, not inside the list, so scrolling the list away
 * and back does not restart the player. Nothing from Spotify is downloaded or kept: the
 * page is Spotify's own player and the audio comes straight from Spotify.
 */
@Stable
private class SpotifyPlayer(
    context: Context,
    val link: SpotifyLink,
    private val connectivity: Connectivity,
    private val openOutside: (String) -> Unit,
) {
    var load by mutableStateOf<Load>(Load.Loading)
    private val view = WebView(context)

    init {
        view.harden(autoplay = false)
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                if (request == null || !request.isForMainFrame) return false
                // A tap on a Spotify link in the player goes to Spotify itself. Nothing else is followed.
                val target = request.url
                if (target.scheme == "https" && spotifyHost(target.host.orEmpty())) openOutside(target.toString())
                return true
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request == null || error == null) return
                if (request.isForMainFrame || request.url.toString().startsWith(EMBED_PREFIX)) {
                    load = Load.Failed(webError(error.errorCode, connectivity.isValidated()))
                }
            }

            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                if (request == null || errorResponse == null) return
                if (!request.url.toString().startsWith(EMBED_PREFIX)) return
                val status = errorResponse.statusCode
                load = if (status == 400 || status == 404) Load.Missing else Load.Failed(AppError.Unavailable(status))
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                // The page's process died. Say so and let "Try again" build a fresh player, rather than crash the app.
                load = Load.Failed(AppError.Unexpected("WEB RENDER"))
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage?.message() == EmbedHtml.READY && load is Load.Loading) load = Load.Ready
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.deny()
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                callback?.invoke(origin, false, false)
            }
        }
        if (connectivity.isConnected()) {
            view.loadDataWithBaseURL(EmbedHtml.BASE_URL, EmbedHtml.spotify(link), "text/html", "utf-8", null)
        } else {
            load = Load.Failed(AppError.Offline)
        }
    }

    /** The view, free of any earlier parent so it can be shown again after the list scrolled it away. */
    fun attach(): WebView {
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    fun pause() {
        view.evaluateJavascript(PAUSE_SCRIPT, null)
        view.onPause()
    }

    fun resume() {
        view.onResume()
    }

    fun release() {
        view.stopLoading()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }
}

private data class Soundtrack(val key: String, val title: String, val cover: String?, val query: String)

/**
 * Plays Spotify links inside Zanime with Spotify's own embedded player, and keeps a small list of
 * saved links on this phone. Finding a soundtrack still happens in Spotify, because Spotify's search
 * needs an account that Zanime does not have.
 */
@Composable
fun MusicScreen() {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val still = LocalSettings.current.reduceMotion
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val playing by graph.music.nowPlaying.collectAsStateWithLifecycle()
    val songs by graph.music.songs.collectAsStateWithLifecycle()
    val described by graph.music.described.collectAsStateWithLifecycle()
    val items by graph.library.items.collectAsStateWithLifecycle()
    val anti18 = LocalSettings.current.anti18
    val titlePref = LocalSettings.current.titlePref
    val trending by produceState(emptyList<Media>()) {
        try {
            value = graph.catalog.homeAnime().trending
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The saved songs and the player work without the catalog.
        }
    }

    var attempt by remember { mutableIntStateOf(0) }
    val player = remember(playing, attempt) {
        playing?.let { link -> SpotifyPlayer(context, link, graph.connectivity) { url -> context.openLink(url) } }
    }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }
    LaunchedEffect(player) {
        val current = player ?: return@LaunchedEffect
        delay(LOAD_TIMEOUT_MS)
        if (current.load is Load.Loading) current.load = Load.Failed(AppError.Timeout)
    }
    LaunchedEffect(playing) {
        playing?.let { graph.music.describe(it) }
    }
    // Spotify's player stops with the screen. Playing on in the background is not something an embed can promise.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player?.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { player?.resume() }

    var text by rememberSaveable { mutableStateOf("") }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }

    val submit: (String) -> Unit = { value ->
        val link = SpotifyLink.parse(value) ?: SpotifyLink.find(value)
        if (link == null) {
            problem = if (SpotifyLink.isShortLink(value)) R.string.music_short_link else R.string.music_invalid
        } else {
            problem = null
            text = ""
            keyboard?.hide()
            graph.music.play(link)
            scope.launch { if (still) listState.scrollToItem(0) else listState.animateScrollToItem(0) }
        }
    }
    val paste: () -> Unit = {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        val pasted = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString().orEmpty() else ""
        if (pasted.isBlank()) {
            context.toast(context.getString(R.string.music_clipboard_empty))
        } else {
            text = pasted.take(500)
            submit(text)
        }
    }

    val own = items
        .filter { !it.deleted && it.shelf == Shelf.ANIME && (it.bucket == Bucket.FAVORITE || it.bucket == Bucket.TRACKING) }
        .sortedByDescending { it.updatedAt }
        .distinctBy { it.key }
        .map { Soundtrack(it.key, it.title, it.cover, "${it.title} soundtrack") }
    val popular = AgeFilter.visible(trending, anti18).take(15).map {
        val name = it.title.display(TitlePref.ROMAJI)
        Soundtrack(it.key, it.title.display(titlePref), it.cover, "$name soundtrack")
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.music_title))
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "intro") {
                Text(
                    stringResource(R.string.music_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZColors.Muted,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            item(key = "paste") {
                PasteBox(
                    text = text,
                    problem = problem,
                    onText = {
                        text = it.take(500)
                        problem = null
                    },
                    onPaste = paste,
                    onPlay = { submit(text) },
                )
            }
            if (player != null) {
                item(key = "player") {
                    val entrance = remember(player) { MutableTransitionState(false).apply { targetState = true } }
                    AnimatedVisibility(
                        visibleState = entrance,
                        enter = if (still) EnterTransition.None else fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 8 },
                        exit = ExitTransition.None,
                    ) {
                        val link = player.link
                        val saved = songs.any { it.link == link }
                        val type = stringResource(typeLabel(link.type))
                        val title = described[link.key]?.title ?: stringResource(R.string.music_untitled, type)
                        PlayerCard(
                            player = player,
                            title = title,
                            typeName = type,
                            saved = saved,
                            onSave = {
                                if (saved) {
                                    graph.music.remove(link)
                                } else {
                                    graph.music.save(link, described[link.key], context.getString(R.string.music_untitled, type))
                                }
                            },
                            onOpenSpotify = { context.openLink(link.url) },
                            onClose = graph.music::stop,
                            onRetry = { attempt++ },
                        )
                    }
                }
            }

            item(key = "saved-title") { SectionTitle(stringResource(R.string.music_saved_title)) }
            if (songs.isEmpty()) {
                item(key = "saved-empty") {
                    Text(
                        stringResource(R.string.music_saved_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZColors.Muted,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
            items(songs, key = { "saved:${it.link.key}" }) { song ->
                SavedRow(
                    song = song,
                    current = playing == song.link,
                    onPlay = {
                        graph.music.play(song.link)
                        scope.launch { if (still) listState.scrollToItem(0) else listState.animateScrollToItem(0) }
                    },
                    onRemove = { graph.music.remove(song.link) },
                    modifier = if (still) {
                        Modifier
                    } else {
                        Modifier.animateItem()
                    },
                )
            }

            if (own.isNotEmpty() || popular.isNotEmpty()) {
                item(key = "find-title") { SectionTitle(stringResource(R.string.music_find_title)) }
                item(key = "find-body") {
                    Text(
                        stringResource(R.string.music_find_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZColors.Muted,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
            if (own.isNotEmpty()) {
                item(key = "own-title") { SectionTitle(stringResource(R.string.music_yours)) }
                items(own, key = { "own:${it.key}" }) { SoundtrackRow(it) { context.openLink(spotifySearch(it.query)) } }
            }
            if (popular.isNotEmpty()) {
                item(key = "top-title") { SectionTitle(stringResource(R.string.music_trending)) }
                items(popular, key = { "top:${it.key}" }) { SoundtrackRow(it) { context.openLink(spotifySearch(it.query)) } }
            }
        }
    }
}

@Composable
private fun PasteBox(
    text: String,
    problem: Int?,
    onText: (String) -> Unit,
    onPaste: () -> Unit,
    onPlay: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.music_paste_title))
        Column(Modifier.padding(horizontal = 20.dp)) {
            PasteField(text, problem, onText, onPaste, onPlay)
        }
    }
}

@Composable
private fun PasteField(
    text: String,
    problem: Int?,
    onText: (String) -> Unit,
    onPaste: () -> Unit,
    onPlay: () -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Slant).background(ZColors.Panel2).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_music), null, tint = ZColors.Muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            val hint = stringResource(R.string.music_paste_hint)
            BasicTextField(
                value = text,
                onValueChange = onText,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = ZColors.Text),
                cursorBrush = SolidColor(ZColors.Violet),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onPlay() }),
                modifier = Modifier.weight(1f),
                decorationBox = { field ->
                    Box {
                        if (text.isEmpty()) {
                            Text(hint, style = MaterialTheme.typography.bodyLarge, color = ZColors.Muted, maxLines = 1)
                        }
                        field()
                    }
                },
            )
            if (text.isNotEmpty()) {
                ZIconButton(R.drawable.ic_close, stringResource(R.string.clear), { onText("") }, tint = ZColors.Muted)
            }
        }
        if (problem != null) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(problem), style = MaterialTheme.typography.bodySmall, color = ZColors.Error)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ZButton(stringResource(R.string.music_paste), onPaste, kind = ButtonKind.Secondary)
            ZButton(stringResource(R.string.music_play), onPlay, icon = R.drawable.ic_play, enabled = text.isNotBlank())
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.music_share_tip), style = MaterialTheme.typography.bodySmall, color = ZColors.Faint)
    }
}

@Composable
private fun PlayerCard(
    player: SpotifyPlayer,
    title: String,
    typeName: String,
    saved: Boolean,
    onSave: () -> Unit,
    onOpenSpotify: () -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
) {
    val state = player.load
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        when (state) {
            is Load.Failed -> ErrorPanel(state.error, onRetry)
            Load.Missing -> MessagePanel(
                title = stringResource(R.string.content_unavailable),
                body = stringResource(R.string.music_missing),
                action = stringResource(R.string.open_spotify),
                onAction = onOpenSpotify,
            )
            else -> Box(
                Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .height(player.link.embedHeightDp.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(ZColors.Panel),
            ) {
                AndroidView(factory = { player.attach() }, modifier = Modifier.fillMaxSize())
                OverlayVisibility(visible = state is Load.Loading, exit = fadeOut(tween(300))) {
                    Box(Modifier.fillMaxSize().shimmer())
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(typeName, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
            }
            val saveLabel = stringResource(if (saved) R.string.music_unsave else R.string.music_save)
            IconButton(onClick = onSave) {
                Crossfade(targetState = saved, label = "save") { on ->
                    Icon(
                        painterResource(if (on) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                        contentDescription = saveLabel,
                        tint = if (on) ZColors.Violet else ZColors.Text,
                    )
                }
            }
            ZIconButton(R.drawable.ic_external, stringResource(R.string.open_spotify), onOpenSpotify)
            ZIconButton(R.drawable.ic_close, stringResource(R.string.music_stop), onClose)
        }
        Text(
            stringResource(R.string.music_preview_note),
            style = MaterialTheme.typography.bodySmall,
            color = ZColors.Faint,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

@Composable
private fun SavedRow(song: SavedSong, current: Boolean, onPlay: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val play = stringResource(R.string.music_play)
    val type = stringResource(typeLabel(song.link.type))
    Row(
        modifier.fillMaxWidth().pressable(label = play, onClick = onPlay).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.thumbnail, null, null, Modifier.size(52.dp).clip(MaterialTheme.shapes.extraSmall))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (current) stringResource(R.string.music_playing_now) else type,
                style = MaterialTheme.typography.bodySmall,
                color = if (current) ZColors.Violet else ZColors.Muted,
            )
        }
        ZIconButton(R.drawable.ic_trash, stringResource(R.string.music_remove, song.title), onRemove, tint = ZColors.Muted)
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
