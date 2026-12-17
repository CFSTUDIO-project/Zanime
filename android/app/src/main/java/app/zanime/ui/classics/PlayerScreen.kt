@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.zanime.ui.classics

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.zanime.R
import app.zanime.core.Http
import app.zanime.data.Bucket
import app.zanime.data.Classic
import app.zanime.data.LibraryItem
import app.zanime.data.Shelf
import app.zanime.ui.Load
import app.zanime.ui.LocalGraph
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.MessagePanel
import app.zanime.ui.components.MetaLine
import app.zanime.ui.components.Spinner
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZChip
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.nav.ZNav
import app.zanime.ui.openLink
import app.zanime.ui.theme.SmallSlant
import app.zanime.ui.theme.ZColors
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(nav: ZNav, key: String) {
    val graph = LocalGraph.current
    val vm = viewModel { ClassicsViewModel(graph) }
    val state by vm.classics.collectAsStateWithLifecycle()
    val current = state
    val classic = (current as? Load.Ready)?.value?.firstOrNull { it.key == key }

    if (classic != null) {
        Watch(classic, nav)
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar("", nav::back)
            when (current) {
                Load.Loading -> Spinner()
                is Load.Failed -> ErrorPanel(current.error, vm::load)
                is Load.Ready -> MessagePanel(stringResource(R.string.content_unavailable), stringResource(R.string.error_404))
            }
        }
    }
}

@Composable
private fun Watch(classic: Classic, nav: ZNav) {
    val context = LocalContext.current
    val graph = LocalGraph.current
    var url by rememberSaveable(classic.key) { mutableStateOf(classic.preferredVariant()?.url.orEmpty()) }
    var position by rememberSaveable(classic.key) {
        val saved = graph.library.find(Bucket.HISTORY, classic.key)
        val seconds = saved?.progress ?: 0
        val total = saved?.total ?: 0
        // Start over if it had been watched to the end.
        mutableLongStateOf(if (total > 0 && seconds >= total - 5) 0L else seconds * 1000L)
    }
    var failed by remember { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }

    val player = remember {
        val source = DefaultHttpDataSource.Factory().setUserAgent(Http.USER_AGENT)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(source))
            .build()
    }

    fun savePosition() {
        val at = player.currentPosition
        if (at < 1000) return
        position = at
        val length = player.duration.takeIf { it > 0 } ?: (classic.durationSeconds ?: 0) * 1000L
        graph.library.put(
            LibraryItem(
                bucket = Bucket.HISTORY,
                key = classic.key,
                title = classic.title,
                cover = classic.thumbnail,
                shelf = Shelf.ANIME,
                progress = (at / 1000).toInt(),
                total = (length / 1000).toInt().takeIf { it > 0 },
                updatedAt = 0,
            ),
        )
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        }
        player.addListener(listener)
        onDispose {
            savePosition()
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(url) {
        if (url.isEmpty()) return@LaunchedEffect
        failed = false
        player.setMediaItem(MediaItem.fromUri(url), position)
        player.prepare()
        player.playWhenReady = true
    }
    LaunchedEffect(player) {
        while (true) {
            delay(5000)
            if (player.isPlaying) savePosition()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        player.pause()
        savePosition()
    }

    BackHandler(fullscreen) { fullscreen = false }
    Fullscreen(fullscreen)

    Column(
        Modifier.fillMaxSize()
            .background(if (fullscreen) Color.Black else ZColors.Ink)
            .then(if (fullscreen) Modifier else Modifier.statusBarsPadding()),
    ) {
        if (!fullscreen) TopBar(classic.title, nav::back)
        Box(
            if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        ) {
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        setShowNextButton(false)
                        setShowPreviousButton(false)
                        keepScreenOn = true
                    }
                },
                update = { it.player = player },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
            if (failed) {
                Column(
                    Modifier.fillMaxSize().background(ZColors.Ink.copy(alpha = 0.92f)),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.video_failed), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                    ZButton(stringResource(R.string.retry), {
                        failed = false
                        player.prepare()
                        player.play()
                    })
                }
            }
            ZIconButton(
                if (fullscreen) R.drawable.ic_close else R.drawable.ic_fullscreen,
                stringResource(if (fullscreen) R.string.exit_fullscreen else R.string.fullscreen),
                { fullscreen = !fullscreen },
                Modifier.align(Alignment.TopEnd).padding(8.dp).background(ZColors.Ink.copy(alpha = 0.7f), SmallSlant),
            )
        }
        if (!fullscreen) {
            Details(classic, url) { picked ->
                savePosition()
                url = picked
            }
        }
    }
}

@Composable
private fun Details(classic: Classic, url: String, onPick: (String) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text(classic.title, style = MaterialTheme.typography.headlineSmall)
        if (classic.originalTitle.isNotBlank()) {
            Text(classic.originalTitle, style = MaterialTheme.typography.bodyMedium, color = ZColors.Muted)
        }
        Spacer(Modifier.height(8.dp))
        MetaLine(listOf(classic.year.toString(), stringResource(R.string.directed_by, classic.director)))
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.public_domain), style = MaterialTheme.typography.labelMedium, color = ZColors.Tittle)
        if (classic.variants.size > 1) {
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.quality), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                classic.variants.forEach { variant ->
                    ZChip(stringResource(R.string.quality_p, variant.height), variant.url == url, { onPick(variant.url) })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        ZButton(
            stringResource(R.string.view_source),
            { context.openLink(classic.pageUrl) },
            icon = R.drawable.ic_external,
            kind = ButtonKind.Secondary,
        )
    }
}

/** Landscape with the system bars out of the way while full screen is on. */
@Composable
private fun Fullscreen(on: Boolean) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(on) {
        val window = activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (on) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                bars.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
