package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.httpError
import app.zanime.core.parseJson
import app.zanime.model.Kind
import app.zanime.model.TitlePref
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    private fun json(text: String) = parseJson(text) as JsonObject

    @Test
    fun synopsesBecomePlainTextWithoutSpoilers() {
        val raw = "A hero.<br><br>~!He dies.!~ Read <i>more</i> &amp; more&#33; [Wiki](https://example.org)"
        assertEquals("A hero.\n\n Read more & more! Wiki".replace("\n\n ", "\n\n"), cleanDescription(raw))
        assertNull(cleanDescription("<br>"))
    }

    @Test
    fun titlesFallBackToWhatExists() {
        val media = AniListParser.media(
            json("""{"id":5,"type":"MANGA","title":{"romaji":"Kuro","english":null,"native":"黒"},"isAdult":false}"""),
        )!!
        assertEquals(Kind.MANGA, media.kind)
        assertEquals("Kuro", media.title.display(TitlePref.ENGLISH))
        assertEquals(listOf("黒"), media.title.alternates(TitlePref.ENGLISH))
    }

    @Test
    fun aMissingRatingStaysUnknown() {
        assertNull(AniListParser.media(json("""{"id":5,"type":"ANIME"}"""))!!.isAdult)
    }

    @Test
    fun onlyWorkingHttpsStreamingLinksAreOffered() {
        val detail = AniListParser.detail(
            json(
                """{"Media":{"id":1,"type":"ANIME","externalLinks":[
                {"url":"https://a.example/x","site":"A","type":"STREAMING"},
                {"url":"https://b.example/x","site":"B","type":"STREAMING","isDisabled":true},
                {"url":"http://c.example/x","site":"C","type":"STREAMING"},
                {"url":"https://d.example/x","site":"D","type":"SOCIAL"}]}}""",
            ),
        )!!
        assertEquals(listOf("A"), detail.officialLinks.map { it.site })
    }

    @Test
    fun comicEpisodesAreReadInOrder() {
        val episodes = PepperCarrot.parse(
            """[{"name":"ep02_Rainbow-potions","total_pages":6,"translated_languages":["en","fr"]},
                {"name":"ep01_Potion-of-Flight","total_pages":"3","translated_languages":["fr"]},
                {"name":"not-an-episode","total_pages":1}]""",
        )
        assertEquals(listOf(1, 2), episodes.map { it.number })
        assertEquals("Potion of Flight", episodes[0].title)
        assertEquals("fr", episodes[0].language("id"))
        assertEquals("en", episodes[1].language("id"))
        assertEquals(
            "https://www.peppercarrot.com/0_sources/ep01_Potion-of-Flight/low-res/fr_Pepper-and-Carrot_by-David-Revoy_E01P00.jpg",
            episodes[0].pageUrl("fr", 0),
        )
    }

    @Test
    fun classicsUseOnlyPlayableWikimediaEncodes() {
        val file = Classics.files.first()
        val text = """{"query":{"pages":[{"title":${"\"" + file.replace("\"", "\\\"") + "\""},"videoinfo":[{
            "duration":240.5,"thumburl":"https://upload.wikimedia.org/t.jpg","descriptionurl":"https://commons.wikimedia.org/wiki/x",
            "derivatives":[
              {"src":"https://upload.wikimedia.org/a.ogv","type":"video/ogg","height":480},
              {"src":"https://upload.wikimedia.org/a.720p.webm","type":"video/webm; codecs=\"vp9\"","height":720},
              {"src":"https://upload.wikimedia.org/a.360p.webm","type":"video/webm","height":360},
              {"src":"https://elsewhere.example/a.mp4","type":"video/mp4","height":1080}]}]}]}}"""
        val classic = Classics.parse(text).single()
        assertEquals(listOf(720, 360), classic.variants.map { it.height })
        assertEquals(240, classic.durationSeconds)
        assertEquals(720, classic.preferredVariant()!!.height)
        assertEquals(360, classic.preferredVariant(maxHeight = 480)!!.height)
    }

    @Test
    fun onlyTrailersOnPlayableHostsAreKept() {
        fun trailerOf(media: String) = AniListParser.detail(json("""{"Media":$media}"""))!!.trailer

        val youtube = trailerOf(
            """{"id":1,"type":"ANIME","trailer":{"id":"dQw4w9WgXcQ","site":"youtube","thumbnail":"https://i.ytimg.com/vi/a/hq.jpg"}}""",
        )!!
        assertEquals("youtube", youtube.site)
        assertEquals("dQw4w9WgXcQ", youtube.id)
        assertEquals("https://i.ytimg.com/vi/a/hq.jpg", youtube.thumbnail)

        assertEquals("x8abcde", trailerOf("""{"id":1,"type":"ANIME","trailer":{"id":"x8abcde","site":"dailymotion","thumbnail":null}}""")!!.id)
        assertNull(trailerOf("""{"id":1,"type":"ANIME","trailer":{"id":"123","site":"vimeo"}}"""))
        assertNull(trailerOf("""{"id":1,"type":"ANIME","trailer":{"id":"  ","site":"youtube"}}"""))
        assertNull(trailerOf("""{"id":1,"type":"ANIME","trailer":null}"""))
        assertNull(trailerOf("""{"id":1,"type":"ANIME"}"""))
        assertNull(trailerOf("""{"id":1,"type":"ANIME","trailer":{"id":"dQw4w9WgXcQ","site":"youtube","thumbnail":"http://x.example/a.jpg"}}""")!!.thumbnail)
    }

    @Test
    fun serverAnswersKeepTheirMeaning() {
        assertEquals(AppError.Unauthorized, httpError(401))
        assertEquals(AppError.Forbidden, httpError(403))
        assertEquals(AppError.RateLimited, httpError(429))
        assertEquals("SERVER_UNAVAILABLE", httpError(503).code)
    }
}
