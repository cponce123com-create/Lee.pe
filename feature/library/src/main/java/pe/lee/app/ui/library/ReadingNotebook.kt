package pe.lee.app.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

private data class NotebookContent(val entries: List<Passage> = emptyList(), val failed: Boolean = false)

@Composable
internal fun ReadingNotebook(viewModel: LibraryViewModel, books: List<LocalBook>, query: String, open: (LocalBook, String) -> Unit) {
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
    var filter by rememberSaveable { mutableStateOf(NotebookFilter.ALL) }
    var results by remember { mutableStateOf<List<Passage>?>(null) }
    var tools by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(content, query, filter) {
        val entries = content?.entries ?: return@LaunchedEffect
        results = withContext(Dispatchers.Default) {
            findPassages(entries, query, filter, Passage::entry, Passage::search).sortedByDescending { it.entry.updatedAt }
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.notebook_title), fontSize = 30.sp, fontFamily = FontFamily.Serif)
        NotebookTabs(filter) { filter = it }
        HorizontalDivider()
        Box(Modifier.weight(1f)) {
            when {
                content?.failed == true -> Text(stringResource(R.string.library_annotations_read_failed))
                results == null -> CircularProgressIndicator()
                results.orEmpty().isEmpty() -> {
                    val message = if (content?.entries.isNullOrEmpty()) R.string.edition_first_note else R.string.notebook_empty
                    Text(stringResource(message), Modifier.padding(vertical = 16.dp))
                }
                else -> NotebookResults(results.orEmpty(), open)
            }
        }
        HorizontalDivider()
        TextButton(onClick = { tools = !tools }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.School, null)
            Text(stringResource(R.string.edition_tools), Modifier.weight(1f).padding(start = 10.dp))
            Text(if (tools) "⌄" else "›", fontSize = 22.sp)
        }
        if (tools) {
            DailyLink(results.orEmpty(), open)
            StudyTools(results.orEmpty())
            ExtraFilters(filter) { filter = it }
        }
    }
}

@Composable
private fun NotebookTabs(filter: NotebookFilter, select: (NotebookFilter) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(NotebookFilter.ALL, NotebookFilter.NOTES, NotebookFilter.CITATIONS).forEach { option ->
            val label = if (option == NotebookFilter.ALL) R.string.edition_all else option.label
            val active = filter == option
            val colors = MaterialTheme.colorScheme
            Surface(
                onClick = { select(option) },
                modifier = Modifier.weight(1f).semantics { selected = active },
                color = if (active) colors.primary else colors.surface,
                border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(stringResource(label), Modifier.padding(vertical = 10.dp), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ExtraFilters(filter: NotebookFilter, select: (NotebookFilter) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf(NotebookFilter.UNDERLINES, NotebookFilter.VOCABULARY, NotebookFilter.MARKS)) { option ->
            FilterChip(selected = filter == option, onClick = { select(option) }, label = { Text(stringResource(option.label)) })
        }
    }
}

@Composable
private fun NotebookResults(results: List<Passage>, open: (LocalBook, String) -> Unit) {
    val groups = remember(results) { results.groupBy { it.book.id } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { EditionLabel(R.string.edition_group) }
        groups.forEach { (id, passages) ->
            item(key = "book:$id") { NotebookBook(passages.first().book, passages) }
            items(passages, key = { "entry:${it.entry.id}" }) { passage ->
                TimelineEntry(passage) { open(passage.book, passage.entry.locatorJson) }
            }
        }
    }
}

@Composable
private fun DailyLink(entries: List<Passage>, open: (LocalBook, String) -> Unit) {
    val day = LocalDate.now().toEpochDay()
    val passage = remember(entries, day) { dailyPassage(entries, day, Passage::entry) } ?: return
    if (passage.entry.hasPassage()) {
        TextButton(onClick = { open(passage.book, passage.entry.locatorJson) }) {
            Text(stringResource(R.string.notebook_daily))
        }
    }
}
