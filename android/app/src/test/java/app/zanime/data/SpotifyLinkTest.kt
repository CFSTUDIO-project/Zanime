package app.zanime.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinkTest {
    private val track = "4uLU6hMCjMI75M1A2tKUQC"
    private val playlist = "37i9dQZF1DXcBWIGoYBM5M"
    private val album = "1DFixLWuPkv3KT3TnV35m3"

    @Test
    fun readsTheLinksSpotifyGivesOut() {
        val link = SpotifyLink.parse("https://open.spotify.com/track/$track?si=abc123")!!
        assertEquals(SpotifyType.TRACK, link.type)
        assertEquals("https://open.spotify.com/track/$track", link.url)
        assertEquals("track:$track", link.key)

        assertEquals(SpotifyType.PLAYLIST, SpotifyLink.parse("https://open.spotify.com/playlist/$playlist")!!.type)
        assertEquals(SpotifyType.ALBUM, SpotifyLink.parse("spotify:album:$album")!!.type)
        assertEquals(link, SpotifyLink.parse("https://open.spotify.com/intl-id/track/$track"))
        assertEquals(link, SpotifyLink.parse("https://open.spotify.com/embed/track/$track"))
        assertEquals(link, SpotifyLink.parse("  spotify:track:$track  "))
    }

    @Test
    fun everythingElseIsRefused() {
        assertNull(SpotifyLink.parse("http://open.spotify.com/track/$track"))
        assertNull(SpotifyLink.parse("https://evil.example/track/$track"))
        assertNull(SpotifyLink.parse("https://open.spotify.com.evil.example/track/$track"))
        assertNull(SpotifyLink.parse("https://open.spotify.com/track/short"))
        assertNull(SpotifyLink.parse("https://open.spotify.com/track/${track}x"))
        assertNull(SpotifyLink.parse("https://open.spotify.com/user/someone"))
        assertNull(SpotifyLink.parse("https://open.spotify.com/"))
        assertNull(SpotifyLink.parse("spotify:user:$track"))
        assertNull(SpotifyLink.parse("spotify:track"))
        assertNull(SpotifyLink.parse("javascript:alert(1)"))
        assertNull(SpotifyLink.parse(""))
    }

    @Test
    fun findsALinkInsideSharedText() {
        val shared = "Check this out: https://open.spotify.com/track/$track?si=abc123 so good!"
        assertEquals(SpotifyLink.parse("spotify:track:$track"), SpotifyLink.find(shared))
        assertEquals(SpotifyLink.parse("spotify:album:$album"), SpotifyLink.find("listen spotify:album:$album now"))
        assertNull(SpotifyLink.find("no link here, only https://example.org/track/$track"))
    }

    @Test
    fun shortLinksAreRecognisedButNotFollowed() {
        assertTrue(SpotifyLink.isShortLink("https://spotify.link/AbCdEf123"))
        assertFalse(SpotifyLink.isShortLink("https://open.spotify.com/track/$track"))
        assertNull(SpotifyLink.parse("https://spotify.link/AbCdEf123"))
    }

    @Test
    fun savedKeysComeBackAsTheSameLink() {
        val link = SpotifyLink.parse("spotify:playlist:$playlist")!!
        assertEquals(link, SpotifyLink.fromKey(link.key))
        assertNull(SpotifyLink.fromKey("track:short"))
        assertNull(SpotifyLink.fromKey("nonsense"))
        assertNull(SpotifyLink.fromKey("video:$track"))
        assertNull(SpotifyLink.fromKey(null))
    }

    @Test
    fun theEmbedMatchesSpotifysDocumentedSizes() {
        val song = SpotifyLink.parse("spotify:track:$track")!!
        assertEquals(152, song.embedHeightDp)
        assertEquals(152, SpotifyLink.parse("spotify:episode:$track")!!.embedHeightDp)
        assertEquals(352, SpotifyLink.parse("spotify:playlist:$playlist")!!.embedHeightDp)
        assertEquals("https://open.spotify.com/embed/track/$track?utm_source=generator&theme=0", song.embedUrl)
    }

    @Test
    fun theNameFromOEmbedIsReadCarefully() {
        val meta = SpotifyMeta.parse("""{"title":"  Faded ","thumbnail_url":"https://i.scdn.co/image/abc"}""")!!
        assertEquals("Faded", meta.title)
        assertEquals("https://i.scdn.co/image/abc", meta.thumbnail)

        assertNull(SpotifyMeta.parse("""{"title":"Faded","thumbnail_url":"http://i.scdn.co/image/abc"}""")!!.thumbnail)
        assertNull(SpotifyMeta.parse("""{"thumbnail_url":"https://i.scdn.co/image/abc"}"""))
        assertNull(SpotifyMeta.parse("""{"title":"   "}"""))
        assertNull(SpotifyMeta.parse("not json"))
        assertNull(SpotifyMeta.parse("[]"))
        assertEquals(120, SpotifyMeta.parse("""{"title":"${"x".repeat(500)}"}""")!!.title.length)
    }

    @Test
    fun theSpotifyPageHoldsOnlyTheCheckedAddress() {
        val link = SpotifyLink.parse("spotify:track:$track")!!
        val page = EmbedHtml.spotify(link)
        assertTrue(page.contains("src=\"https://open.spotify.com/embed/track/$track?utm_source=generator&theme=0\""))
        assertTrue(page.contains(EmbedHtml.READY))
        assertFalse(page.contains("http://"))
    }

    @Test
    fun theYouTubePageHoldsOnlyTheCheckedIds() {
        val video = EmbedHtml.youtube(VideoRef.youtube("dQw4w9WgXcQ")!!)
        assertTrue(video.contains("videoId:'dQw4w9WgXcQ'"))
        assertTrue(video.contains("host:'https://www.youtube-nocookie.com'"))
        assertTrue(video.contains(EmbedHtml.READY))
        assertTrue(video.contains(EmbedHtml.TIMEOUT))

        val list = EmbedHtml.youtube(VideoRef.youtube(null, "PLabcdefghij1234")!!)
        assertTrue(list.contains("listType:'playlist',list:'PLabcdefghij1234'"))
        assertFalse(list.contains("videoId"))
    }

    @Test
    fun theDailymotionPageUsesTheEmbedAddress() {
        val page = EmbedHtml.dailymotion(VideoRef.dailymotion("x8abcde")!!)
        assertTrue(page.contains("https://www.dailymotion.com/embed/video/x8abcde?autoplay=1"))
        assertNotNull(page)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aPageForTheWrongHostIsNeverBuilt() {
        EmbedHtml.youtube(VideoRef.dailymotion("x8abcde")!!)
    }
}
