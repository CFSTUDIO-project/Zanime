package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.model.HomeAnime
import app.zanime.model.HomeComics
import app.zanime.model.Media
import app.zanime.model.MediaDetail
import app.zanime.model.MediaPage
import app.zanime.model.SearchRequest
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Catalog access with a short in-memory cache, to stay well inside the source's rate limit.
 * Nothing is bulk-downloaded or written to disk. Call from the main thread.
 */
class CatalogRepository(
    private val api: AniListApi,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private data class Entry(val storedAt: Long, val value: Any)

    private val cache = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean = size > 60
    }

    /** Titles already seen in lists, so a title page can draw its header at once. */
    private val seen = object : LinkedHashMap<Int, Media>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Media>): Boolean = size > 400
    }

    fun peek(id: Int): Media? = seen[id]

    private fun remember(vararg lists: List<Media>) {
        lists.forEach { list -> list.forEach { seen[it.id] = it } }
    }

    private inline fun <reified T : Any> cached(key: String, ttl: Long): T? {
        val entry = cache[key] ?: return null
        return if (now() - entry.storedAt < ttl) entry.value as? T else null
    }

    private fun <T : Any> store(key: String, value: T): T {
        cache[key] = Entry(now(), value)
        return value
    }

    suspend fun homeAnime(force: Boolean = false): HomeAnime {
        if (!force) cached<HomeAnime>("home:anime", HOME_TTL)?.let { return it }
        val calendar = Calendar.getInstance()
        val (season, year) = AniListApi.season(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1)
        val data = api.query(
            "home_anime",
            buildJsonObject {
                put("season", season)
                put("year", year)
            },
        )
        val home = withContext(Dispatchers.Default) { AniListParser.homeAnime(data) }
        remember(home.trending, home.seasonal, home.top)
        return store("home:anime", home)
    }

    suspend fun homeComics(force: Boolean = false): HomeComics {
        if (!force) cached<HomeComics>("home:comics", HOME_TTL)?.let { return it }
        val data = api.query("home_comics", buildJsonObject {})
        val home = withContext(Dispatchers.Default) { AniListParser.homeComics(data) }
        remember(home.trending, home.manhwa, home.manhua, home.top)
        return store("home:comics", home)
    }

    suspend fun search(request: SearchRequest, page: Int): MediaPage {
        val key = "search:$page:$request"
        cached<MediaPage>(key, SEARCH_TTL)?.let { return it }
        val data = api.query("search", AniListApi.searchVariables(request, page))
        val results = withContext(Dispatchers.Default) { AniListParser.page(data, page) }
        remember(results.items)
        return store(key, results)
    }

    suspend fun detail(id: Int, force: Boolean = false): MediaDetail {
        val key = "detail:$id"
        if (!force) cached<MediaDetail>(key, DETAIL_TTL)?.let { return it }
        val data = api.query("detail", buildJsonObject { put("id", id) })
        val detail = withContext(Dispatchers.Default) { AniListParser.detail(data) }
            ?: throw AppException(AppError.NotFound)
        remember(listOf(detail.media), detail.recommendations)
        return store(key, detail)
    }

    private companion object {
        const val HOME_TTL = 10 * 60_000L
        const val SEARCH_TTL = 5 * 60_000L
        const val DETAIL_TTL = 30 * 60_000L
    }
}
