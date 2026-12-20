package app.zanime.data

import app.zanime.core.int
import app.zanime.core.long
import app.zanime.core.parseJson
import app.zanime.core.str
import kotlinx.serialization.json.JsonObject

/**
 * The newest published build, read from `version.json` on the latest GitHub Release.
 *
 * Only identifiers are taken from the file. The APK address is rebuilt from checked parts, so a
 * damaged or tampered file can never point the app at another host.
 */
data class UpdatePolicy(
    val minVersionCode: Int,
    val latestVersionCode: Int,
    val latestVersionName: String,
    val apkName: String,
    val sha256: String,
    val sizeBytes: Long?,
    /** SHA-256 of the certificate that signed the APK, when the release states it. */
    val signerSha256: String?,
    val notes: String,
) {
    fun requiresUpdate(installed: Int) = installed < minVersionCode
    fun offersUpdate(installed: Int) = installed < latestVersionCode

    /** The APK file attached to that release. */
    val downloadUrl: String get() = "$RELEASES/download/v$latestVersionName/$apkName"

    companion object {
        const val REPO = "CFSTUDIO-project/Zanime"
        const val RELEASES = "https://github.com/$REPO/releases"

        /** GitHub serves the newest published release's file under this fixed address. */
        const val VERSION_FILE_URL = "$RELEASES/latest/download/version.json"

        private val versionName = Regex("^[0-9]{1,4}\\.[0-9]{1,4}\\.[0-9]{1,6}$")
        private val apkFile = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}\\.apk$")
        private val digest = Regex("^[0-9a-f]{64}$")

        fun parse(text: String): UpdatePolicy? {
            val json = runCatching { parseJson(text) as? JsonObject }.getOrNull() ?: return null
            val code = json.int("versionCode")?.takeIf { it > 0 } ?: return null
            val name = json.str("versionName")?.takeIf { versionName.matches(it) } ?: return null
            val apk = json.str("apk")?.takeIf { apkFile.matches(it) } ?: return null
            val sha = json.str("sha256")?.lowercase()?.takeIf { digest.matches(it) } ?: return null
            return UpdatePolicy(
                minVersionCode = json.int("minSupportedVersionCode")?.coerceAtLeast(1) ?: 1,
                latestVersionCode = code,
                latestVersionName = name,
                apkName = apk,
                sha256 = sha,
                sizeBytes = json.long("size")?.takeIf { it > 0 },
                signerSha256 = json.str("signerSha256")?.lowercase()?.takeIf { digest.matches(it) },
                notes = json.str("notes").orEmpty().trim().take(2000),
            )
        }
    }
}
