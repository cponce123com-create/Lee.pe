package pe.lee.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pe.lee.feature.library.R

@Composable
internal fun BackupMatchSummary(selected: LocalBackupPreview, options: @Composable () -> Unit = {}) {
    val snapshot = selected.archive.snapshot
    LazyColumn(
        modifier = Modifier.testTag("backup-match-summary"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { options() }
        item { Text(pluralStringResource(R.plurals.backup_books_count, snapshot.books.size, snapshot.books.size)) }
        item { Text(pluralStringResource(R.plurals.backup_exact_matches_count, selected.exactMatches, selected.exactMatches)) }
        item { Text(pluralStringResource(R.plurals.backup_unavailable_books_count, selected.unavailable, selected.unavailable)) }
        item { Text(pluralStringResource(R.plurals.backup_annotations_count, snapshot.annotations.size, snapshot.annotations.size)) }
        item { Text(stringResource(R.string.backup_restore_safety_notice), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Text(pluralStringResource(R.plurals.backup_title_matches_count, selected.titleMatches, selected.titleMatches)) }
        items(selected.titleBooks, key = { it.uri }) { book ->
            Text("${book.title} · ${book.format}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
