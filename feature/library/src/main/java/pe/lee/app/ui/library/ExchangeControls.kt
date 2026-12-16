package pe.lee.app.ui.library

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pe.lee.app.data.repository.LocalBackupRepository
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.feature.library.R

@Composable
internal fun ExchangeControls(context: Context, repo: LocalBackupRepository, busy: MutableState<Boolean>) {
    val scope = rememberCoroutineScope()
    val settings = remember(context) { SettingsRepository(context) }
    var review by remember { mutableStateOf<ExchangeReview?>(null) }
    val working = busy.value
    if (!AutomaticBackup.enabled(settings)) return
    val paired = NoteSubscription.enabled(settings)
    if (paired) {
        ProgressOption(settings, working)
        TextButton(
            enabled = !working,
            onClick = {
                scope.launch {
                    runBackupAction(context, busy) {
                        AutomaticBackup.unsubscribe(context)
                        Toast.makeText(context, R.string.peer_off, Toast.LENGTH_LONG).show()
                        null
                    }
                }
            },
        ) { Text(stringResource(R.string.peer_stop)) }
    }
    Text(stringResource(R.string.exchange_notice))
    TextButton(
        enabled = !working,
        onClick = {
            scope.launch {
                runBackupAction(context, busy) {
                    val (adjusted, incoming) = try {
                        AutomaticBackup.exchange(context, repo)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        Toast.makeText(context, R.string.exchange_failed, Toast.LENGTH_LONG).show()
                        return@runBackupAction null
                    }
                    review = incoming
                    if (incoming == null) Toast.makeText(context, R.string.exchange_no_peer, Toast.LENGTH_LONG).show()
                    adjusted
                }
            }
        },
    ) { Text(stringResource(R.string.exchange_now)) }
    review?.let { current ->
        ExchangeDialog(current, working, paired, { review = null }) { selected, automatic ->
            busy.value = true
            scope.launch {
                try {
                    val result = repo.syncAnnotations(current.selected(selected), current.preview.targets)
                    if (automatic) AutomaticBackup.subscribe(context, current, repo)
                    val message = context.getString(R.string.exchange_done, result.added, result.conflicts)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.backup_restore_failed, Toast.LENGTH_LONG).show()
                } finally {
                    review = null
                    busy.value = false
                }
            }
        }
    }
}

@Composable
private fun ExchangeDialog(
    review: ExchangeReview,
    busy: Boolean,
    paired: Boolean,
    close: () -> Unit,
    accept: (Set<String>, Boolean) -> Unit,
) {
    var automatic by remember(review) { mutableStateOf(false) }
    val selected = remember(review) { mutableStateMapOf<String, Boolean>() }
    val date = remember(review) { DateFormat.getDateTimeInstance().format(Date(review.created)) }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(stringResource(R.string.exchange_review, date)) },
        text = {
            LazyColumn {
                item {
                    Text(
                        stringResource(
                            R.string.exchange_summary,
                            review.additions.size,
                            review.unchanged,
                            review.conflicts,
                            review.unmatched,
                        ),
                    )
                }
                if (!paired && review.canPair) {
                    item { PairOption(automatic, busy) { automatic = it } }
                    if (automatic) {
                        items(review.preview.targets.keys.toList()) { uri ->
                            Text("• ${review.titles[uri]}")
                        }
                    }
                }
                items(review.alternatives, key = { it.alternative.id }) { conflict ->
                    val id = conflict.alternative.id
                    ConflictChoice(conflict, review.titles[conflict.alternative.bookUri].orEmpty(), selected.containsKey(id), busy) {
                        if (it) selected[id] = true else selected.remove(id)
                    }
                }
                items(review.additions, key = { it.id }) { note ->
                    val checked = selected.containsKey(note.id)
                    Row(
                        Modifier.fillMaxWidth().toggleable(checked, enabled = !busy, role = Role.Checkbox) {
                            if (it) selected[note.id] = true else selected.remove(note.id)
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked, onCheckedChange = null, enabled = !busy)
                        val excerpt = note.noteText?.takeIf { it.isNotBlank() } ?: note.selectedText.orEmpty()
                        val label = if (excerpt.isBlank()) stringResource(R.string.exchange_bookmark) else excerpt
                        Text("${review.titles[note.bookUri]}\n$label", maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && (automatic || selected.isNotEmpty()),
                onClick = { accept(selected.keys.toSet(), automatic) },
            ) {
                Text(stringResource(if (automatic) R.string.peer_start else R.string.exchange_add, selected.size))
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = close) { Text(stringResource(R.string.action_close)) }
        },
    )
}

@Composable
private fun PairOption(automatic: Boolean, busy: Boolean, update: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(automatic, enabled = !busy, role = Role.Checkbox, onValueChange = update),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(automatic, onCheckedChange = null, enabled = !busy)
        Text(stringResource(R.string.peer_enable))
    }
}

@Composable
private fun ProgressOption(settings: SettingsRepository, busy: Boolean) {
    var enabled by remember { mutableStateOf(settings.getBoolean(SettingsRepository.Store.LIBRARY, SYNC_PROGRESS)) }
    Row(
        Modifier.fillMaxWidth().toggleable(enabled, enabled = !busy, role = Role.Checkbox) {
            enabled = it
            settings.apply(SettingsRepository.Store.LIBRARY) { putBoolean(SYNC_PROGRESS, enabled) }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(enabled, onCheckedChange = null, enabled = !busy)
        Text(stringResource(R.string.peer_progress))
    }
}

@Composable
private fun ConflictChoice(conflict: NoteConflict, title: String, checked: Boolean, busy: Boolean, update: (Boolean) -> Unit) {
    val local = conflict.local
    val other = conflict.alternative
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = !busy, role = Role.Checkbox, onValueChange = update),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = !busy)
        androidx.compose.foundation.layout.Column {
            Text(title)
            Text(stringResource(R.string.revision_local, local.selectedText.orEmpty(), local.noteText.orEmpty()))
            Text(stringResource(R.string.revision_other, other.selectedText.orEmpty(), other.noteText.orEmpty()))
            Text(stringResource(R.string.revision_save))
        }
    }
}
