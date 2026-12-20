package app.zanime.ui.web

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.zanime.R
import app.zanime.core.AppError
import app.zanime.data.EmbedHtml
import app.zanime.data.VideoRef
import app.zanime.data.VideoSite
import app.zanime.ui.LocalGraph
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.Fullscreen
import app.zanime.ui.components.MessagePanel
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.shimmer
import app.zanime.ui.nav.ZNav
import app.zanime.ui.theme.ZColors

private sealed interface Phase {
    data object Loading : Phase
    data object Ready : Phase

    /** The video's owner switched embedding off. */
    data object NotEmbeddable : Phase

    /** Removed or private. */
    data object Missing : Phase

    /** The player itself failed for some other reason. */
    data object CannotLoad : Phase

    data class Failed(val error: AppError) : Phase
}

private fun phaseFor(code: Int?): Phase = when (code) {
    100 -> Phase.Missing
    101, 150, 152, 153 -> Phase.NotEmbeddable
    else -> Phase.CannotLoad
}

@Stable
private class PlayerState(first: Phase) {
    var phase by mutableStateOf(first)
    val fullscreen = FullscreenState()
}

/**
 * Plays a video from its official host (YouTube, Dailymotion) inside Zanime, using the host's own
 * embedded player. Nothing is downloaded or re-hosted, and the player is never covered.
 */
@Composable
fun VideoScreen(nav: ZNav, ref: VideoRef, title: String?) {
    val context = LocalContext.current
    val graph = LocalGraph.current
    var attempt by remember { mutableIntStateOf(0) }
    val state = remember(ref, attempt) {
        PlayerState(if (graph.connectivity.isConnected()) Phase.Loading else Phase.Failed(AppError.Offline))
    }
    val webView = remember(ref, attempt) {
        buildPlayer(context, ref, state, graph.connectivity::isValidated) { link -> nav.web(link, title) }
    }
    val fullscreen = state.fullscreen

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }
    // Playback never continues behind the person's back.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        webView.evaluateJavascript(PAUSE_SCRIPT, null)
        webView.onPause()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { webView.onResume() }
    BackHandler(enabled = fullscreen.active) { fullscreen.exit() }
    Fullscreen(fullscreen.active)

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val immersive = landscape || fullscreen.active
    val phase = state.phase
    val shownTitle = title ?: ref.site.label
    val failed = phase !is Phase.Loading && phase !is Phase.Ready

    Box(Modifier.fillMaxSize().background(if (immersive && !failed) Color.Black else ZColors.Ink)) {
        Column(Modifier.fillMaxSize().then(if (landscape && !failed) Modifier.systemBarsPadding() else Modifier.statusBarsPadding())) {
            if (!immersive || failed) TopBar(shownTitle, nav::back)
            if (failed) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    FailurePanel(phase, ref, onRetry = { attempt++ }, onOpenSite = { nav.web(ref.watchUrl, title) })
                }
            } else {
                Box(
                    if (immersive) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                ) {
                    AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
                    AnimatedVisibility(
                        visible = phase is Phase.Loading,
                        exit = fadeOut(tween(300)),
                    ) {
                        Box(Modifier.fillMaxSize().shimmer())
                    }
                }
                if (!immersive) {
                    Details(ref, shownTitle, onOpenSite = { nav.web(ref.watchUrl, title) }, onTerms = { nav.web(YOUTUBE_TERMS) })
                }
            }
        }
        FullscreenLayer(fullscreen)
    }
}

private const val YOUTUBE_TERMS = "https://www.youtube.com/t/terms"

/** Pauses whatever the page can reach: the YouTube player through its API, plain media directly. */
private const val PAUSE_SCRIPT =
    "try{if(window.zp&&zp.pauseVideo)zp.pauseVideo()}catch(e){};" +
        "try{document.querySelectorAll('video,audio').forEach(function(m){m.pause()})}catch(e){}"

private fun buildPlayer(
    context: Context,
    ref: VideoRef,
    state: PlayerState,
    networkValidated: () -> Boolean,
    onNavigate: (String) -> Unit,
): WebView {
    val view = WebView(context)
    view.harden(autoplay = true)

    view.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            if (request == null || !request.isForMainFrame) return false
            // A tap on the player's own link, such as "Watch on YouTube", opens in Zanime's browser.
            onNavigate(request.url.toString())
            return true
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            // The web engine's helper process was killed, usually for memory. This view cannot be
            // used again, so the screen says so and "Coba lagi" builds a fresh player.
            state.phase = Phase.CannotLoad
            return true
        }
    }

    view.webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            val line = consoleMessage?.message().orEmpty()
            when {
                line == EmbedHtml.READY -> if (state.phase is Phase.Loading) state.phase = Phase.Ready
                line == EmbedHtml.TIMEOUT -> if (state.phase is Phase.Loading) state.phase = Phase.Failed(AppError.Timeout)
                line == EmbedHtml.SCRIPT_FAILED ->
                    state.phase = Phase.Failed(if (networkValidated()) AppError.Unavailable() else AppError.Offline)
                line.startsWith(EmbedHtml.ERROR_PREFIX) ->
                    state.phase = phaseFor(line.removePrefix(EmbedHtml.ERROR_PREFIX).toIntOrNull())
            }
            return true
        }

        override fun onShowCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
            state.fullscreen.enter(view, callback)
        }

        override fun onHideCustomView() {
            state.fullscreen.exit()
        }

        override fun onPermissionRequest(request: PermissionRequest?) {
            request?.deny()
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?,
        ) {
            callback?.invoke(origin, false, false)
        }
    }

    val page = when (ref.site) {
        VideoSite.YOUTUBE -> EmbedHtml.youtube(ref)
        VideoSite.DAILYMOTION -> EmbedHtml.dailymotion(ref)
    }
    view.loadDataWithBaseURL(EmbedHtml.BASE_URL, page, "text/html", "utf-8", null)
    return view
}

@Composable
private fun FailurePanel(phase: Phase, ref: VideoRef, onRetry: () -> Unit, onOpenSite: () -> Unit) {
    when (phase) {
        is Phase.Failed -> ErrorPanel(phase.error, onRetry)
        Phase.NotEmbeddable -> MessagePanel(
            title = stringResource(R.string.content_unavailable),
            body = stringResource(R.string.video_not_embeddable),
            action = stringResource(R.string.video_open_on, ref.site.label),
            onAction = onOpenSite,
        )
        Phase.Missing -> MessagePanel(
            title = stringResource(R.string.content_unavailable),
            body = stringResource(R.string.video_not_found),
        )
        else -> MessagePanel(
            title = stringResource(R.string.error_title),
            body = stringResource(R.string.video_load_failed),
            action = stringResource(R.string.retry),
            onAction = onRetry,
        )
    }
}

@Composable
private fun Details(ref: VideoRef, title: String, onOpenSite: () -> Unit, onTerms: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.video_official_player, ref.site.label),
            style = MaterialTheme.typography.bodyMedium,
            color = ZColors.Muted,
        )
        if (ref.site == VideoSite.YOUTUBE) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.video_terms),
                style = MaterialTheme.typography.bodySmall,
                color = ZColors.Muted,
            )
            ZButton(stringResource(R.string.video_terms_link), onTerms, kind = ButtonKind.Quiet)
        }
        Spacer(Modifier.height(12.dp))
        ZButton(
            stringResource(R.string.video_open_on, ref.site.label),
            onOpenSite,
            icon = R.drawable.ic_external,
            kind = ButtonKind.Secondary,
        )
    }
}
