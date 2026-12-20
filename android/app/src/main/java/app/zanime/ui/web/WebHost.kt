package app.zanime.ui.web

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import app.zanime.core.AppError
import app.zanime.ui.theme.ZColors

/**
 * The one way Zanime configures a WebView. Pages are shown, never trusted: no script bridge into
 * the app, no file or content access, no pop-up windows, no mixed content, and no permission
 * (camera, microphone, location) is ever granted.
 */
@SuppressLint("SetJavaScriptEnabled")
fun WebView.harden(autoplay: Boolean) {
    setBackgroundColor(ZColors.Ink.toArgb())
    with(settings) {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        safeBrowsingEnabled = true
        mediaPlaybackRequiresUserGesture = !autoplay
        setGeolocationEnabled(false)
    }
}

/** What a failed page load means, without blaming the phone for a site that is down. */
fun webError(code: Int, networkValidated: Boolean): AppError = when (code) {
    WebViewClient.ERROR_HOST_LOOKUP, WebViewClient.ERROR_CONNECT, WebViewClient.ERROR_IO ->
        if (networkValidated) AppError.Unavailable() else AppError.Offline
    WebViewClient.ERROR_TIMEOUT -> AppError.Timeout
    else -> AppError.Unexpected("WEB $code")
}

/** Holds the full-screen view that a web page (usually a video) asks the app to show. */
@Stable
class FullscreenState {
    var view by mutableStateOf<View?>(null)
        private set
    private var callback: WebChromeClient.CustomViewCallback? = null

    val active: Boolean get() = view != null

    fun enter(shown: View?, onHidden: WebChromeClient.CustomViewCallback?) {
        if (shown == null) return
        callback?.onCustomViewHidden()
        view = shown
        callback = onHidden
    }

    fun exit() {
        val hidden = callback
        callback = null
        view = null
        hidden?.onCustomViewHidden()
    }
}

/** Draws the page's full-screen view over everything, in black. */
@Composable
fun FullscreenLayer(state: FullscreenState) {
    val shown = state.view ?: return
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        key(shown) {
            AndroidView(factory = { shown }, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Signs the person out of every site opened inside Zanime and empties the browser's storage. */
fun clearWebData(context: Context) {
    CookieManager.getInstance().apply {
        removeAllCookies(null)
        flush()
    }
    WebStorage.getInstance().deleteAllData()
    // The HTTP cache is shared by every WebView, so any instance can empty it.
    WebView(context).apply {
        clearCache(true)
        destroy()
    }
}
