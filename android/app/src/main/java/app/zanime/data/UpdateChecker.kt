package app.zanime.data

import android.content.Context
import app.zanime.core.AppError
import app.zanime.core.fetch
import app.zanime.core.httpError
import app.zanime.core.toAppError
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface UpdateCheck {
    data class Found(val policy: UpdatePolicy) : UpdateCheck

    /** GitHub has no published release yet, which is not an error. */
    data object NoRelease : UpdateCheck

    data class Failed(val error: AppError) : UpdateCheck
}

/**
 * Asks GitHub which build is the newest. If GitHub can't be reached the app carries on and the
 * last answer it got is used for the "update required" gate.
 */
class UpdateChecker(context: Context, private val http: OkHttpClient) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun cached(): UpdatePolicy? = prefs.getString("policy", null)?.let { UpdatePolicy.parse(it) }

    /** True when the answer is recent enough that asking again would only waste the person's data. */
    fun checkedRecently(): Boolean = System.currentTimeMillis() - prefs.getLong("checkedAt", 0L) < RECHECK_AFTER_MS

    suspend fun check(): UpdateCheck = try {
        val request = Request.Builder().url(UpdatePolicy.VERSION_FILE_URL).header("Cache-Control", "no-cache").build()
        val result = http.fetch(request)
        when {
            result.ok -> {
                val policy = UpdatePolicy.parse(result.body)
                if (policy == null) {
                    UpdateCheck.Failed(AppError.Unexpected("version.json"))
                } else {
                    prefs.edit().putString("policy", result.body).putLong("checkedAt", System.currentTimeMillis()).apply()
                    UpdateCheck.Found(policy)
                }
            }
            result.code == 404 -> UpdateCheck.NoRelease
            else -> UpdateCheck.Failed(httpError(result.code))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        UpdateCheck.Failed(e.toAppError())
    }

    /** "Later" is remembered per version, so a build is offered once and the next one is offered again. */
    fun isDismissed(policy: UpdatePolicy) = prefs.getInt("dismissed", 0) >= policy.latestVersionCode

    fun dismiss(policy: UpdatePolicy) {
        prefs.edit().putInt("dismissed", policy.latestVersionCode).apply()
    }

    private companion object {
        const val RECHECK_AFTER_MS = 6 * 60 * 60 * 1000L
    }
}
