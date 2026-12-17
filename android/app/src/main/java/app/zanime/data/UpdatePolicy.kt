package app.zanime.data

import app.zanime.core.int
import app.zanime.core.parseJson
import app.zanime.core.str
import kotlinx.serialization.json.JsonObject

/** The minimum and latest builds published by the Support site. */
data class UpdatePolicy(
    val minVersionCode: Int,
    val latestVersionCode: Int,
    val latestVersionName: String,
    val downloadUrl: String,
) {
    fun requiresUpdate(installed: Int) = installed < minVersionCode
    fun offersUpdate(installed: Int) = installed < latestVersionCode

    companion object {
        const val RELEASES = "https://github.com/CFSTUDIO-project/Zanime/releases"

        /** Only https links to the official repository or Support site are accepted. */
        fun parse(text: String, supportUrl: String): UpdatePolicy? {
            val json = runCatching { parseJson(text) as? JsonObject }.getOrNull() ?: return null
            val min = json.int("minSupportedVersionCode") ?: return null
            val url = json.str("downloadUrl")?.takeIf { url ->
                url.startsWith("https://github.com/CFSTUDIO-project/Zanime/", ignoreCase = true) ||
                    (supportUrl.startsWith("https://") && url.startsWith("$supportUrl/"))
            } ?: RELEASES
            return UpdatePolicy(
                minVersionCode = min,
                latestVersionCode = json.int("latestVersionCode") ?: min,
                latestVersionName = json.str("latestVersionName").orEmpty(),
                downloadUrl = url,
            )
        }
    }
}
