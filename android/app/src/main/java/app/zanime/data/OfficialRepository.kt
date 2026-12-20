package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.core.fetch
import app.zanime.core.httpError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Reads what the official channels uploaded last, and keeps each answer for a few minutes. */
class OfficialRepository(
    private val http: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Kept(val at: Long, val videos: List<OfficialVideo>)

    private val kept = HashMap<String, Kept>()

    suspend fun latest(channel: OfficialChannel, force: Boolean = false): List<OfficialVideo> {
        kept[channel.id]?.takeIf { !force && clock() - it.at < FRESH_MS }?.let { return it.videos }
        val request = Request.Builder()
            .url(YouTubeFeed.feedUrl(channel.id))
            .header("Accept", "application/atom+xml, application/xml;q=0.9")
            .build()
        val result = http.fetch(request)
        if (!result.ok) throw AppException(httpError(result.code))
        val parsed = withContext(Dispatchers.Default) {
            runCatching { YouTubeFeed.parse(result.body, channel) }.getOrDefault(emptyList())
        }
        if (parsed.isEmpty()) throw AppException(AppError.Unexpected("No videos listed"))
        kept[channel.id] = Kept(clock(), parsed)
        return parsed
    }

    private companion object {
        const val FRESH_MS = 10 * 60 * 1000L
    }
}
