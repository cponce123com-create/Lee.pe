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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

private val spacings = listOf(1.5f, 1.8f, 2f)
private val faces = listOf(FontFamily.Default, FontFamily.Serif, FontFamily.Monospace)
private val paper = Color(0xFFFFF1D4)
private val ink = Color(0xFF342516)
private val textSizes = listOf(16, 20, 24, 28, 32)
private const val HALF_BLOCK = 1024

internal const val MAX_PREVIEW_BYTES = 1024 * 1024

internal fun previewBytes(input: InputStream): ByteArray {
    val bytes = ByteArray(MAX_PREVIEW_BYTES + 1)
    var size = 0
    while (size < bytes.size) {
        val count = input.read(bytes, size, bytes.size - size)
        if (count < 0) break
        require(count > 0)
        size += count
    }
    require(size < bytes.size)
    return bytes.copyOf(size)
}

internal fun readPlainText(input: InputStream): List<String> = textBlocks(previewBytes(input).decodeToString(throwOnInvalidSequence = true))

private fun textBlocks(raw: String): List<String> {
    val text = raw.removePrefix("\uFEFF")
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
private fun textPicker(onRead: (List<String>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content") {
            scope.launch {
                try {
                    val loaded = withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openInputStream(uri)).use(::readPreview)
                    }
                    onRead(loaded)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.txt_error, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    return { picker.launch(arrayOf("*/*")) }
}

internal fun paragraphs(blocks: List<String>): List<String> =
    blocks.joinToString("").lineSequence().map(String::trim).filter(String::isNotEmpty).toList()

@Composable
internal fun rememberOpenText(): () -> Unit {
    var blocks by remember { mutableStateOf(emptyList<String>()) }
    var second by remember { mutableStateOf(emptyList<String>()) }
    var offset by remember { mutableIntStateOf(0) }
    val open = textPicker {
        blocks = it
        second = emptyList()
    }
    val compare = textPicker {
        second = paragraphs(it)
        offset = 0
    }
    if (blocks.isNotEmpty()) {
        var size by remember { mutableIntStateOf(0) }
        var face by remember { mutableIntStateOf(0) }
        var spacing by remember { mutableIntStateOf(0) }
        var sepia by remember { mutableStateOf(false) }
        var focus by remember { mutableStateOf(false) }
        if (focus) FocusReader(blocks) { focus = false }
        Dialog(onDismissRequest = { blocks = emptyList() }) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (sepia) paper else MaterialTheme.colorScheme.surface,
                contentColor = if (sepia) ink else MaterialTheme.colorScheme.onSurface,
            ) {
                Column(Modifier.padding(16.dp)) {
                    TextButton(onClick = { blocks = emptyList() }) { Text(stringResource(R.string.action_close)) }
                    LazyRow {
                        item { TextButton(onClick = { focus = true }) { Text(stringResource(R.string.focus_open)) } }
                        item {
                            TextButton(onClick = { if (second.isEmpty()) compare() else second = emptyList() }) {
                                Text(stringResource(if (second.isEmpty()) R.string.parallel_open else R.string.parallel_stop))
                            }
                        }
                        item { SizeButtons(size) { size = it } }
                        item {
                            TextButton(onClick = { face = (face + 1) % faces.size }) {
                                Text(stringResource(R.string.preview_face), fontFamily = faces[face])
                            }
                        }
                        item {
                            TextButton(onClick = { spacing = (spacing + 1) % spacings.size }) {
                                Text("↕ ${spacings[spacing]}")
                            }
                        }
                        item {
                            TextButton(onClick = { sepia = !sepia }) {
                                Text(stringResource(if (sepia) R.string.preview_auto else R.string.preview_sepia))
                            }
                        }
                    }
                    val first = remember(blocks, second) { if (second.isEmpty()) blocks else paragraphs(blocks) }
                    if (second.isNotEmpty()) {
                        Row {
                            TextButton(onClick = { offset-- }, enabled = offset > -first.lastIndex) { Text("−") }
                            Text(stringResource(R.string.parallel_shift, offset))
                            TextButton(onClick = { offset++ }, enabled = offset < second.lastIndex) { Text("+") }
                        }
                    }
                    val font = textSizes[size].sp
                    LazyColumn(Modifier.fillMaxWidth()) {
                        val start = minOf(0, -offset).takeIf { second.isNotEmpty() } ?: 0
                        val end = if (second.isEmpty()) first.size else maxOf(first.size, second.size - offset)
                        items(end - start) { index ->
                            Row(Modifier.fillMaxWidth()) {
                                val left = first.getOrNull(index + start).orEmpty()
                                val right = second.getOrNull(index + start + offset).orEmpty()
                                for (text in if (second.isEmpty()) listOf(left) else listOf(left, right)) {
                                    SelectionContainer(Modifier.weight(1f).padding(4.dp)) {
                                        Text(
                                            text,
                                            fontSize = font,
                                            fontFamily = faces[face],
                                            lineHeight = font * spacings[spacing],
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    return open
}

@Composable
private fun SizeButtons(size: Int, update: (Int) -> Unit) {
    Row {
        val smaller = stringResource(R.string.txt_smaller)
        val larger = stringResource(R.string.txt_larger)
        TextButton(
            enabled = size > 0,
            modifier = Modifier.semantics { contentDescription = smaller },
            onClick = { update(size - 1) },
        ) { Text("A−") }
        TextButton(
            enabled = size < textSizes.lastIndex,
            modifier = Modifier.semantics { contentDescription = larger },
            onClick = { update(size + 1) },
        ) { Text("A+") }
    }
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

private fun readPreview(input: InputStream): List<String> {
    val bytes = previewBytes(input)
    val text = if (isPalm(bytes)) {
        android.text.Html.fromHtml(palmText(bytes), android.text.Html.FROM_HTML_MODE_COMPACT).toString()
    } else {
        val raw = bytes.decodeToString(throwOnInvalidSequence = true)
        if ("<FictionBook" in raw) fictionText(raw) else raw
    }
    return textBlocks(text)
}
