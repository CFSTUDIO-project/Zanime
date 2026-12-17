package app.zanime.data

import android.content.Context
import app.zanime.core.fetch
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Reads the version policy from the Support site. If the site is unreachable the last known
 * policy is used, and with none at all the app simply carries on.
 */
class UpdateChecker(context: Context, private val http: OkHttpClient, private val supportUrl: String) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun cached(): UpdatePolicy? = prefs.getString("policy", null)?.let { UpdatePolicy.parse(it, supportUrl) }

    /** The policy the Support site serves right now, or null if it could not be read. */
    suspend fun fetch(): UpdatePolicy? {
        if (!supportUrl.startsWith("https://")) return null
        return try {
            val request = Request.Builder().url("$supportUrl/app/version.json").header("Cache-Control", "no-cache").build()
            val result = http.fetch(request)
            val policy = if (result.ok) UpdatePolicy.parse(result.body, supportUrl) else null
            if (policy != null) prefs.edit().putString("policy", result.body).apply()
            policy
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    suspend fun refresh(): UpdatePolicy? = fetch() ?: cached()
}
