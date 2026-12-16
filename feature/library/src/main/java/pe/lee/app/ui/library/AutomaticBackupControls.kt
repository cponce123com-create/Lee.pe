package pe.lee.app.ui.library

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pe.lee.app.data.repository.LocalBackupRepository
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.feature.library.R

internal suspend fun runBackupAction(context: Context, busy: MutableState<Boolean>, action: suspend () -> Int?) {
    if (busy.value) return
    busy.value = true
    try {
        val adjusted = action() ?: return
        val message = if (adjusted == 0) {
            context.getString(R.string.auto_backup_ok)
        } else {
            context.getString(R.string.library_export_backup_adjusted, adjusted)
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Toast.makeText(context, R.string.auto_backup_failed, Toast.LENGTH_LONG).show()
    } finally {
        busy.value = false
    }
}

@Composable
internal fun rememberBackupFolder(context: Context, busy: MutableState<Boolean>, repo: LocalBackupRepository): (String) -> Unit {
    var pending by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val password = pending
        pending = null
        if (uri != null && password != null) {
            scope.launch {
                runBackupAction(context, busy) { AutomaticBackup.enable(context, uri, password, repo) }
            }
        }
    }
    return { password ->
        pending = password
        picker.launch(null)
    }
}

@Composable
internal fun AutomaticBackupControls(context: Context, busy: MutableState<Boolean>, configure: () -> Unit) {
    val scope = rememberCoroutineScope()
    val settings = remember(context) { SettingsRepository(context) }
    val working = busy.value
    val enabled = AutomaticBackup.enabled(settings)
    if (enabled) {
        val date = DateFormat.getDateTimeInstance().format(Date(AutomaticBackup.last(settings)))
        Text(stringResource(R.string.auto_backup_last, date))
    }
    TextButton(
        enabled = !working,
        onClick = {
            if (enabled) {
                scope.launch {
                    runBackupAction(context, busy) {
                        AutomaticBackup.disable(context)
                        Toast.makeText(context, R.string.auto_backup_disabled, Toast.LENGTH_LONG).show()
                        null
                    }
                }
            } else {
                configure()
            }
        },
    ) { Text(stringResource(if (enabled) R.string.auto_backup_disable else R.string.auto_backup_enable)) }
}
