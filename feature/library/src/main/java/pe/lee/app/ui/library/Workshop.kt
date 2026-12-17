@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store
import pe.lee.feature.library.R

internal fun wrapSelection(text: TextFieldValue, marker: String): TextFieldValue {
    val start = text.selection.min
    val end = text.selection.max
    val selected = text.text.substring(start, end)
    return TextFieldValue(
        text.text.replaceRange(start, end, marker + selected + marker),
        TextRange(start + marker.length, end + marker.length),
    )
}

private val emphasis = Regex("""(\*\*|_|`)(.+?)\1""")

internal fun previewReflection(value: String) = buildAnnotatedString {
    var cursor = 0
    for (match in emphasis.findAll(value)) {
        append(value.substring(cursor, match.range.first))
        val style = when (match.groupValues[1]) {
            "**" -> SpanStyle(fontWeight = FontWeight.Bold)
            "_" -> SpanStyle(fontStyle = FontStyle.Italic)
            else -> SpanStyle(fontFamily = FontFamily.Monospace)
        }
        withStyle(style) { append(match.groupValues[2]) }
        cursor = match.range.last + 1
    }
    append(value.substring(cursor))
}

private fun Passage.source() = listOfNotNull(book.title, entry.selectedText, entry.noteText).joinToString("\n")

@Composable
internal fun Workshop(entries: List<Passage>) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.lit_lab)) }
    if (!open) return
    val context = LocalContext.current
    val prefs = remember { SettingsRepository(context) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    val active = entries.find { it.entry.id == selected }
    DiscoveryPanel(R.string.lit_lab, { open = false }) {
        if (active != null) {
            Reflection(active, entries, prefs) { selected = null }
        } else {
            WorkshopList(entries, prefs, query, { query = it }) { selected = it }
        }
    }
}

@Composable
private fun Reflection(active: Passage, entries: List<Passage>, prefs: SettingsRepository, back: () -> Unit) {
    val id = active.entry.id
    var folder by remember(id) { mutableStateOf(prefs.getString(Store.LIBRARY, "shelf.$id").orEmpty()) }
    var body by remember(id) {
        mutableStateOf(TextFieldValue(prefs.getString(Store.LIBRARY, "thought.$id").orEmpty()))
    }
    var links by remember(id) { mutableStateOf(prefs.getStringSet(Store.LIBRARY, "links.$id")) }
    fun edit(value: TextFieldValue) {
        body = value
        prefs.apply(Store.LIBRARY) { putString("thought.$id", value.text) }
    }
    val others = remember(entries, active) { entries.filter { it.book.id != active.book.id } }
    val sources = remember(others, links) { others.filter { it.entry.id in links } }
    val title = stringResource(R.string.lit_review, active.book.title)
    val draft = "# $title\n\n$folder\n\n${body.text}\n\n" + (listOf(active) + sources).joinToString("\n\n") { it.source() }
    LazyColumn {
        item {
            TextButton(onClick = back) { Text(stringResource(R.string.lit_back)) }
            Text(active.source())
            OutlinedTextField(folder, {
                folder = it
                prefs.apply(Store.LIBRARY) { putString("shelf.$id", it) }
            }, label = { Text(stringResource(R.string.lit_folder)) })
            LazyRow {
                items(listOf("**", "_", "`")) { mark -> TextButton(onClick = { edit(wrapSelection(body, mark)) }) { Text(mark) } }
            }
            OutlinedTextField(body, ::edit, label = { Text(stringResource(R.string.lit_text)) })
            Text(title)
            Text(remember(body.text) { previewReflection(body.text) })
            WritingHandoff(draft)
            LazyRow {
                items(listOf("md", "rtf", "pdf")) { format -> ExportDraft(format, draft) }
            }
            Text(stringResource(R.string.lit_link))
        }
        items(others) { other ->
            val key = other.entry.id
            TextButton(onClick = {
                links = if (key in links) links - key else links + key
                prefs.apply(Store.LIBRARY) { putStringSet("links.$id", links) }
            }) { Text((if (key in links) "✓ " else "+ ") + other.source(), maxLines = 4) }
        }
    }
}

@Composable
private fun NotebookDocuments(entries: List<Passage>, prefs: SettingsRepository) {
    var show by remember { mutableStateOf(false) }
    if (entries.isEmpty()) return
    TextButton(onClick = { show = !show }) { Text(stringResource(R.string.lit_notebook, entries.size)) }
    if (show) {
        val content by produceState("", entries) {
            value = withContext(Dispatchers.Default) {
                entries.joinToString("\n\n") { passage ->
                    val id = passage.entry.id
                    val shelf = prefs.getString(Store.LIBRARY, "shelf.$id")
                    val note = prefs.getString(Store.LIBRARY, "thought.$id")
                    listOfNotNull(passage.source(), shelf, note).joinToString("\n")
                }
            }
        }
        if (content.isNotBlank()) {
            LazyRow {
                items(listOf("md", "rtf", "pdf")) { format -> ExportDraft(format, content) }
            }
        }
    }
}

@Composable
private fun WorkshopList(
    entries: List<Passage>,
    prefs: SettingsRepository,
    query: String,
    search: (String) -> Unit,
    select: (String) -> Unit,
) {
    val folders by produceState(emptyMap<String, String>(), entries) {
        value = withContext(Dispatchers.Default) {
            entries.associate { it.entry.id to prefs.getString(Store.LIBRARY, "shelf.${it.entry.id}").orEmpty() }
        }
    }
    val choices = remember(folders) {
        folders.values.flatMap { listOf(it.substringBefore('#').trim()) + topics(it) }.filter { it.isNotEmpty() }.distinct().sorted()
    }
    val visible by produceState(entries, entries, folders, query) {
        value = withContext(Dispatchers.Default) {
            entries.filter { folders[it.entry.id].orEmpty().contains(query, true) || it.source().contains(query, true) }
        }
    }
    Column {
        OutlinedTextField(query, search, label = { Text(stringResource(R.string.lit_find)) })
        LazyRow {
            items(choices) { name ->
                TextButton(onClick = { search(if (query == name) "" else name) }) { Text(name) }
            }
        }
        LazyColumn {
            item { NotebookDocuments(entries, prefs) }
            items(visible, key = { it.entry.id }) { passage ->
                val id = passage.entry.id
                val label = folders[id].orEmpty() + "\n" + passage.source()
                TextButton(onClick = { select(id) }) { Text(label, maxLines = 4) }
            }
        }
    }
}
