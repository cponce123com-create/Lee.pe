@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

internal enum class StudyView(val label: Int) {
    SOURCES(R.string.discover_sources),
    OUTLINE(R.string.discover_outline),
    QUESTIONS(R.string.discover_questions),
    MISSING(R.string.discover_missing),
    TERMS(R.string.discover_terms),
    CROSS(R.string.discover_cross),
    TIMELINE(R.string.discover_timeline),
    CONTRAST(R.string.discover_contrast),
}

internal data class StudyRow(val id: String, val title: String, val quote: String, val note: String, val date: Long) {
    fun excerpt() = listOf(title, quote, note).filter { it.isNotBlank() }.joinToString("\n")
}

private val termPattern = Regex("""[\p{L}]{5,}""")

private fun frequent(rows: List<StudyRow>): List<String> = rows.asSequence()
    .flatMap { termPattern.findAll(it.quote + " " + it.note) }
    .groupingBy { it.value.lowercase() }.eachCount().entries
    .filter { it.value > 1 }.sortedByDescending { it.value }.take(30)
    .map { "${it.key} × ${it.value}" }

private fun commonTopics(rows: List<StudyRow>): List<String> = rows.flatMap { row ->
    topics(row.note).map { it to row }
}.groupBy({ it.first }, { it.second }).mapNotNull { (tag, matches) ->
    val sources = matches.distinctBy { it.id }
    if (sources.size > 1) tag + "\n" + sources.joinToString("\n") { it.title } else null
}

internal fun studyReport(rows: List<StudyRow>, view: StudyView): List<String> = when (view) {
    StudyView.SOURCES -> rows.groupBy { it.id }.values.map { "${it.first().title} × ${it.size}" }
    StudyView.OUTLINE -> rows.groupBy { it.id }.values.flatMap { group ->
        listOf(group.first().title) + group.map { "• " + it.note.ifBlank { it.quote }.take(240) }
    }
    StudyView.QUESTIONS -> rows.filter { '?' in it.note || '¿' in it.note }.map { it.excerpt() }
    StudyView.MISSING -> rows.filter { it.quote.isNotBlank() && it.note.isBlank() }.map { it.excerpt() }
    StudyView.TERMS -> frequent(rows)
    StudyView.CROSS -> commonTopics(rows)
    StudyView.TIMELINE -> rows.sortedBy { it.date }.map { readingDayKey(it.date) + "\n" + it.excerpt() }
    StudyView.CONTRAST -> rows.filter { it.quote.isNotBlank() }.distinctBy { it.id }.take(2)
        .takeIf { it.size == 2 }.orEmpty().map { it.excerpt() }
}

@Composable
internal fun StudyDesk(entries: List<Passage>, close: () -> Unit) {
    var view by rememberSaveable { mutableStateOf(StudyView.SOURCES) }
    val report by produceState(emptyList<String>(), entries, view) {
        val mode = view
        value = emptyList()
        value = withContext(Dispatchers.Default) {
            val rows = entries.take(500).map {
                val item = it.entry
                val quote = item.selectedText.orEmpty().take(1500)
                val note = item.noteText.orEmpty().take(1500)
                StudyRow(it.book.id, it.book.title, quote, note, item.updatedAt)
            }
            studyReport(rows, mode)
        }
    }
    DiscoveryPanel(R.string.discover_lab, close) {
        LazyRow {
            items(StudyView.entries) { option ->
                FilterChip(view == option, { view = option }, { Text(stringResource(option.label)) }, Modifier.padding(end = 6.dp))
            }
        }
        LazyColumn {
            item { Text(stringResource(R.string.discover_private)) }
            if (report.isEmpty()) item { Text(stringResource(R.string.discover_empty)) }
            items(report) { SelectionContainer { Text(it, Modifier.padding(vertical = 8.dp)) } }
        }
    }
}
