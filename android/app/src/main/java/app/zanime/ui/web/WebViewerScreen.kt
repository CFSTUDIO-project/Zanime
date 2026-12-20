package app.zanime.ui.web

import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.zanime.R
import app.zanime.core.AppError
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ErrorPanel
import app.zanime.ui.components.Fullscreen
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZIconButton
import app.zanime.ui.nav.ZNav
import app.zanime.ui.openLink
import app.zanime.ui.theme.ZColors

@Stable
private class ViewerState(startUrl: String) {
    /** The site the page must stay on. Redirects during the first load may move it. */
    var anchor by mutableStateOf(startUrl)
    var currentUrl by mutableStateOf(startUrl)
    var pageTitle by mutableStateOf<String?>(null)
    var progress by mutableFloatStateOf(0f)
    var loading by mutableStateOf(true)
    var canGoBack by mutableStateOf(false)
    var settled = false
    var error by mutableStateOf<AppError?>(null)
    var failedUrl: String? = null
    var notice by mutableStateOf<WebPolicy.Verdict?>(null)
    var noticeVisible by mutableStateOf(false)
    val fullscreen = FullscreenState()
}

/**
 * Zanime's own browser window for official pages: a streaming service's title page, a manga
 * publisher's reader, the AniList entry. It stays on the site it was opened for, and
 * everything else is offered to the person's own browser.
 */
@Composable
fun WebViewerScreen(nav: ZNav, url: String, title: String?) {
    val context = LocalContext.current
    val graph = LocalGraph.current
    val state = remember(url) { ViewerState(url) }
    val webView = remember(url) { buildViewer(context, state, url, graph.connectivity::isValidated) }
    val fullscreen = state.fullscreen

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { webView.onPause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { webView.onResume() }
    BackHandler(enabled = fullscreen.active || state.canGoBack) {
        if (fullscreen.active) fullscreen.exit() else webView.goBack()
    }
    Fullscreen(fullscreen.active)

    val host = WebPolicy.displayHost(state.currentUrl)
    val shownTitle = title ?: state.pageTitle?.takeIf { it.isNotBlank() } ?: host

    Box(Modifier.fillMaxSize().background(ZColors.Ink)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            ViewerBar(
                title = shownTitle,
                host = host,
                onClose = nav::back,
                onReload = { state.error = null; webView.reload() },
                onExternal = { context.openLink(state.currentUrl) },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
                LoadLine(state.progress, state.loading, Modifier.align(Alignment.TopStart))

                state.error?.let { error ->
                    Box(Modifier.fillMaxSize().background(ZColors.Ink)) {
                        Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState())) {
                            ErrorPanel(error, onRetry = {
                                state.error = null
                                webView.loadUrl(state.failedUrl ?: state.anchor)
                            })
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.noticeVisible,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    Notice(
                        verdict = state.notice,
                        onOpen = { link ->
                            state.noticeVisible = false
                            context.openLink(link)
                        },
                        onDismiss = { state.noticeVisible = false },
                    )
                }
            }
        }
        FullscreenLayer(fullscreen)
    }
}

private fun buildViewer(
    context: Context,
    state: ViewerState,
    startUrl: String,
    networkValidated: () -> Boolean,
): WebView {
    val view = WebView(context)
    view.harden(autoplay = false)
    // Sites that sign in or play video from another of their own hosts need third-party cookies.
    // "Clear website data" in Settings removes everything they store.
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)

    view.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            if (request == null || !request.isForMainFrame) return false
            val target = request.url.toString()
            // Until the first page is up, a redirect may carry the person to the service's real home.
            if (!state.settled && WebPolicy.isOpenable(target)) {
                state.anchor = target
                return false
            }
            return when (val verdict = WebPolicy.decide(state.anchor, target)) {
                WebPolicy.Verdict.Allow -> false
                else -> {
                    state.notice = verdict
                    state.noticeVisible = true
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            state.loading = true
            state.error = null
            if (url != null) state.currentUrl = url
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            state.loading = false
            state.settled = true
            state.canGoBack = view?.canGoBack() == true
            if (url != null) state.currentUrl = url
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            state.canGoBack = view?.canGoBack() == true
        }

        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
            if (request == null || !request.isForMainFrame || error == null) return
            state.failedUrl = request.url.toString()
            state.loading = false
            state.error = webError(error.errorCode, networkValidated())
        }

        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
            // A certificate problem is never something to click through.
            handler?.cancel()
            state.loading = false
            state.error = AppError.Unexpected("TLS")
        }

        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            state.loading = false
            state.error = AppError.Unexpected("RENDERER")
            return true
        }
    }

    view.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            state.progress = newProgress / 100f
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            state.pageTitle = title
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

    view.loadUrl(startUrl)
    return view
}

@Composable
private fun ViewerBar(
    title: String,
    host: String,
    onClose: () -> Unit,
    onReload: () -> Unit,
    onExternal: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZIconButton(R.drawable.ic_close, stringResource(R.string.close), onClose)
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                host,
                style = MaterialTheme.typography.bodySmall,
                color = ZColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ZIconButton(R.drawable.ic_refresh, stringResource(R.string.web_reload), onReload)
        ZIconButton(R.drawable.ic_external, stringResource(R.string.web_open_browser), onExternal)
    }
}

/** A thin violet bar, cut at the same slant as the Z mark, that fills while the page loads. */
@Composable
private fun LoadLine(progress: Float, loading: Boolean, modifier: Modifier = Modifier) {
    val still = LocalSettings.current.reduceMotion
    val fill: AnimationSpec<Float> = if (still) snap() else tween(240)
    val fade: AnimationSpec<Float> = if (still) snap() else tween(300, delayMillis = 120)
    val shown by animateFloatAsState(if (loading) progress.coerceIn(0.05f, 1f) else 1f, fill, label = "loadFill")
    val alpha by animateFloatAsState(if (loading) 1f else 0f, fade, label = "loadFade")
    Canvas(modifier.fillMaxWidth().height(3.dp)) {
        if (alpha <= 0.01f) return@Canvas
        val width = size.width * shown
        val slant = 4.dp.toPx()
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(width + slant, 0f)
            lineTo(width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path, ZColors.Violet, alpha = alpha)
    }
}

@Composable
private fun Notice(verdict: WebPolicy.Verdict?, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(ZColors.Panel2, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (verdict) {
            is WebPolicy.Verdict.OtherSite -> {
                Text(stringResource(R.string.web_other_site, verdict.host), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ZButton(stringResource(R.string.web_open_browser), { onOpen(verdict.url) })
                    ZButton(stringResource(R.string.close), onDismiss, kind = ButtonKind.Quiet)
                }
            }
            else -> {
                Text(stringResource(R.string.web_refused), style = MaterialTheme.typography.bodyMedium)
                ZButton(stringResource(R.string.close), onDismiss, kind = ButtonKind.Secondary)
            }
        }
    }
}
