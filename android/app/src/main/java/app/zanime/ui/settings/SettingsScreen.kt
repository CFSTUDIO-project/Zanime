package app.zanime.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zanime.BuildConfig
import app.zanime.R
import app.zanime.core.AppError
import app.zanime.core.toAppError
import app.zanime.data.Bucket
import app.zanime.data.SyncState
import app.zanime.data.UpdateCheck
import app.zanime.data.UpdatePolicy
import app.zanime.model.TitlePref
import app.zanime.ui.LocalGraph
import app.zanime.ui.LocalSettings
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.SectionTitle
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.components.ZChip
import app.zanime.ui.dateTime
import app.zanime.ui.errorMessage
import app.zanime.ui.errorMessageRes
import app.zanime.ui.history.ClearHistoryDialog
import app.zanime.ui.nav.ZNav
import app.zanime.ui.theme.ZColors
import app.zanime.ui.toast
import app.zanime.ui.update.UpdatePanel
import app.zanime.ui.web.clearWebData
import coil3.SingletonImageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Confirm { NONE, SIGN_OUT, ANTI_18_OFF, CLEAR_HISTORY }

private sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object Current : UpdateStatus
    data object NoRelease : UpdateStatus
    data class Available(val policy: UpdatePolicy) : UpdateStatus
    data class Failed(val error: AppError) : UpdateStatus
}

