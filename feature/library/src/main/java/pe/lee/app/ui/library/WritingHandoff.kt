package pe.lee.app.ui.library

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.net.URI
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.feature.library.R

private const val WRITING_URL = "writing-editor-url"

internal fun writingAddress(value: String): String? {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
    val secure = uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawAuthority == uri.host
    val plain = uri.rawQuery == null && uri.rawFragment == null && uri.rawPath.orEmpty().matches(Regex("[a-zA-Z0-9/_-]*"))
    return uri.toASCIIString().takeIf { secure && plain }
}

internal fun writingReceiver(value: String): String? = writingAddress(value)?.let { "https://${URI(it).host}/leepe" }

@Composable
internal fun WritingHandoff(payload: String) {
    var open by remember(payload) { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.writing_open)) }
    if (!open) return
    val context = LocalContext.current
    val settings = remember(context) { SettingsRepository(context) }
    var input by remember { mutableStateOf(settings.getString(SettingsRepository.Store.LIBRARY, WRITING_URL).orEmpty()) }
    val address = remember(input) { writingReceiver(input) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.writing_open)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.writing_notice))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    isError = input.isNotBlank() && address == null,
                    label = { Text(stringResource(R.string.writing_address)) },
                )
                if (address != null) Text(address)
                Text(payload)
            }
        },
        confirmButton = {
            TextButton(
                enabled = address != null,
                onClick = {
                    if (address != null) {
                        val clip = ClipData.newPlainText("Lee.pe", payload)
                        clip.description.extras = PersistableBundle().apply {
                            putBoolean("android.content.extra.IS_SENSITIVE", true)
                        }
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        val copied = runCatching { checkNotNull(clipboard).setPrimaryClip(clip) }.isSuccess
                        if (copied) {
                            settings.apply(SettingsRepository.Store.LIBRARY) { putString(WRITING_URL, address) }
                            open = false
                            context.openExternal(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
                        } else {
                            Toast.makeText(context, R.string.writing_failed, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            ) { Text(stringResource(R.string.writing_copy)) }
        },
        dismissButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
