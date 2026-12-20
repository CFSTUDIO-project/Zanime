package app.zanime.ui.web

import app.zanime.ui.web.WebPolicy.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPolicyTest {
    private val anchor = "https://www.crunchyroll.com/series/GRDQPM8RR/demo"

    @Test
    fun onlySecureWebAddressesOpen() {
        assertTrue(WebPolicy.isOpenable("https://example.org/a"))
        assertFalse(WebPolicy.isOpenable("http://example.org/a"))
        assertFalse(WebPolicy.isOpenable("javascript:alert(1)"))
        assertFalse(WebPolicy.isOpenable("intent://x#Intent;scheme=https;end"))
        assertFalse(WebPolicy.isOpenable("file:///sdcard/a.html"))
        assertFalse(WebPolicy.isOpenable("not a link"))
    }

    @Test
    fun hostsAreShownWithoutWww() {
        assertEquals("crunchyroll.com", WebPolicy.displayHost(anchor))
        assertEquals("", WebPolicy.displayHost("nonsense"))
    }

    @Test
    fun theSameSiteStays() {
        assertEquals(Verdict.Allow, WebPolicy.decide(anchor, "https://static.crunchyroll.com/x"))
        assertEquals(Verdict.Allow, WebPolicy.decide(anchor, "https://crunchyroll.com/y"))
        assertEquals(Verdict.Allow, WebPolicy.decide(anchor, "about:blank"))
    }

    @Test
    fun anotherSiteIsOfferedToTheBrowser() {
        val verdict = WebPolicy.decide(anchor, "https://www.netflix.com/title/1")
        assertEquals(Verdict.OtherSite("https://www.netflix.com/title/1", "netflix.com"), verdict)
    }

    @Test
    fun aLinkThatHidesItsRealHostIsStillAnotherSite() {
        val verdict = WebPolicy.decide(anchor, "https://crunchyroll.com@evil.example/login")
        assertTrue(verdict is Verdict.OtherSite)
        assertEquals("evil.example", (verdict as Verdict.OtherSite).host)
    }

    @Test
    fun insecureAndScriptAddressesAreRefused() {
        listOf("http://crunchyroll.com/", "javascript:alert(1)", "intent://x", "file:///a", "data:text/html,hi", "").forEach {
            assertEquals(it, Verdict.Refuse, WebPolicy.decide(anchor, it))
        }
        assertEquals(Verdict.Refuse, WebPolicy.decide("nonsense", "https://crunchyroll.com/"))
    }

    @Test
    fun registrableDomainsFollowSharedSuffixes() {
        assertEquals("crunchyroll.com", WebPolicy.registrableDomain("static.crunchyroll.com"))
        assertEquals("bbc.co.uk", WebPolicy.registrableDomain("www.bbc.co.uk"))
        assertEquals("someone.github.io", WebPolicy.registrableDomain("someone.github.io"))
        assertEquals("a.vercel.app", WebPolicy.registrableDomain("x.a.vercel.app"))
        assertEquals("example.org", WebPolicy.registrableDomain("EXAMPLE.org."))
        assertEquals("192.168.0.1", WebPolicy.registrableDomain("192.168.0.1"))
    }

    @Test
    fun separateOwnersAreSeparateSites() {
        assertFalse(WebPolicy.sameSite("a.vercel.app", "b.vercel.app"))
        assertFalse(WebPolicy.sameSite("crunchyroll.com", "crunchyroll.com.evil.example"))
        assertTrue(WebPolicy.sameSite("www.amazon.com", "www.primevideo.com"))
    }
}
