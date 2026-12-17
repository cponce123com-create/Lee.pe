package pe.lee.app.ui.library

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.data.repository.SettingsRepository.Store
import pe.lee.core.domain.ReaderAnnotation
import pe.lee.feature.library.R

internal fun chapterName(locator: String?): String? = locator?.let {
    runCatching { JSONObject(it).optString("title").trim().takeIf(String::isNotBlank) }.getOrNull()
}

internal fun anniversary(day: String, today: LocalDate): Boolean {
    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return false
    return date.year < today.year && date.month == today.month && date.dayOfMonth == today.dayOfMonth
}

@Composable
internal fun RecordFinishes(books: List<LocalBook>) {
    val context = LocalContext.current.applicationContext
    var completed by remember { mutableStateOf<String?>(null) }
    RavenGreeting(completed)
    var previous by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(books) {
        val before = previous
        val (finished, reading) = withContext(Dispatchers.Default) {
            books.filter { it.readProgress >= 1f && it.id in before } to
                books.asSequence().filter { it.readProgress < 1f }.map { it.id }.toSet()
        }
        previous = reading
        if (finished.isNotEmpty()) {
            completed = finished.first().title
            withContext(Dispatchers.IO) {
                val settings = SettingsRepository(context)
                val today = LocalDate.now().toString()
                settings.apply(Store.LIBRARY) {
                    finished.forEach { book ->
                        val key = "finished.${book.id}"
                        if (!settings.contains(Store.LIBRARY, key)) putString(key, today)
                    }
                }
            }
        }
    }
}

@Composable
internal fun FavoritePhrase(id: String) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val key = "phrase.$id"
    var star by remember(key) { mutableStateOf(settings.getBoolean(Store.LIBRARY, key)) }
    TextButton(onClick = {
        star = !star
        settings.apply(Store.LIBRARY) { if (star) putBoolean(key, true) else remove(key) }
    }) { Text(stringResource(if (star) R.string.lit_unstar else R.string.lit_star)) }
}

@Composable
internal fun ReadingMemories(
    model: LibraryViewModel,
    books: List<LocalBook>,
    open: (LocalBook, String) -> Unit,
    close: () -> Unit,
) {
    val context = LocalContext.current
    val values = remember { SettingsRepository(context).all(Store.LIBRARY) }
    val today = LocalDate.now()
    val month = today.toString().dropLast(2)
    val days = rememberLibraryReadingState(model).dayKeys.distinct().count { it.startsWith(month) }
    val source = remember(model) { model.observeNotebook().catch { emit(emptyList()) } }
    val notes by source.collectAsStateWithLifecycle(initialValue = emptyList())
    val index = remember(books) { books.associateBy { it.uri.toString() } }
    val entries = remember(notes, index) { notes.filter { it.bookUri in index } }
    val added = remember(books, month) { books.count { readingDayKey(it.importedAt).startsWith(month) } }
    val written = remember(entries, month) { entries.count { readingDayKey(it.createdAt).startsWith(month) } }
    val finished = remember(books) { books.filter { it.readProgress >= 1f }.sortedByDescending { values["finished.${it.id}"] as? String } }
    DiscoveryPanel(R.string.lit_memory, close) {
        LazyColumn {
            item { Text(stringResource(R.string.lit_month, days, added, written)) }
            item { ShelfExport(books) }
            item { EditionLabel(R.string.lit_anniversary) }
            items(entries.filter { anniversary(readingDayKey(it.createdAt), today) }) {
                MemoryEntry(it, index.getValue(it.bookUri), open)
            }
            item { EditionLabel(R.string.lit_finished) }
            items(finished) { book ->
                val date = values["finished.${book.id}"] as? String ?: stringResource(R.string.lit_earlier)
                Text("$date · ${book.title}")
            }
            item { EditionLabel(R.string.lit_favorites) }
            items(entries.filter { values["phrase.${it.id}"] == true }) {
                MemoryEntry(it, index.getValue(it.bookUri), open)
            }
        }
    }
}

@Composable
private fun MemoryEntry(entry: ReaderAnnotation, book: LocalBook, open: (LocalBook, String) -> Unit) {
    val context = LocalContext.current
    val quote = entry.selectedText?.takeIf { it.isNotBlank() } ?: entry.noteText.orEmpty()
    val text = "$quote\n— ${book.title}"
    Column {
        Text(text)
        TextButton(onClick = { open(book, entry.locatorJson) }, enabled = entry.hasPassage()) {
            Text(stringResource(R.string.edition_return))
        }
        TextButton(onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.openExternal(Intent.createChooser(send, null))
        }) { Text(stringResource(R.string.lit_share)) }
    }
}

@Composable
private fun ShelfExport(books: List<LocalBook>) {
    var export by remember { mutableStateOf(false) }
    TextButton(onClick = { export = !export }) { Text(stringResource(R.string.lit_portable)) }
    if (export) {
        val manifest by androidx.compose.runtime.produceState("", books) {
            value = withContext(Dispatchers.Default) {
                books.joinToString("\n") { book ->
                    val percent = (book.readProgress.coerceIn(0f, 1f) * 100).toInt()
                    "- ${book.title.replace('\n', ' ')} · ${book.format} · $percent%"
                }
            }
        }
        if (manifest.isNotBlank()) ExportDraft("md", manifest)
    }
}
