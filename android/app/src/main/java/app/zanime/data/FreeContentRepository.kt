package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.core.fetch
import app.zanime.core.httpError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Fetches the two open-licensed shelves and keeps them for the life of the process. */
class FreeContentRepository(private val http: OkHttpClient) {
    private var episodes: List<ComicEpisode>? = null
    private var classics: List<Classic>? = null

    private suspend fun text(url: String): String {
        val result = http.fetch(Request.Builder().url(url).header("Accept", "application/json").build())
        if (!result.ok) throw AppException(httpError(result.code))
        return result.body
    }

    suspend fun comics(force: Boolean = false): List<ComicEpisode> {
        episodes?.takeUnless { force }?.let { return it }
        val body = text("${PepperCarrot.SOURCES}/episodes.json")
        val parsed = withContext(Dispatchers.Default) { runCatching { PepperCarrot.parse(body) }.getOrDefault(emptyList()) }
        if (parsed.isEmpty()) throw AppException(AppError.Unexpected("No episodes listed"))
        return parsed.also { episodes = it }
    }

    suspend fun classics(force: Boolean = false): List<Classic> {
        classics?.takeUnless { force }?.let { return it }
        val body = text(Classics.apiUrl())
        val parsed = withContext(Dispatchers.Default) { runCatching { Classics.parse(body) }.getOrDefault(emptyList()) }
        if (parsed.isEmpty()) throw AppException(AppError.Unexpected("No videos available"))
        return parsed.also { classics = it }
    }
}
