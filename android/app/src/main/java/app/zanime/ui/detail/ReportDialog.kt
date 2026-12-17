package app.zanime.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.zanime.BuildConfig
import app.zanime.R
import app.zanime.core.toAppError
import app.zanime.model.Media
import app.zanime.ui.components.ButtonKind
import app.zanime.ui.components.ZButton
import app.zanime.ui.errorMessageRes
import app.zanime.ui.openLink
import app.zanime.ui.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Category codes match the database's allowed values. */
private val categories = listOf(
    "wrong_info" to R.string.report_wrong,
    "age_rating" to R.string.report_rating,
    "copyright" to R.string.report_copyright,
    "other" to R.string.report_other,
)

@Composable
fun ReportDialog(media: Media, vm: DetailViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    if (!vm.canReportHere) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.report_title)) },
            text = { Text(stringResource(R.string.report_unavailable)) },
            confirmButton = {
                ZButton(stringResource(R.string.open_support), {
                    context.openLink("${BuildConfig.SUPPORT_URL}/report")
                    onDismiss()
                })
            },
            dismissButton = { ZButton(stringResource(R.string.close), onDismiss, kind = ButtonKind.Quiet) },
        )
        return
    }

    var category by rememberSaveable { mutableStateOf("wrong_info") }
    var details by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                categories.forEach { (code, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(category == code, role = Role.RadioButton) { category = code },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = category == code, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(1000) },
                    label = { Text(stringResource(R.string.report_details_hint)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            ZButton(stringResource(R.string.report_send), {
                sending = true
                scope.launch {
                    try {
                        vm.report(category, media, details)
                        context.toast(context.getString(R.string.report_sent))
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val reason = context.getString(errorMessageRes(e.toAppError()))
                        context.toast(context.getString(R.string.report_failed, reason))
                        sending = false
                    }
                }
            }, enabled = !sending)
        },
        dismissButton = { ZButton(stringResource(R.string.cancel), onDismiss, kind = ButtonKind.Quiet) },
    )
}
