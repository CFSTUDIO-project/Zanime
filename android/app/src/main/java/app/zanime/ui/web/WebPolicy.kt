package app.zanime.ui.web

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * What the in-app browser may load. Pure and unit tested: the WebView asks, this decides.
 *
 * The browser has no address bar. It opens a page that Zanime or an official catalog linked to,
 * and it stays on that site. A link to anywhere else is offered to the person's own browser.
 */
object WebPolicy {

    sealed interface Verdict {
        data object Allow : Verdict

        /** Another website. It is not loaded here; the person may open it in their browser. */
        data class OtherSite(val url: String, val host: String) : Verdict

        /** Not a secure web address (http, intent, file, javascript, data). Never loaded. */
        data object Refuse : Verdict
    }

    /** Only secure web addresses may be shown in the browser at all. */
    fun isOpenable(url: String): Boolean = url.toHttpUrlOrNull()?.isHttps == true

    /** The host as people know it: lower case, without a leading "www.". */
    fun displayHost(url: String): String = url.toHttpUrlOrNull()?.host?.removePrefix("www.").orEmpty()

    fun decide(anchorUrl: String, target: String): Verdict {
        if (target == "about:blank") return Verdict.Allow
        val next = target.toHttpUrlOrNull() ?: return Verdict.Refuse
        if (!next.isHttps) return Verdict.Refuse
        val anchor = anchorUrl.toHttpUrlOrNull() ?: return Verdict.Refuse
        return if (sameSite(anchor.host, next.host)) {
            Verdict.Allow
        } else {
            Verdict.OtherSite(next.toString(), next.host.removePrefix("www."))
        }
    }

    fun sameSite(a: String, b: String): Boolean {
        val first = registrableDomain(a)
        val second = registrableDomain(b)
        return first == second || related.any { first in it && second in it }
    }

    /** "static.crunchyroll.com" and "www.crunchyroll.com" are both "crunchyroll.com". */
    fun registrableDomain(host: String): String {
        val name = host.lowercase().trimEnd('.')
        if (name.contains(':') || name.all { it.isDigit() || it == '.' }) return name
        val labels = name.split('.')
        if (labels.size <= 2) return name
        val lastTwo = labels.takeLast(2).joinToString(".")
        return if (lastTwo in sharedSuffixes) labels.takeLast(3).joinToString(".") else lastTwo
    }

    /** Services that sign in or stream across their own domains. */
    private val related = listOf(
        setOf("amazon.com", "primevideo.com"),
        setOf("bilibili.com", "bilibili.tv", "biliintl.com"),
    )

    /**
     * Suffixes that several unrelated owners share, so one more label identifies the owner.
     * Not the whole public suffix list: it covers the countries and hosts that anime and comic
     * sites really use, and anything missing falls back to the last two labels.
     */
    private val sharedSuffixes = setOf(
        "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp", "ed.jp",
        "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk",
        "com.au", "net.au", "org.au", "edu.au", "gov.au",
        "co.nz", "org.nz", "net.nz",
        "co.kr", "or.kr", "ne.kr", "go.kr", "ac.kr",
        "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn",
        "com.tw", "org.tw", "net.tw", "idv.tw",
        "com.hk", "org.hk", "com.sg", "com.my", "com.ph", "com.vn",
        "co.id", "or.id", "ac.id", "go.id", "web.id", "sch.id", "my.id",
        "co.th", "in.th", "ac.th", "or.th", "go.th",
        "com.br", "net.br", "org.br", "com.mx", "com.ar", "com.co", "com.pe", "com.tr", "com.ua",
        "co.in", "net.in", "org.in", "co.za", "org.za", "co.il",
        "github.io", "gitlab.io", "vercel.app", "netlify.app", "pages.dev", "workers.dev", "web.app",
        "firebaseapp.com", "herokuapp.com", "blogspot.com", "appspot.com", "azurewebsites.net",
        "cloudfront.net", "r2.dev",
    )
}
