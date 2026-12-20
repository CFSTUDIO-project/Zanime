package app.zanime.model

enum class Kind { ANIME, MANGA }

enum class TitlePref { ROMAJI, ENGLISH, NATIVE }

data class Title(val romaji: String?, val english: String?, val native: String?) {
    /** The title in the preferred language, falling back to whatever the source has. */
    fun display(pref: TitlePref): String {
        val order = when (pref) {
            TitlePref.ROMAJI -> listOf(romaji, english, native)
            TitlePref.ENGLISH -> listOf(english, romaji, native)
            TitlePref.NATIVE -> listOf(native, romaji, english)
        }
        return order.firstOrNull { !it.isNullOrBlank() } ?: "Untitled"
    }

    /** The other names, without repeating the one being displayed. */
    fun alternates(pref: TitlePref): List<String> =
        listOfNotNull(romaji, english, native).filter { it.isNotBlank() && it != display(pref) }.distinct()
}

data class Tag(val name: String, val isAdult: Boolean, val rank: Int)

data class Media(
    val id: Int,
    val kind: Kind,
    val title: Title,
    val cover: String?,
    val coverColor: String?,
    val banner: String?,
    val format: String?,
    val status: String?,
    val episodes: Int?,
    val chapters: Int?,
    val score: Int?,
    val genres: List<String>,
    /** Null when the source did not say. */
    val isAdult: Boolean?,
    val country: String?,
    val year: Int?,
    val description: String?,
    val tags: List<Tag>,
) {
    val key: String get() = "al:$id"
}

data class ExternalLink(val site: String, val url: String, val language: String?)

/** The official trailer that the catalog links to. [site] is "youtube" or "dailymotion". */
data class Trailer(val site: String, val id: String, val thumbnail: String?)

/** An episode that an official streaming service lists for this title. */
data class OfficialEpisode(val title: String, val thumbnail: String?, val url: String, val site: String)

data class MediaDetail(
    val media: Media,
    val synonyms: List<String>,
    val studios: List<String>,
    val duration: Int?,
    val volumes: Int?,
    val season: String?,
    val nextEpisode: Int?,
    val nextAiringAt: Long?,
    val officialLinks: List<ExternalLink>,
    val officialEpisodes: List<OfficialEpisode>,
    val recommendations: List<Media>,
    val siteUrl: String?,
    val trailer: Trailer? = null,
)

data class MediaPage(val items: List<Media>, val page: Int, val hasNext: Boolean)

data class HomeAnime(val trending: List<Media>, val seasonal: List<Media>, val top: List<Media>)

data class HomeComics(
    val trending: List<Media>,
    val manhwa: List<Media>,
    val manhua: List<Media>,
    val top: List<Media>,
)

enum class SortBy { RELEVANCE, POPULARITY, TRENDING, SCORE, NEWEST }

enum class AiringStatus { RELEASING, FINISHED, NOT_YET_RELEASED, HIATUS }

data class SearchRequest(
    val text: String = "",
    val kind: Kind? = null,
    val sort: SortBy = SortBy.RELEVANCE,
    val genres: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val status: AiringStatus? = null,
    val format: String? = null,
    val country: String? = null,
    val year: Int? = null,
) {
    val activeFilterCount: Int
        get() = genres.size + tags.size +
            listOfNotNull(status, format, country, year).size +
            (if (sort != SortBy.RELEVANCE) 1 else 0)

    val isBlank: Boolean get() = text.isBlank() && activeFilterCount == 0
}
