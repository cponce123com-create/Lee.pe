package pe.lee.app.ui.library

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

private const val TEXT_LINE_SPACING = 1.5f
private val textSizes = listOf(16, 20, 24, 28, 32)
private const val HALF_BLOCK = 1024

internal fun readPlainText(input: InputStream): List<String> {
    val bytes = ByteArray(1024 * 1024 + 1)
    var size = 0
    while (size < bytes.size) {
        val count = input.read(bytes, size, bytes.size - size)
        if (count < 0) break
        require(count > 0)
        size += count
    }
    require(size < bytes.size)
    val text = bytes.decodeToString(0, size, throwOnInvalidSequence = true).removePrefix("\uFEFF")
    require(text.isNotBlank() && '\u0000' !in text)
    return buildList {
        var start = 0
        while (start < text.length) {
            var end = minOf(start + HALF_BLOCK * 2, text.length)
            if (end < text.length) {
                val newline = text.substring(start + HALF_BLOCK, end).lastIndexOf('\n')
                if (newline >= 0) end = start + HALF_BLOCK + newline + 1
                if (text[end - 1].isHighSurrogate()) end--
            }
            add(text.substring(start, end))
            start = end
        }
    }
}

@Composable
internal fun rememberOpenText(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var blocks by remember { mutableStateOf(emptyList<String>()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content") {
            scope.launch {
                try {
                    blocks = withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openInputStream(uri)).use(::readPlainText)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.txt_error, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    if (blocks.isNotEmpty()) {
        var size by remember { mutableIntStateOf(0) }
        Dialog(onDismissRequest = { blocks = emptyList() }) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp)) {
                    TextButton(onClick = { blocks = emptyList() }) { Text(stringResource(R.string.action_close)) }
                    Row {
                        val smaller = stringResource(R.string.txt_smaller)
                        val larger = stringResource(R.string.txt_larger)
                        TextButton(
                            enabled = size > 0,
                            modifier = Modifier.semantics { contentDescription = smaller },
                            onClick = { size-- },
                        ) { Text("A−") }
                        TextButton(
                            enabled = size < textSizes.lastIndex,
                            modifier = Modifier.semantics { contentDescription = larger },
                            onClick = { size++ },
                        ) { Text("A+") }
                    }
                    val font = textSizes[size].sp
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(blocks) { block ->
                            SelectionContainer { Text(block, fontSize = font, lineHeight = font * TEXT_LINE_SPACING) }
                        }
                    }
                }
            }
        }
    }
    return { picker.launch(arrayOf("text/plain")) }
}

internal fun Context.openExternal(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(this, R.string.external_missing, Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, R.string.external_missing, Toast.LENGTH_SHORT).show()
    }
}
