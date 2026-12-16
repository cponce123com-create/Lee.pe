package pe.lee.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pe.lee.core.domain.LocalTextLimits
import pe.lee.core.domain.ReaderAnnotation
import pe.lee.feature.library.R

internal enum class NotebookFilter(val label: Int) {
    ALL(R.string.library_filter_all),
    NOTES(R.string.notebook_notes),
    CITATIONS(R.string.notebook_quotes),
    MARKS(R.string.notebook_marks),
    ;

    fun includes(entry: ReaderAnnotation): Boolean = when (this) {
        ALL -> true
        NOTES -> !entry.noteText.isNullOrBlank()
        CITATIONS -> !entry.selectedText.isNullOrBlank()
        MARKS -> entry.kind == "BOOKMARK"
    }
}

internal fun notebookText(title: String, format: String, entry: ReaderAnnotation): String =
    normalizedLibraryText("$title $format ${entry.selectedText.orEmpty()} ${entry.noteText.orEmpty()}")

private data class Passage(val book: LocalBook, val entry: ReaderAnnotation, val search: String)

private data class NotebookContent(val entries: List<Passage> = emptyList(), val failed: Boolean = false)

@Composable
internal fun ReadingNotebook(
    viewModel: LibraryViewModel,
    books: List<LocalBook>,
    onClose: () -> Unit,
    open: (LocalBook, String) -> Unit,
) {
    val source = remember(viewModel, books) {
        viewModel.observeNotebook().map { entries ->
            withContext(Dispatchers.Default) {
                val byUri = books.associateBy { it.uri.toString() }
                NotebookContent(
                    entries.mapNotNull { entry ->
                        byUri[entry.bookUri]?.takeUnless { it.format == "Audio" }?.let { book ->
                            Passage(book, entry, notebookText(book.title, book.format, entry))
                        }
                    },
                )
            }
        }.catch { emit(NotebookContent(failed = true)) }
    }
    val content by source.collectAsStateWithLifecycle(initialValue = null)
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(NotebookFilter.ALL) }
    var results by remember { mutableStateOf<List<Passage>?>(null) }
    LaunchedEffect(content, query, filter) {
        val entries = content?.entries ?: return@LaunchedEffect
        results = withContext(Dispatchers.Default) {
            val words = normalizedLibraryText(query)
            entries.filter { filter.includes(it.entry) && matchesNormalizedLibraryQuery(it.search, words) }
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.notebook_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.notebook_search)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(NotebookFilter.entries) { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = { Text(stringResource(option.label)) },
                        )
                    }
                }
                NotebookResults(results, content?.failed == true, open)
            }
        }
    }
}

@Composable
private fun NotebookResults(results: List<Passage>?, failed: Boolean, open: (LocalBook, String) -> Unit) {
    when {
        failed -> Text(stringResource(R.string.library_annotations_read_failed))
        results == null -> CircularProgressIndicator()
        results.isEmpty() -> Text(stringResource(R.string.notebook_empty))
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(results, key = { it.entry.id }) { passage ->
                val entry = passage.entry
                val book = passage.book
                Card(Modifier.fillMaxWidth().clickable(enabled = entry.locatorJson.length in 1..LocalTextLimits.LOCATOR_JSON) {
                    open(book, entry.locatorJson)
                }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        entry.selectedText?.takeIf { it.isNotBlank() }?.let {
                            Text("«$it»", maxLines = 6, overflow = TextOverflow.Ellipsis)
                        }
                        entry.noteText?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
                        }
                        Text(stringResource(R.string.notebook_open, book.format), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
