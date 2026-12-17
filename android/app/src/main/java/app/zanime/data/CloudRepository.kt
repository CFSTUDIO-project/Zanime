package app.zanime.data

import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.core.HttpResult
import app.zanime.core.bool
import app.zanime.core.fetch
import app.zanime.core.httpError
import app.zanime.core.long
import app.zanime.core.parseJson
import app.zanime.core.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** The server's view of the account. Bans are enforced by the database, not only here. */
data class AccountStatus(val restricted: Boolean, val permanent: Boolean, val until: String?, val reason: String?)

data class CloudProfile(val displayName: String, val handle: String?, val bio: String?)

class HandleTakenException : Exception()

class CloudRepository(
    private val http: OkHttpClient,
    private val auth: AuthRepository,
    private val baseUrl: String,
    private val anonKey: String,
) {
    private val jsonType = "application/json".toMediaType()

    private suspend fun send(
        path: String,
        query: Map<String, String> = emptyMap(),
        method: String = "GET",
        body: JsonElement? = null,
        prefer: String? = null,
    ): HttpResult {
        val token = auth.accessToken() ?: throw AppException(AppError.Unauthorized)
        val url = "$baseUrl/rest/v1/$path".toHttpUrl().newBuilder()
            .apply { query.forEach { (name, value) -> addQueryParameter(name, value) } }
            .build()
        val request = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $token")
            .apply { prefer?.let { header("Prefer", it) } }
            .method(method, body?.toString()?.toRequestBody(jsonType))
            .build()
        return http.fetch(request)
    }

    private fun HttpResult.orThrow(): String {
        if (ok) return body
        val message = runCatching { (parseJson(body) as? JsonObject)?.str("message") }.getOrNull()
        throw AppException(if (message == "rate_limited") AppError.RateLimited else httpError(code))
    }

    private fun rows(text: String): List<JsonObject> =
        (parseJson(text) as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

    suspend fun accountStatus(): AccountStatus {
        val text = send("rpc/my_account_status", method = "POST", body = buildJsonObject {}).orThrow()
        val json = parseJson(text) as? JsonObject ?: throw AppException(AppError.Unexpected("Bad status"))
        return AccountStatus(
            restricted = json.bool("restricted") == true,
            permanent = json.bool("permanent") == true,
            until = json.str("until"),
            reason = json.str("reason"),
        )
    }

    suspend fun pullLibrary(): List<LibraryItem> {
        val text = send(
            "library_items",
            query = mapOf("select" to "bucket,item_key,data,updated_at,deleted", "limit" to "2000"),
        ).orThrow()
        return rows(text).mapNotNull { row ->
            val bucket = Bucket.entries.firstOrNull { it.wire == row.str("bucket") } ?: return@mapNotNull null
            val key = row.str("item_key") ?: return@mapNotNull null
            val data = row["data"] as? JsonObject ?: return@mapNotNull null
            LibraryItem.fromData(bucket, key, data, row.long("updated_at") ?: 0L, row.bool("deleted") == true)
        }
    }

    suspend fun pushLibrary(items: List<LibraryItem>) {
        items.chunked(200).forEach { chunk ->
            val body = JsonArray(
                chunk.map { item ->
                    buildJsonObject {
                        put("bucket", item.bucket.wire)
                        put("item_key", item.key)
                        put("data", item.data())
                        put("updated_at", item.updatedAt)
                        put("deleted", item.deleted)
                    }
                },
            )
            send(
                "library_items",
                query = mapOf("on_conflict" to "user_id,bucket,item_key"),
                method = "POST",
                body = body,
                prefer = "resolution=merge-duplicates,return=minimal",
            ).orThrow()
        }
    }

    suspend fun profile(userId: String): CloudProfile? {
        val text = send("profiles", query = mapOf("select" to "display_name,handle,bio", "id" to "eq.$userId")).orThrow()
        val row = rows(text).firstOrNull() ?: return null
        return CloudProfile(row.str("display_name").orEmpty(), row.str("handle"), row.str("bio"))
    }

    suspend fun saveProfile(userId: String, profile: CloudProfile) {
        val body = buildJsonObject {
            put("display_name", profile.displayName)
            if (profile.handle.isNullOrBlank()) put("handle", JsonNull) else put("handle", profile.handle)
            if (profile.bio.isNullOrBlank()) put("bio", JsonNull) else put("bio", profile.bio)
        }
        val result = send("profiles", query = mapOf("id" to "eq.$userId"), method = "PATCH", body = body, prefer = "return=minimal")
        if (result.code == 409) throw HandleTakenException()
        result.orThrow()
    }

    /** True only if the server's protected role table says so. */
    suspend fun isDeveloper(): Boolean =
        rows(send("app_roles", query = mapOf("select" to "role")).orThrow()).any { it.str("role") == "owner" }

    suspend fun submitReport(category: String, targetType: String, targetId: String, details: String) {
        val body = buildJsonObject {
            put("p_category", category)
            put("p_target_type", targetType)
            put("p_target_id", targetId)
            put("p_details", details)
        }
        send("rpc/submit_report", method = "POST", body = body).orThrow()
    }
}
