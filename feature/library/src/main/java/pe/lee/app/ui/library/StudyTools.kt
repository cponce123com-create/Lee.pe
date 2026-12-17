package pe.lee.app.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store
import pe.lee.feature.library.R

private val intervals = listOf(1, 3, 7, 14, 30, 60)

internal fun nextReview(level: Int, correct: Boolean): Pair<Int, Int> {
    val next = if (correct) level.coerceIn(0, intervals.lastIndex) + 1 else 0
    return next to intervals.getOrElse(next - 1) { 1 }
}

private val topic = Regex("""(?<![\p{L}\d])#[\p{L}\d_]+""")

internal fun topics(note: String) = topic.findAll(note).map { it.value.lowercase() }.distinct().toList()

@Composable
internal fun StudyTools(entries: List<Passage>) {
    var lab by remember { mutableStateOf(false) }
    if (lab) StudyDesk(entries) { lab = false }
    var review by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf(false) }
    LazyRow {
        item { Workshop(entries) }
        item { TextButton(onClick = { lab = true }) { Text(stringResource(R.string.discover_lab)) } }
        item { TextButton(onClick = { review = true }) { Text(stringResource(R.string.study_review)) } }
        item { TextButton(onClick = { map = true }) { Text(stringResource(R.string.study_topics)) } }
        item { StudyExport(entries, false) }
        item { StudyExport(entries, true) }
    }
    if (review) {
        Dialog(onDismissRequest = { review = false }) {
            Surface { ReviewCards(entries) { review = false } }
        }
    }
    if (map) {
        Dialog(onDismissRequest = { map = false }) {
            Surface { TopicMap(entries) { map = false } }
        }
    }
}

@Composable
private fun ReviewCards(entries: List<Passage>, close: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val today = LocalDate.now().toEpochDay()
    var queue by remember(entries, today) {
        mutableStateOf(
            entries.map { it.entry }.filter {
                !it.selectedText.isNullOrBlank() && !it.noteText.isNullOrBlank() && settings.getLong(Store.LIBRARY, "due.${it.id}") <= today
            },
        )
    }
    val card = queue.firstOrNull()
    var visible by remember(card) { mutableStateOf(false) }
    LazyColumn(Modifier.padding(16.dp)) {
        item { TextButton(onClick = close) { Text(stringResource(R.string.action_close)) } }
        if (card == null) {
            item { Text(stringResource(R.string.review_done)) }
        } else {
            item { Text(card.selectedText.orEmpty(), style = MaterialTheme.typography.titleMedium) }
            if (visible) {
                item { Text(card.noteText.orEmpty()) }
                items(listOf(false, true)) { correct ->
                    val key = "level.${card.id}"
                    val (level, days) = nextReview(settings.getInt(Store.LIBRARY, key), correct)
                    TextButton(onClick = {
                        settings.apply(Store.LIBRARY) {
                            putInt(key, level)
                            putLong("due.${card.id}", today + days)
                        }
                        queue = queue.drop(1)
                    }) {
                        Text(stringResource(if (correct) R.string.review_yes else R.string.review_no, days))
                    }
                }
            } else {
                item { TextButton(onClick = { visible = true }) { Text(stringResource(R.string.review_show)) } }
            }
        }
    }
}

@Composable
private fun TopicMap(entries: List<Passage>, close: () -> Unit) {
    val groups = remember(entries) {
        entries.flatMap { passage -> topics(passage.entry.noteText.orEmpty()).map { it to passage } }
            .groupBy({ it.first }, { it.second }).toSortedMap()
    }
    var selected by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.padding(16.dp)) {
        item { TextButton(onClick = close) { Text(stringResource(R.string.action_close)) } }
        item { Text(stringResource(R.string.topic_help)) }
        groups.forEach { (tag, links) ->
            item {
                TextButton(onClick = { selected = tag.takeUnless { it == selected } }) { Text("$tag → ${links.size}") }
            }
            if (tag == selected) {
                items(links) { passage ->
                    Column(Modifier.padding(8.dp)) {
                        Text("↳ ${passage.book.title}", style = MaterialTheme.typography.titleSmall)
                        Text(passage.entry.selectedText.orEmpty())
                        Text(passage.entry.noteText.orEmpty())
                        for (other in topics(passage.entry.noteText.orEmpty()) - tag) {
                            TextButton(onClick = { selected = other }) { Text("→ $other") }
                        }
                    }
                }
            }
        }
    }
}
