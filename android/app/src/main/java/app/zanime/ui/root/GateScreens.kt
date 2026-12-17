package app.zanime.ui.root

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.BuildConfig
import app.zanime.R
import app.zanime.core.AppError
import app.zanime.data.AccountStatus
import app.zanime.data.UpdatePolicy
import app.zanime.ui.LocalGraph
import app.zanime.ui.components.BrokenMark
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ZButton
import app.zanime.ui.dateTime
import app.zanime.ui.errorMessage
import app.zanime.ui.openLink
import app.zanime.ui.theme.ZColors
import java.time.OffsetDateTime

/** A centred column that stays readable on small screens and tablets. */
@Composable
private fun GateColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(ZColors.Ink).systemBarsPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).widthIn(max = 440.dp).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
    }
}

@Composable
private fun SupportLinks() {
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ZButton(
            stringResource(R.string.privacy_policy),
            { context.openLink("${BuildConfig.SUPPORT_URL}/privacy") },
            kind = ButtonKind.Quiet,
        )
        ZButton(
            stringResource(R.string.terms),
            { context.openLink("${BuildConfig.SUPPORT_URL}/terms") },
            kind = ButtonKind.Quiet,
        )
    }
}

@Composable
fun SignInScreen(state: BootState.SignIn, signInUrl: () -> String) {
    val context = LocalContext.current
    var opened by rememberSaveable { mutableStateOf(false) }
    GateColumn {
        Image(painterResource(R.drawable.brand_lockup), contentDescription = "Zanime", modifier = Modifier.height(52.dp))
        Spacer(Modifier.height(40.dp))
        Text(stringResource(R.string.signin_title), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.signin_body),
            style = MaterialTheme.typography.bodyLarge,
            color = ZColors.Muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        ZButton(
            stringResource(if (state.busy) R.string.loading else R.string.signin_google),
            onClick = {
                val url = signInUrl()
                try {
                    CustomTabsIntent.Builder().build().launchUrl(context, url.toUri())
                } catch (e: ActivityNotFoundException) {
                    context.openLink(url)
                }
                opened = true
            },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        val note = when {
            state.problem != null -> stringResource(R.string.signin_failed, state.problem)
            opened -> stringResource(R.string.signin_waiting)
            else -> stringResource(R.string.signin_private)
        }
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = if (state.problem != null) ZColors.Error else ZColors.Muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        SupportLinks()
    }
}

@Composable
fun NetworkErrorScreen(error: AppError, onRetry: () -> Unit) {
    val context = LocalContext.current
    val graph = LocalGraph.current
    val connected by graph.connectivity.changes.collectAsStateWithLifecycle(initialValue = graph.connectivity.isConnected())
    val network = error == AppError.Offline || error == AppError.Timeout
    GateColumn {
        BrokenMark()
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(if (network) R.string.network_error_title else R.string.server_error_title),
            style = MaterialTheme.typography.displayMedium,
            textAlign = TextAlign.Center,
        )
        if (network) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.network_error_subtitle),
                style = MaterialTheme.typography.titleMedium,
                color = ZColors.Tittle,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(errorMessage(error), style = MaterialTheme.typography.bodyMedium, color = ZColors.Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (connected) ZColors.Success else ZColors.Error))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (connected) R.string.status_connected else R.string.status_disconnected),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Spacer(Modifier.height(28.dp))
        ZButton(stringResource(R.string.retry), onRetry, icon = R.drawable.ic_refresh, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        ZButton(
            stringResource(R.string.check_connection),
            onClick = {
                val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                } else {
                    Settings.ACTION_WIRELESS_SETTINGS
                }
                try {
                    context.startActivity(Intent(action))
                } catch (e: ActivityNotFoundException) {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            },
            icon = R.drawable.ic_settings,
            kind = ButtonKind.Secondary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.error_code, error.code), style = MaterialTheme.typography.labelSmall, color = ZColors.Faint)
    }
}

@Composable
fun RestrictedScreen(status: AccountStatus, onSignOut: () -> Unit) {
    val context = LocalContext.current
    val until = remember(status.until) {
        status.until?.let { runCatching { dateTime(OffsetDateTime.parse(it).toInstant().toEpochMilli()) }.getOrDefault(it) }
    }
    GateColumn {
        BrokenMark(Modifier.size(120.dp))
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.restricted_title), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            if (status.permanent || until == null) {
                stringResource(R.string.restricted_perm)
            } else {
                stringResource(R.string.restricted_temp, until)
            },
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        status.reason?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.restricted_reason, it),
                style = MaterialTheme.typography.bodyMedium,
                color = ZColors.Muted,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(28.dp))
        ZButton(
            stringResource(R.string.restricted_appeal),
            { context.openLink("${BuildConfig.SUPPORT_URL}/appeal") },
            icon = R.drawable.ic_external,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        ZButton(stringResource(R.string.sign_out), onSignOut, kind = ButtonKind.Secondary, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun UpdateRequiredScreen(policy: UpdatePolicy) {
    val context = LocalContext.current
    GateColumn {
        Image(painterResource(R.drawable.brand_mark), contentDescription = "Zanime", modifier = Modifier.size(96.dp))
        Spacer(Modifier.height(28.dp))
        Text(stringResource(R.string.update_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.update_installed, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.bodyMedium,
            color = ZColors.Muted,
        )
        Text(
            stringResource(R.string.update_required, policy.minVersionCode),
            style = MaterialTheme.typography.bodyMedium,
            color = ZColors.Muted,
        )
        Spacer(Modifier.height(28.dp))
        ZButton(
            stringResource(R.string.update_now),
            { context.openLink(policy.downloadUrl) },
            icon = R.drawable.ic_external,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
