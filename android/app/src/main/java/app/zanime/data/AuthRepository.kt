package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.core.fetch
import app.zanime.core.httpError
import app.zanime.core.long
import app.zanime.core.obj
import app.zanime.core.parseJson
import app.zanime.core.str
import java.net.URLEncoder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class Account(val userId: String, val email: String?, val name: String?, val avatar: String?)

data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val account: Account)

/**
 * Google sign-in through Supabase Auth in the system browser. The app never sees a Google
 * password and stores only Supabase tokens, encrypted on the device.
 */
class AuthRepository(
    private val http: OkHttpClient,
    private val store: SecureStore,
    private val baseUrl: String,
    private val anonKey: String,
) {
    /** False until the owner has set SUPABASE_URL and SUPABASE_ANON_KEY for the build. */
    val configured: Boolean get() = baseUrl.startsWith("https://") && anonKey.isNotBlank()

    private val state = MutableStateFlow(if (configured) restore() else null)
    val session: StateFlow<Session?> = state.asStateFlow()
    private val refreshLock = Mutex()

    /** The page to open in the browser. The verifier stays on this device. */
    fun authorizeUrl(): String {
        val verifier = Pkce.verifier()
        store.put(VERIFIER, verifier)
        val redirect = URLEncoder.encode(REDIRECT, "UTF-8")
        return "$baseUrl/auth/v1/authorize?provider=google&redirect_to=$redirect" +
            "&code_challenge=${Pkce.challenge(verifier)}&code_challenge_method=s256"
    }

    suspend fun completeSignIn(callbackUrl: String) {
        val code = when (val result = parseAuthCallback(callbackUrl)) {
            is AuthCallback.Code -> result.code
            is AuthCallback.Failed -> throw AppException(AppError.Unexpected(result.reason))
        }
        val verifier = store.get(VERIFIER) ?: throw AppException(AppError.Unexpected("Sign-in expired"))
        val body = buildJsonObject {
            put("auth_code", code)
            put("code_verifier", verifier)
        }
        save(token("pkce", body))
        store.remove(VERIFIER)
    }

    /** A token that is valid for at least another minute, refreshing if needed. */
    suspend fun accessToken(): String? = refreshLock.withLock {
        val current = state.value ?: return null
        if (current.expiresAt - nowSeconds() > 60) return current.accessToken
        return try {
            save(token("refresh_token", buildJsonObject { put("refresh_token", current.refreshToken) })).accessToken
        } catch (e: AppException) {
            // Only a definite rejection ends the session; a flaky network never does.
            if (e.error == AppError.Unauthorized || e.error == AppError.Forbidden) clear()
            throw e
        }
    }

    suspend fun signOut() {
        val token = state.value?.accessToken
        clear()
        if (token != null) runCatching { logout(token, "local") }
    }

    suspend fun signOutOtherDevices() {
        val token = accessToken() ?: return
        logout(token, "others")
    }

    private suspend fun logout(token: String, scope: String) {
        val request = Request.Builder()
            .url("$baseUrl/auth/v1/logout?scope=$scope")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $token")
            .post("{}".toRequestBody(JSON))
            .build()
        val result = http.fetch(request)
        if (!result.ok) throw AppException(httpError(result.code))
    }

    private suspend fun token(grant: String, body: JsonObject): Session {
        val request = Request.Builder()
            .url("$baseUrl/auth/v1/token?grant_type=$grant")
            .header("apikey", anonKey)
            .post(body.toString().toRequestBody(JSON))
            .build()
        val result = http.fetch(request)
        if (!result.ok) {
            // GoTrue reports a dead refresh token or code as 400.
            throw AppException(if (result.code == 400) AppError.Unauthorized else httpError(result.code))
        }
        return parseSession(result.body) ?: throw AppException(AppError.Unexpected("Bad sign-in response"))
    }

    private fun parseSession(text: String): Session? {
        val json = runCatching { parseJson(text) as? JsonObject }.getOrNull() ?: return null
        val user = json.obj("user") ?: return null
        val meta = user.obj("user_metadata")
        return Session(
            accessToken = json.str("access_token") ?: return null,
            refreshToken = json.str("refresh_token") ?: return null,
            expiresAt = json.long("expires_at") ?: (nowSeconds() + (json.long("expires_in") ?: 3600L)),
            account = Account(
                userId = user.str("id") ?: return null,
                email = user.str("email"),
                name = meta?.str("full_name") ?: meta?.str("name"),
                avatar = (meta?.str("avatar_url") ?: meta?.str("picture"))?.takeIf { it.startsWith("https://") },
            ),
        )
    }

    private fun save(session: Session): Session {
        val json = buildJsonObject {
            put("access_token", session.accessToken)
            put("refresh_token", session.refreshToken)
            put("expires_at", session.expiresAt)
            put(
                "user",
                buildJsonObject {
                    put("id", session.account.userId)
                    session.account.email?.let { put("email", it) }
                    put(
                        "user_metadata",
                        buildJsonObject {
                            session.account.name?.let { put("full_name", it) }
                            session.account.avatar?.let { put("avatar_url", it) }
                        },
                    )
                },
            )
        }
        store.put(SESSION, json.toString())
        state.value = session
        return session
    }

    private fun restore(): Session? = store.get(SESSION)?.let(::parseSession)

    private fun clear() {
        store.remove(SESSION)
        state.value = null
    }

    private fun nowSeconds() = System.currentTimeMillis() / 1000

    private companion object {
        const val REDIRECT = "zanime://auth-callback"
        const val SESSION = "session"
        const val VERIFIER = "verifier"
        val JSON = "application/json".toMediaType()
    }
}
