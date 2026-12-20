package app.zanime.ui.update

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.BuildConfig
import app.zanime.R
import app.zanime.core.AppError
import app.zanime.data.InstallLaunch
import app.zanime.data.InstallState
import app.zanime.data.UpdatePolicy
import app.zanime.data.installedSignerSha256
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.shimmer
import app.zanime.ui.errorMessage
import app.zanime.ui.openLink
import app.zanime.ui.theme.ZColors

/** A newer build is out. Asked once per build; "Later" is remembered. */
@Composable
fun UpdateDialog(policy: UpdatePolicy, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(R.string.update_ready_title)) },
        text = { UpdatePanel(policy) },
        confirmButton = {},
        dismissButton = { ZButton(stringResource(R.string.update_later), onLater, kind = ButtonKind.Quiet) },
    )
}

/** What changed in the build that is installed now. Shown once per build, the first time it opens. */
@Composable
fun WhatsNewDialog(note: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.whats_new_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    style = MaterialTheme.typography.labelMedium,
                    color = ZColors.Muted,
                )
                Text(note, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { ZButton(stringResource(R.string.whats_new_close), onClose) },
    )
}

/**
 * Everything about installing one build: what changed, the download with real progress, the
 * install step, and what to do when something goes wrong. Used by the pop-up, Settings and the
 * "update required" screen, so all three behave the same.
 */
@Composable
fun UpdatePanel(policy: UpdatePolicy, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val raw by graph.installer.state.collectAsStateWithLifecycle()
    val state = raw.forVersion(policy.latestVersionCode)
    // Android refuses to install over an app that was signed with another key.
    val signedDifferently = remember(policy) {
        val installed = installedSignerSha256(context)
        policy.signerSha256 != null && installed != null && installed != policy.signerSha256
    }
    var needsPermission by remember(policy) { mutableStateOf(false) }
    var noInstaller by remember(policy) { mutableStateOf(false) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.update_versions, policy.latestVersionName, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium,
            color = ZColors.Muted,
        )
        if (policy.notes.isNotEmpty()) {
            Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                Text(policy.notes, style = MaterialTheme.typography.bodyMedium)
            }
        }

        when {
            signedDifferently -> {
                Text(stringResource(R.string.update_other_key), style = MaterialTheme.typography.bodyMedium)
                ZButton(
                    stringResource(R.string.update_open_release),
                    { context.openLink("${UpdatePolicy.RELEASES}/latest") },
                    icon = R.drawable.ic_external,
                    kind = ButtonKind.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state is InstallState.Downloading -> {
                SlantProgress(state.fraction)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val percent = state.fraction?.let { (it * 100).toInt() }
                    val label = when {
                        percent != null && state.total > 0 -> stringResource(
                            R.string.update_downloading_size,
                            percent,
                            Formatter.formatShortFileSize(context, state.done),
                            Formatter.formatShortFileSize(context, state.total),
                        )
                        else -> stringResource(R.string.update_downloading)
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZColors.Muted,
                        modifier = Modifier.weight(1f),
                    )
                    ZButton(stringResource(R.string.cancel), { graph.installer.cancel() }, kind = ButtonKind.Quiet)
                }
            }

            state is InstallState.Ready -> {
                Text(
                    stringResource(R.string.update_downloaded),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZColors.Muted,
                )
                if (needsPermission) {
                    Text(stringResource(R.string.update_allow_installs), style = MaterialTheme.typography.bodySmall, color = ZColors.Tittle)
                }
                if (noInstaller) {
                    Text(stringResource(R.string.update_no_installer), style = MaterialTheme.typography.bodySmall, color = ZColors.Error)
                }
                ZButton(
                    stringResource(R.string.update_install),
                    {
                        when (graph.installer.launchInstaller(state.file)) {
                            InstallLaunch.STARTED -> {
                                needsPermission = false
                                noInstaller = false
                            }
                            InstallLaunch.NEEDS_PERMISSION -> needsPermission = true
                            InstallLaunch.NO_INSTALLER -> noInstaller = true
                        }
                    },
                    icon = R.drawable.ic_download,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            state is InstallState.Failed -> {
                Text(
                    if (state.damaged) stringResource(R.string.update_damaged) else errorMessage(state.error ?: AppError.Unexpected(null)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZColors.Error,
                )
                ZButton(
                    stringResource(R.string.retry),
                    { graph.installer.start(policy) },
                    icon = R.drawable.ic_refresh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            else -> {
                policy.sizeBytes?.let {
                    Text(
                        stringResource(R.string.update_size, Formatter.formatShortFileSize(context, it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = ZColors.Muted,
                    )
                }
                ZButton(
                    stringResource(R.string.update_now),
                    { graph.installer.start(policy) },
                    icon = R.drawable.ic_download,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A download that belongs to another build is not this panel's business. */
private fun InstallState.forVersion(code: Int): InstallState = when (this) {
    InstallState.Idle -> this
    is InstallState.Downloading -> if (version == code) this else InstallState.Idle
    is InstallState.Ready -> if (version == code) this else InstallState.Idle
    is InstallState.Failed -> if (version == code) this else InstallState.Idle
}

/** A violet bar cut at the same slant as the Z mark. Without a known size it shimmers instead. */
@Composable
private fun SlantProgress(fraction: Float?, modifier: Modifier = Modifier) {
    if (fraction == null) {
        Box(modifier.fillMaxWidth().height(6.dp).shimmer())
        return
    }
    val still = LocalSettings.current.reduceMotion
    val shown by animateFloatAsState(fraction, if (still) snap() else tween(200), label = "updateProgress")
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        drawRect(ZColors.Panel2)
        val width = size.width * shown
        if (width <= 0f) return@Canvas
        val slant = 5.dp.toPx()
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(minOf(width + slant, size.width), 0f)
            lineTo(width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path, ZColors.Violet)
    }
}
