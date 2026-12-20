package app.zanime.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialChannelsTest {
    private val channel = OfficialChannel("UCxxnxya_32jcKj4yN1_kD7A", "Muse Indonesia", "@MuseIndonesia", "id")

    private fun entry(id: String, title: String, published: String = "2026-12-18T09:00:07+00:00") = """
 <entry>
  <id>yt:video:$id</id>
  <yt:videoId>$id</yt:videoId>
  <yt:channelId>xxnxya_32jcKj4yN1_kD7A</yt:channelId>
  <title>$title</title>
  <link rel="alternate" href="https://www.youtube.com/watch?v=$id"/>
  <author>
   <name>Muse Indonesia</name>
   <uri>https://www.youtube.com/channel/UCxxnxya_32jcKj4yN1_kD7A</uri>
  </author>
  <published>$published</published>
  <updated>2026-12-19T01:00:10+00:00</updated>
  <media:group>
   <media:title>$title</media:title>
   <media:content url="https://www.youtube.com/v/$id?version=3" type="application/x-shockwave-flash" width="640" height="390"/>
   <media:thumbnail url="https://i2.ytimg.com/vi/$id/hqdefault.jpg" width="480" height="360"/>
   <media:description>Not the title</media:description>
  </media:group>
 </entry>"""

    private fun feed(vararg entries: String) = """<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
 <link rel="self" href="http://www.youtube.com/feeds/videos.xml?channel_id=UCxxnxya_32jcKj4yN1_kD7A"/>
 <id>yt:channel:xxnxya_32jcKj4yN1_kD7A</id>
 <title>Muse Indonesia</title>
 <author><name>Muse Indonesia</name></author>
 <published>2018-01-01T00:00:00+00:00</published>
${entries.joinToString("\n")}
</feed>"""

    @Test
    fun readsIdTitleDateAndChannelName() {
        val videos = YouTubeFeed.parse(
            feed(entry("bawDOWOF6Mg", "Doraemon - Episode 182 [Bahasa Indonesia]")),
            channel,
        )
        assertEquals(1, videos.size)
        val video = videos.single()
        assertEquals("bawDOWOF6Mg", video.id)
        assertEquals("Doraemon - Episode 182 [Bahasa Indonesia]", video.title)
        assertEquals("Muse Indonesia", video.channel)
        assertEquals(Instant.parse("2026-12-18T09:00:07Z").toEpochMilli(), video.publishedAt)
    }

    @Test
    fun theFeedsOwnTitleIsNeverTakenForAVideo() {
        assertTrue(YouTubeFeed.parse(feed(), channel).isEmpty())
    }

    @Test
    fun unescapesTitlesOnce() {
        val title = "Tom &amp; Jerry &lt;3 &quot;hi&quot; &#39;x&#39; &#x1F600; &amp;lt;"
        val video = YouTubeFeed.parse(feed(entry("aaaaaaaaaaa", title)), channel).single()
        assertEquals("Tom & Jerry <3 \"hi\" 'x' \uD83D\uDE00 &lt;", video.title)
    }

    @Test
    fun skipsShortsAndHighlightClipsThatStartWithAHashtag() {
        val videos = YouTubeFeed.parse(
            feed(
                entry("bQ4_zYm_Xz4", "#highlight #ansatsukizoku Apa ini?"),
                entry("iW5NMtcV4Ng", "A Certain Item of Dark Side - Episode 10 [Takarir Indonesia]"),
            ),
            channel,
        )
        assertEquals(listOf("iW5NMtcV4Ng"), videos.map { it.id })
    }

    @Test
    fun ignoresEntriesWhoseIdIsNotAYouTubeId() {
        val videos = YouTubeFeed.parse(
            feed(
                entry("short", "Too short"),
                entry("has space!!", "Bad characters"),
                entry("good_id-123", "Fine"),
            ),
            channel,
        )
        assertEquals(listOf("good_id-123"), videos.map { it.id })
    }

    @Test
    fun keepsTheFeedsOrderRemovesRepeatsAndCapsTheList() {
        val many = (1..20).map { entry("vid%08d".format(it), "Episode $it") }
        val videos = YouTubeFeed.parse(feed(*many.toTypedArray(), many.first()), channel)
        assertEquals(YouTubeFeed.MAX, videos.size)
        assertEquals("vid00000001", videos.first().id)
        assertEquals(videos.size, videos.map { it.id }.toSet().size)
    }

    @Test
    fun aMissingOrBrokenDateIsOnlyMissing() {
        val videos = YouTubeFeed.parse(
            feed(entry("aaaaaaaaaaa", "One", published = "yesterday"), entry("bbbbbbbbbbb", "Two", published = "")),
            channel,
        )
        assertEquals(2, videos.size)
        assertTrue(videos.all { it.publishedAt == null })
    }

    @Test
    fun cleansTitlesBeforeTheyReachTheScreen() {
        assertEquals("a b", YouTubeFeed.clean("  a \n\t b\u0007 "))
        assertEquals(160, YouTubeFeed.clean("x".repeat(300)).length)
        // Cutting must not leave half of an emoji behind.
        val cut = YouTubeFeed.clean("x".repeat(159) + "\uD83D\uDE00")
        assertTrue(cut.none { it.isHighSurrogate() })
    }

    @Test
    fun garbageGivesAnEmptyListInsteadOfACrash() {
        assertTrue(YouTubeFeed.parse("", channel).isEmpty())
        assertTrue(YouTubeFeed.parse("<html>Not a feed</html>", channel).isEmpty())
        assertTrue(YouTubeFeed.parse("<entry><title>No id</title></entry>", channel).isEmpty())
    }

    @Test
    fun buildsTheFeedAddress() {
        assertEquals(
            "https://www.youtube.com/feeds/videos.xml?channel_id=UCxxnxya_32jcKj4yN1_kD7A",
            YouTubeFeed.feedUrl(channel.id),
        )
        assertEquals("https://www.youtube.com/channel/UCxxnxya_32jcKj4yN1_kD7A", channel.pageUrl)
    }

    @Test
    fun aVideoKnowsItsPlayerAndPicture() {
        val video = OfficialVideo("bawDOWOF6Mg", "Doraemon", null, "Muse Indonesia")
        assertEquals(VideoRef.youtube("bawDOWOF6Mg"), video.ref)
        assertEquals("https://i.ytimg.com/vi/bawDOWOF6Mg/hqdefault.jpg", video.thumbnail)
        assertNull(OfficialVideo("nope", "Bad", null, "x").ref)
    }

    @Test
    fun everyListedChannelHasAWellFormedIdAndNobodyIsListedTwice() {
        val shape = Regex("^UC[A-Za-z0-9_-]{22}$")
        assertTrue(OfficialChannels.all.isNotEmpty())
        OfficialChannels.all.forEach {
            assertTrue("bad id ${it.id}", shape.matches(it.id))
            assertTrue(it.name.isNotBlank())
            assertTrue(it.handle.startsWith("@"))
            assertTrue(it.language in setOf("id", "en"))
        }
        assertEquals(OfficialChannels.all.size, OfficialChannels.all.map { it.id }.toSet().size)
        assertEquals(OfficialChannels.all.size, OfficialChannels.all.map { it.name }.toSet().size)
    }

    @Test
    fun putsTheChannelsInThePersonsLanguageFirst() {
        val indonesian = OfficialChannels.orderedFor("id")
        assertEquals(listOf("id", "id"), indonesian.take(2).map { it.language })
        assertEquals(indonesian, OfficialChannels.orderedFor("in"))

        val english = OfficialChannels.orderedFor("en")
        assertEquals("en", english.first().language)
        assertEquals(OfficialChannels.all.size, english.size)
        // Other languages and a missing one keep the plain order.
        assertEquals(OfficialChannels.all, OfficialChannels.orderedFor("fr"))
        assertNotNull(OfficialChannels.orderedFor(null).firstOrNull())
    }
}
