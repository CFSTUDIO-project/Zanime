package app.zanime.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VideoRefTest {
    private val id = "dQw4w9WgXcQ"

    @Test
    fun aYouTubeIdBecomesAWatchLinkAndAThumbnail() {
        val ref = VideoRef.youtube(id)!!
        assertEquals("https://www.youtube.com/watch?v=$id", ref.watchUrl)
        assertEquals("https://i.ytimg.com/vi/$id/hqdefault.jpg", ref.thumbnail)
        assertEquals(VideoSite.YOUTUBE, ref.site)
    }

    @Test
    fun identifiersThatCouldCarryScriptAreRejected() {
        assertNull(VideoRef.youtube("short"))
        assertNull(VideoRef.youtube("abc'];alert(1)//"))
        assertNull(VideoRef.youtube("dQw4w9WgXcQ</script>"))
        assertNull(VideoRef.dailymotion("x8ab cde"))
        assertNull(VideoRef.dailymotion("x8abcde'\"><"))
        assertNull(VideoRef.youtube(null, null))
    }

    @Test
    fun autoMadeMixesAreNotPlaylists() {
        assertNull(VideoRef.youtube(null, "RDabcdefghij1234"))
        val list = VideoRef.youtube(null, "PLabcdefghij1234")!!
        assertEquals("https://www.youtube.com/playlist?list=PLabcdefghij1234", list.watchUrl)
        assertNull(list.thumbnail)
    }

    @Test
    fun commonYouTubeLinksAreRecognised() {
        val expected = VideoRef.youtube(id)
        listOf(
            "https://youtu.be/$id?t=5",
            "https://www.youtube.com/watch?v=$id",
            "https://m.youtube.com/watch?v=$id&feature=share",
            "https://www.youtube.com/embed/$id",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube-nocookie.com/embed/$id",
            "  https://youtu.be/$id  ",
        ).forEach { assertEquals(it, expected, VideoRef.parse(it)) }
        assertEquals(
            VideoRef.youtube(id, "PLabcdefghij1234"),
            VideoRef.parse("https://www.youtube.com/watch?v=$id&list=PLabcdefghij1234"),
        )
        assertEquals(
            VideoRef.youtube(null, "PLabcdefghij1234"),
            VideoRef.parse("https://www.youtube.com/embed/videoseries?list=PLabcdefghij1234"),
        )
    }

    @Test
    fun commonDailymotionLinksAreRecognised() {
        val expected = VideoRef.dailymotion("x8abcde")
        assertNotNull(expected)
        listOf(
            "https://www.dailymotion.com/video/x8abcde",
            "https://dai.ly/x8abcde",
            "https://www.dailymotion.com/embed/video/x8abcde",
            "https://www.dailymotion.com/video/x8abcde_some-title_news",
        ).forEach { assertEquals(it, expected, VideoRef.parse(it)) }
        assertEquals("https://www.dailymotion.com/video/x8abcde", expected!!.watchUrl)
    }

    @Test
    fun otherAddressesAreNotVideos() {
        assertNull(VideoRef.parse("http://www.youtube.com/watch?v=$id"))
        assertNull(VideoRef.parse("https://evil.example/watch?v=$id"))
        assertNull(VideoRef.parse("https://www.youtube.com.evil.example/watch?v=$id"))
        assertNull(VideoRef.parse("https://www.youtube.com/results?search_query=anime"))
        assertNull(VideoRef.parse("https://vimeo.com/123456"))
        assertNull(VideoRef.parse("javascript:alert(1)"))
        assertNull(VideoRef.parse(""))
    }

    @Test
    fun trailersOnlyComeFromHostsWithAnEmbeddedPlayer() {
        assertEquals(VideoRef.youtube(id), VideoRef.trailer("youtube", id))
        assertEquals(VideoRef.youtube(id), VideoRef.trailer("YouTube", id))
        assertEquals(VideoRef.dailymotion("x8abcde"), VideoRef.trailer("dailymotion", "x8abcde"))
        assertNull(VideoRef.trailer("vimeo", "123456"))
        assertNull(VideoRef.trailer(null, id))
        assertNull(VideoRef.trailer("youtube", null))
    }

    @Test
    fun screenArgumentsAreCheckedAgain() {
        assertEquals(VideoRef.youtube(id), VideoRef.of("yt", id, null))
        assertEquals(VideoRef.dailymotion("x8abcde"), VideoRef.of("dm", "x8abcde", null))
        assertNull(VideoRef.of("xx", id, null))
        assertNull(VideoRef.of(null, id, null))
        assertNull(VideoRef.of("yt", "bad id", null))
    }
}
