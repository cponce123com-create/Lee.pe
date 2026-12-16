@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

internal enum class ShelfIdea(val label: Int) {
    PAUSED(R.string.discover_paused),
    FAVORITE(R.string.discover_fav),
    RELATED(R.string.discover_near),
    WAITING(R.string.discover_old),
    MISSING(R.string.discover_offline),
    READY(R.string.discover_ready),
    LOOSE(R.string.discover_loose),
    AGAIN(R.string.discover_again),
    DAILY(R.string.discover_surprise),
}

internal fun shelfMatches(book: LocalBook, idea: ShelfIdea, favorites: Set<String>, now: Long): Boolean {
    val reading = book.readProgress > 0f && book.readProgress < 1f
    val unread = book.readProgress == 0f && book.lastOpenedAt == null
    val day = 86_400_000L
    return when (idea) {
        ShelfIdea.PAUSED -> reading && (book.lastOpenedAt ?: now) <= now - 14 * day
        ShelfIdea.FAVORITE -> unread && book.isFavorite
        ShelfIdea.RELATED -> unread && !book.isFavorite && book.collectionNames.any { it in favorites }
        ShelfIdea.WAITING -> unread && book.importedAt <= now - 30 * day
        ShelfIdea.MISSING -> reading && book.offlineCopyUri == null
        ShelfIdea.READY -> book.readProgress < 1f && book.offlineCopyUri != null
        ShelfIdea.LOOSE -> book.collectionNames.isEmpty()
        ShelfIdea.AGAIN -> book.isFavorite && book.readProgress >= 1f
        ShelfIdea.DAILY -> unread
    }
}

private fun discover(books: List<LocalBook>, hidden: Set<String>, idea: ShelfIdea): List<LocalBook> {
    val now = System.currentTimeMillis()
    val visible = books.filter { it.id !in hidden && it.format != "Audio" }
    val favorites = visible.filter { it.isFavorite }.flatMap { it.collectionNames }.toSet()
    val matches = visible.filter { shelfMatches(it, idea, favorites, now) }
    val day = LocalDate.now().toEpochDay()
    return when (idea) {
        ShelfIdea.DAILY -> matches.shuffled(kotlin.random.Random(day)).take(3)
        ShelfIdea.WAITING -> matches.sortedBy { it.importedAt }
        else -> matches.sortedByDescending { it.lastOpenedAt ?: it.importedAt }
    }
}

@Composable
internal fun DiscoveryPanel(title: Int, close: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp)) {
                TextButton(onClick = close) { Text(stringResource(R.string.action_close)) }
                Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
                content()
            }
        }
    }
}

@Composable
internal fun DiscoveryShelf(
    books: List<LocalBook>,
    hidden: Set<String>,
    viewModel: LibraryViewModel,
    close: () -> Unit,
    open: (LocalBook) -> Unit,
) {
    var club by rememberSaveable { mutableStateOf(false) }
    if (club) {
        ReadingClub(books, hidden, viewModel) { club = false }
        return
    }
    var idea by rememberSaveable { mutableStateOf(ShelfIdea.PAUSED) }
    val results by produceState(emptyList<LocalBook>(), books, hidden, idea) {
        val selected = idea
        value = emptyList()
        value = withContext(Dispatchers.Default) { discover(books, hidden, selected) }
    }
    DiscoveryPanel(R.string.discover_shelf, close) {
        TextButton(onClick = { club = true }) { Text(stringResource(R.string.discover_club)) }
        LazyRow {
            items(ShelfIdea.entries) { option ->
                FilterChip(idea == option, { idea = option }, { Text(stringResource(option.label)) }, Modifier.padding(end = 6.dp))
            }
        }
        Text(if (results.isEmpty()) stringResource(R.string.discover_empty) else stringResource(R.string.discover_count, results.size))
        LazyColumn {
            items(results, key = { it.id }) { book ->
                TextButton(onClick = {
                    close()
                    open(book)
                }) {
                    Text("${book.title} · ${book.format} · ${(book.readProgress * 100).toInt()}%", Modifier.fillMaxWidth())
                }
            }
        }
    }
}