@Composable
fun SettingsScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings = LocalSettings.current
    val scope = rememberCoroutineScope()
    val session by graph.auth.session.collectAsStateWithLifecycle()
    val sync by graph.sync.status.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(Confirm.NONE) }
    var update by remember { mutableStateOf<UpdateStatus>(UpdateStatus.Idle) }

    fun checkForUpdates() {
        update = UpdateStatus.Checking
        scope.launch {
            update = when (val result = graph.updates.check()) {
                is UpdateCheck.Found ->
                    if (result.policy.offersUpdate(BuildConfig.VERSION_CODE)) {
                        UpdateStatus.Available(result.policy)
                    } else {
                        UpdateStatus.Current
                    }
                UpdateCheck.NoRelease -> UpdateStatus.NoRelease
                is UpdateCheck.Failed -> UpdateStatus.Failed(result.error)
            }
        }
    }

    fun signOutOthers() {
        scope.launch {
            try {
                graph.auth.signOutOtherDevices()
                context.toast(context.getString(R.string.sign_out_others_done))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                context.toast(context.getString(errorMessageRes(e.toAppError())))
            }
        }
    }

    fun clearImageCache() {
        scope.launch {
            val loader = SingletonImageLoader.get(context)
            loader.memoryCache?.clear()
            withContext(Dispatchers.IO) { loader.diskCache?.clear() }
            context.toast(context.getString(R.string.cache_cleared))
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.settings_title))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SectionTitle(stringResource(R.string.section_account))
            Group {
                val account = session?.account
                if (account != null) {
                    Info(stringResource(R.string.signed_in_google), account.email)
                    Action(stringResource(R.string.sign_out_others), R.drawable.ic_shield, onClick = ::signOutOthers)
                    Action(stringResource(R.string.sign_out), R.drawable.ic_logout) { confirm = Confirm.SIGN_OUT }
                } else {
                    Info(stringResource(R.string.account_local), null)
                }
            }

            SectionTitle(stringResource(R.string.section_safety))
            Group {
                Toggle(
                    stringResource(R.string.anti18),
                    stringResource(R.string.anti18_body),
                    settings.anti18,
                ) { on ->
                    if (on) graph.settings.update { it.copy(anti18 = true) } else confirm = Confirm.ANTI_18_OFF
                }
            }

            SectionTitle(stringResource(R.string.section_display))
            Group {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(stringResource(R.string.title_language), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            TitlePref.ROMAJI to R.string.title_romaji,
                            TitlePref.ENGLISH to R.string.title_english,
                            TitlePref.NATIVE to R.string.title_native,
                        ).forEach { (pref, label) ->
                            ZChip(stringResource(label), settings.titlePref == pref, {
                                graph.settings.update { it.copy(titlePref = pref) }
                            })
                        }
                    }
                }
                Toggle(stringResource(R.string.reduce_motion), null, settings.reduceMotion) { on ->
                    graph.settings.update { it.copy(reduceMotion = on) }
                }
                Toggle(stringResource(R.string.show_intro), null, settings.showIntro) { on ->
                    graph.settings.update { it.copy(showIntro = on) }
                }
            }

            SectionTitle(stringResource(R.string.section_data))
            Group {
                if (session != null) {
                    Action(stringResource(R.string.sync_now), R.drawable.ic_refresh, detail = syncLabel(sync)) {
                        scope.launch { graph.sync.sync() }
                    }
                }
                Action(stringResource(R.string.clear_searches), R.drawable.ic_search) {
                    graph.settings.update { it.copy(recentSearches = emptyList()) }
                    context.toast(context.getString(R.string.searches_cleared))
                }
                Action(stringResource(R.string.clear_history), R.drawable.ic_history) { confirm = Confirm.CLEAR_HISTORY }
                Action(stringResource(R.string.clear_cache), R.drawable.ic_trash, onClick = ::clearImageCache)
                Action(stringResource(R.string.clear_web), R.drawable.ic_globe, detail = stringResource(R.string.clear_web_body)) {
                    clearWebData(context)
                    context.toast(context.getString(R.string.web_cleared))
                }
            }

            SectionTitle(stringResource(R.string.section_about))
            Group {
                Info(stringResource(R.string.version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), null)
                val updateDetail = when (val status = update) {
                    UpdateStatus.Idle -> null
                    UpdateStatus.Checking -> stringResource(R.string.loading)
                    UpdateStatus.Current -> stringResource(R.string.up_to_date)
                    UpdateStatus.NoRelease -> stringResource(R.string.update_none_yet)
                    is UpdateStatus.Available -> stringResource(R.string.update_available, status.policy.latestVersionName)
                    is UpdateStatus.Failed -> stringResource(R.string.update_check_failed)
                }
                Action(stringResource(R.string.check_updates), R.drawable.ic_refresh, detail = updateDetail) {
                    if (update != UpdateStatus.Checking) checkForUpdates()
                }
                (update as? UpdateStatus.Available)?.let { available ->
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { UpdatePanel(available.policy) }
                }
                Link(stringResource(R.string.support), "${BuildConfig.SUPPORT_URL}/", nav)
                Link(stringResource(R.string.privacy_policy), "${BuildConfig.SUPPORT_URL}/privacy", nav)
                Link(stringResource(R.string.terms), "${BuildConfig.SUPPORT_URL}/terms", nav)
                Link(stringResource(R.string.guidelines), "${BuildConfig.SUPPORT_URL}/guidelines", nav)
                Info(stringResource(R.string.content_sources), stringResource(R.string.sources_body))
            }
        }
    }

    when (confirm) {
        Confirm.NONE -> {}
        Confirm.SIGN_OUT -> Question(
            stringResource(R.string.sign_out_confirm_title),
            stringResource(R.string.sign_out_confirm_body),
            stringResource(R.string.sign_out),
            onConfirm = { graph.scope.launch { graph.auth.signOut() } },
            onDismiss = { confirm = Confirm.NONE },
        )
        Confirm.ANTI_18_OFF -> Question(
            stringResource(R.string.anti18_off_title),
            stringResource(R.string.anti18_off_body),
            stringResource(R.string.turn_off),
            onConfirm = { graph.settings.update { it.copy(anti18 = false) } },
            onDismiss = { confirm = Confirm.NONE },
        )
        Confirm.CLEAR_HISTORY -> ClearHistoryDialog(
            onConfirm = { graph.library.clear(Bucket.HISTORY) },
            onDismiss = { confirm = Confirm.NONE },
        )
    }
}

@Composable
private fun syncLabel(state: SyncState): String = when (state) {
    SyncState.Idle -> stringResource(R.string.sync_idle)
    SyncState.Running -> stringResource(R.string.sync_running)
    is SyncState.Done -> stringResource(R.string.sync_done, dateTime(state.at))
    is SyncState.Failed -> stringResource(R.string.sync_failed, errorMessage(state.error))
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(MaterialTheme.shapes.medium).background(ZColors.Panel),
        content = content,
    )
}

@Composable
private fun Info(title: String, detail: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
    }
}

@Composable
private fun Action(title: String, icon: Int, detail: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = ZColors.Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
        }
    }
}

/** Opens a page inside Zanime's own browser window. */
@Composable
private fun Link(title: String, url: String, nav: ZNav) {
    Action(title, R.drawable.ic_globe) { nav.web(url, title) }
}

@Composable
private fun Toggle(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Question(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            ZButton(confirm, {
                onConfirm()
                onDismiss()
            })
        },
        dismissButton = { ZButton(stringResource(R.string.cancel), onDismiss, kind = ButtonKind.Quiet) },
    )
}
