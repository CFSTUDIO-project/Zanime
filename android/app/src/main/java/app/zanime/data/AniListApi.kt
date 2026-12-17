package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.core.fetch
import app.zanime.core.httpError
import app.zanime.core.obj
import app.zanime.core.objects
import app.zanime.core.parseJson
import app.zanime.core.int
import app.zanime.core.str
import app.zanime.model.AiringStatus
import app.zanime.model.Kind
import app.zanime.model.SearchRequest
import app.zanime.model.SortBy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** AniList GraphQL: catalog metadata only. It grants no right to stream or reproduce works. */
class AniListApi(
    private val http: OkHttpClient,
    private val endpoint: String = "https://graphql.anilist.co",
) {
    private val card by lazy { resource("card") }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("graphql/$name.graphql")) { "Missing query $name" }
            .bufferedReader()
            .use { it.readText() }

    suspend fun query(name: String, variables: JsonObject): JsonObject {
        val body = buildJsonObject {
            put("query", resource(name) + "\n" + card)
            put("variables", variables)
        }.toString()
        val request = Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val result = http.fetch(request)
        return withContext(Dispatchers.Default) {
            val root = runCatching { parseJson(result.body) as? JsonObject }.getOrNull()
            val graphQlStatus = root?.objects("errors")?.firstOrNull()?.int("status")
            if (!result.ok) {
                // AniList answers 403 while it has its API switched off for stability.
                val disabled = result.code == 403 &&
                    root?.objects("errors")?.any { it.str("message")?.contains("disabled", true) == true } == true
                throw AppException(if (disabled) AppError.Unavailable(503) else httpError(result.code))
            }
            root?.obj("data")
                ?: throw AppException(graphQlStatus?.let(::httpError) ?: AppError.Unexpected("Empty response"))
        }
    }

    companion object {
        fun searchVariables(request: SearchRequest, page: Int): JsonObject = buildJsonObject {
            val text = request.text.trim()
            put("page", page)
            if (text.isNotEmpty()) put("search", text)
            request.kind?.let { put("type", if (it == Kind.ANIME) "ANIME" else "MANGA") }
            val sort = when (request.sort) {
                SortBy.RELEVANCE -> if (text.isNotEmpty()) "SEARCH_MATCH" else "POPULARITY_DESC"
                SortBy.POPULARITY -> "POPULARITY_DESC"
                SortBy.TRENDING -> "TRENDING_DESC"
                SortBy.SCORE -> "SCORE_DESC"
                SortBy.NEWEST -> "START_DATE_DESC"
            }
            put("sort", JsonArray(listOf(JsonPrimitive(sort))))
            if (request.genres.isNotEmpty()) put("genres", JsonArray(request.genres.sorted().map(::JsonPrimitive)))
            if (request.tags.isNotEmpty()) put("tags", JsonArray(request.tags.sorted().map(::JsonPrimitive)))
            request.status?.let { put("status", it.name) }
            request.format?.let { put("format", it) }
            request.country?.let { put("country", it) }
            request.year?.let {
                // FuzzyDateInt is YYYYMMDD and both bounds are exclusive.
                put("startAfter", it * 10000)
                put("startBefore", (it + 1) * 10000)
            }
        }

        /** AniList season for a calendar month (1 to 12). December belongs to next year's winter. */
        fun season(year: Int, month: Int): Pair<String, Int> = when (month) {
            12 -> "WINTER" to year + 1
            1, 2 -> "WINTER" to year
            3, 4, 5 -> "SPRING" to year
            6, 7, 8 -> "SUMMER" to year
            else -> "FALL" to year
        }

        val statuses = AiringStatus.entries
    }
}
