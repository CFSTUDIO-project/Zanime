package app.zanime.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.zanime.R
import app.zanime.core.toAppError
import app.zanime.data.CloudProfile
import app.zanime.data.HandleTakenException
import app.zanime.data.LocalProfile
import app.zanime.ui.LocalGraph
import app.zanime.ui.components.TopBar
import app.zanime.ui.components.ZButton
import app.zanime.ui.errorMessageRes
import app.zanime.ui.nav.ZNav
import app.zanime.ui.theme.ZColors
import app.zanime.ui.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val handlePattern = Regex("[a-z0-9_]{3,20}")

@Composable
fun EditProfileScreen(nav: ZNav) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val start = remember { graph.settings.profile.value }
    val accountName = graph.auth.session.value?.account?.name.orEmpty()

    var name by rememberSaveable { mutableStateOf(start.name.ifBlank { accountName }.take(40)) }
    var handle by rememberSaveable { mutableStateOf(start.handle) }
    var bio by rememberSaveable { mutableStateOf(start.bio) }
    var taken by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val handleOk = handle.isEmpty() || handlePattern.matches(handle)

    fun save() {
        val profile = LocalProfile(name.trim(), handle, bio.trim())
        val userId = graph.auth.session.value?.account?.userId
        saving = true
        scope.launch {
            try {
                if (userId != null) {
                    graph.cloud.saveProfile(userId, CloudProfile(profile.name, profile.handle, profile.bio))
                }
                graph.settings.saveProfile(profile)
                context.toast(context.getString(R.string.profile_saved))
                nav.back()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HandleTakenException) {
                taken = true
                saving = false
            } catch (e: Exception) {
                val reason = context.getString(errorMessageRes(e.toAppError()))
                context.toast(context.getString(R.string.profile_save_failed, reason))
                saving = false
            }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        TopBar(stringResource(R.string.edit_profile), nav::back)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.display_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = handle,
                onValueChange = { text ->
                    handle = text.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20)
                    taken = false
                },
                label = { Text(stringResource(R.string.username)) },
                prefix = { Text("@") },
                singleLine = true,
                isError = !handleOk || taken,
                supportingText = {
                    Text(
                        stringResource(
                            when {
                                taken -> R.string.username_taken
                                !handleOk -> R.string.username_invalid
                                else -> R.string.username_help
                            },
                        ),
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(300) },
                label = { Text(stringResource(R.string.bio)) },
                minLines = 3,
                supportingText = { Text("${bio.length} / 300") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            if (!graph.auth.configured) {
                Text(stringResource(R.string.profile_local_note), style = MaterialTheme.typography.bodySmall, color = ZColors.Muted)
            }
            ZButton(
                stringResource(R.string.save),
                ::save,
                enabled = !saving && handleOk && !taken,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
