package app.zanime.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import app.zanime.core.AppError
import app.zanime.core.AppException
import app.zanime.core.httpError
import app.zanime.core.toAppError
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Where the download of one build stands. */
sealed interface InstallState {
    data object Idle : InstallState

    data class Downloading(val version: Int, val done: Long, val total: Long) : InstallState {
        /** Null while the server hasn't said how large the file is. */
        val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }

    data class Ready(val version: Int, val file: File) : InstallState

    /** [damaged] means the file arrived but is not the one the release describes. */
    data class Failed(val version: Int, val error: AppError?, val damaged: Boolean) : InstallState
}

enum class InstallLaunch {
    /** Android's installer is on screen and asks the person to confirm. */
    STARTED,

    /** The person has to allow Zanime to install apps first; the right settings page was opened. */
    NEEDS_PERMISSION,

    /** This phone has nothing that can install an APK. */
    NO_INSTALLER,
}

/**
 * Downloads a build from its GitHub Release, checks that it is the file the release describes,
 * and hands it to Android's own installer. Android refuses to install over Zanime unless the new
 * APK carries the same signature, which is what keeps a look-alike from replacing the app.
 */
class UpdateInstaller(
    private val context: Context,
    http: OkHttpClient,
    private val scope: CoroutineScope,
) {
    // The shared client gives a call 25 seconds. An APK on a slow connection needs longer.
    private val client = http.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val folder = File(context.cacheDir, "updates")
    private val current = MutableStateFlow<InstallState>(InstallState.Idle)
    private var job: Job? = null

    val state: StateFlow<InstallState> = current.asStateFlow()

    init {
        // Whatever an earlier run left behind is either installed by now or no longer wanted.
        scope.launch(Dispatchers.IO) { folder.listFiles()?.forEach { it.delete() } }
    }

    fun start(policy: UpdatePolicy) {
        if (job?.isActive == true) return
        val version = policy.latestVersionCode
        val ready = current.value as? InstallState.Ready
        if (ready != null && ready.version == version && ready.file.exists()) return
        current.value = InstallState.Downloading(version, 0L, policy.sizeBytes ?: -1L)
        job = scope.launch {
            current.value = try {
                InstallState.Ready(version, download(policy))
            } catch (e: CancellationException) {
                throw e
            } catch (e: DamagedDownload) {
                InstallState.Failed(version, null, damaged = true)
            } catch (e: Exception) {
                InstallState.Failed(version, e.toAppError(), damaged = false)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        current.value = InstallState.Idle
    }

    /** Opens Android's installer for a file that [start] downloaded and checked. */
    fun launchInstaller(file: File): InstallLaunch {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                context.startActivity(settings)
                InstallLaunch.NEEDS_PERMISSION
            } catch (e: ActivityNotFoundException) {
                InstallLaunch.NO_INSTALLER
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val install = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(install)
            InstallLaunch.STARTED
        } catch (e: ActivityNotFoundException) {
            InstallLaunch.NO_INSTALLER
        }
    }

    private suspend fun download(policy: UpdatePolicy): File = withContext(Dispatchers.IO) {
        folder.mkdirs()
        folder.listFiles()?.forEach { it.delete() }
        val part = File(folder, "download.part")
        val target = File(folder, "zanime-${policy.latestVersionName}.apk")
        val call = client.newCall(Request.Builder().url(policy.downloadUrl).build())
        // A blocking read can't see that the coroutine was cancelled, so cancel the call itself.
        val hook = currentCoroutineContext()[Job]?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw AppException(httpError(response.code))
                val body = response.body
                val total = body.contentLength().takeIf { it > 0 } ?: policy.sizeBytes ?: -1L
                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                part.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            done += read
                            current.value = InstallState.Downloading(policy.latestVersionCode, done, total)
                        }
                    }
                }
                if (digest.digest().hex() != policy.sha256) {
                    part.delete()
                    throw DamagedDownload()
                }
            }
            if (!part.renameTo(target)) throw IOException("The downloaded update could not be saved")
            target
        } finally {
            hook?.dispose()
        }
    }

    private class DamagedDownload : IOException("The download does not match the release")

    private companion object {
        const val APK_TYPE = "application/vnd.android.package-archive"
        const val BUFFER_BYTES = 64 * 1024
    }
}

fun ByteArray.hex(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }

/**
 * SHA-256 of the certificate that signed the installed Zanime, or null if Android doesn't say.
 * A release states the certificate it was signed with; a different one means Android would
 * refuse to install it over this copy.
 */
@Suppress("DEPRECATION")
fun installedSignerSha256(context: Context): String? = try {
    val packages = context.packageManager
    val certificate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .signingInfo?.apkContentsSigners?.firstOrNull()
    } else {
        packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
    }
    certificate?.let { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() }
} catch (e: Exception) {
    null
}
