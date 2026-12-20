package app.zanime.data

import app.zanime.core.array
import app.zanime.core.bool
import app.zanime.core.int
import app.zanime.core.long
import app.zanime.core.obj
import app.zanime.core.objects
import app.zanime.core.str
import app.zanime.core.strings
import app.zanime.model.ExternalLink
import app.zanime.model.HomeAnime
import app.zanime.model.HomeComics
import app.zanime.model.Kind
import app.zanime.model.Media
import app.zanime.model.MediaDetail
import app.zanime.model.MediaPage
import app.zanime.model.OfficialEpisode
import app.zanime.model.Tag
import app.zanime.model.Title
import app.zanime.model.Trailer
import kotlinx.serialization.json.JsonObject

/** Turns AniList response objects into app models. Pure functions, unit tested. */
object AniListParser {

    fun media(json: JsonObject): Media? {
        val id = json.int("id") ?: return null
        val title = json.obj("title")
        val cover = json.obj("coverImage")
        return Media(
            id = id,
            kind = if (json.str("type") == "MANGA") Kind.MANGA else Kind.ANIME,
            title = Title(title?.str("romaji"), title?.str("english"), title?.str("native")),
            cover = cover?.str("extraLarge") ?: cover?.str("large"),
            coverColor = cover?.str("color"),
            banner = json.str("bannerImage"),
            format = json.str("format"),
            status = json.str("status"),
            episodes = json.int("episodes"),
            chapters = json.int("chapters"),
            score = json.int("averageScore"),
            genres = json.strings("genres"),
            isAdult = json.bool("isAdult"),
            country = json.str("countryOfOrigin"),
            year = json.int("seasonYear") ?: json.obj("startDate")?.int("year"),
            description = cleanDescription(json.str("description")),
            tags = json.objects("tags").mapNotNull { tag ->
                tag.str("name")?.let { Tag(it, tag.bool("isAdult") == true, tag.int("rank") ?: 0) }
            },
        )
    }

    private fun list(data: JsonObject, alias: String): List<Media> =
        data.obj(alias)?.objects("media").orEmpty().mapNotNull(::media).distinctBy { it.id }

    fun homeAnime(data: JsonObject) = HomeAnime(list(data, "trending"), list(data, "seasonal"), list(data, "top"))

    fun homeComics(data: JsonObject) = HomeComics(
        list(data, "trending"),
        list(data, "manhwa"),
        list(data, "manhua"),
        list(data, "top"),
    )

    fun page(data: JsonObject, requestedPage: Int): MediaPage {
        val page = data.obj("Page")
        val info = page?.obj("pageInfo")
        return MediaPage(
            items = page?.objects("media").orEmpty().mapNotNull(::media),
            page = info?.int("currentPage") ?: requestedPage,
            hasNext = info?.bool("hasNextPage") == true,
        )
    }

    fun detail(data: JsonObject): MediaDetail? {
        val json = data.obj("Media") ?: return null
        val base = media(json) ?: return null
        return MediaDetail(
            media = base,
            synonyms = json.strings("synonyms"),
            studios = json.obj("studios")?.objects("nodes").orEmpty().mapNotNull { it.str("name") },
            duration = json.int("duration"),
            volumes = json.int("volumes"),
            season = json.str("season"),
            nextEpisode = json.obj("nextAiringEpisode")?.int("episode"),
            nextAiringAt = json.obj("nextAiringEpisode")?.long("airingAt"),
            officialLinks = json.objects("externalLinks").mapNotNull { link ->
                val url = link.str("url") ?: return@mapNotNull null
                if (link.str("type") != "STREAMING" || link.bool("isDisabled") == true) return@mapNotNull null
                if (!url.startsWith("https://")) return@mapNotNull null
                ExternalLink(link.str("site") ?: url, url, link.str("language"))
            },
            officialEpisodes = json.objects("streamingEpisodes").mapNotNull { episode ->
                val url = episode.str("url")?.replaceFirst("http://", "https://") ?: return@mapNotNull null
                if (!url.startsWith("https://")) return@mapNotNull null
                OfficialEpisode(
                    title = episode.str("title") ?: "",
                    thumbnail = episode.str("thumbnail"),
                    url = url,
                    site = episode.str("site") ?: "",
                )
            },
            recommendations = json.obj("recommendations")?.objects("nodes").orEmpty()
                .mapNotNull { it.obj("mediaRecommendation") }
                .mapNotNull(::media)
                .distinctBy { it.id },
            siteUrl = json.str("siteUrl"),
            trailer = trailer(json.obj("trailer")),
        )
    }

    /** Only trailers on hosts whose own player Zanime can show; anything else is left out. */
    private fun trailer(json: JsonObject?): Trailer? {
        if (json == null) return null
        val site = json.str("site")?.lowercase() ?: return null
        val id = json.str("id")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (site != "youtube" && site != "dailymotion") return null
        return Trailer(site, id, json.str("thumbnail")?.takeIf { it.startsWith("https://") })
    }
}
