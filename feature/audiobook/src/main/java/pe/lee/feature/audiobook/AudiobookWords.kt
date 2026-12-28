package pe.lee.feature.audiobook

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pe.lee.core.domain.audiobook.DifficultWord
import pe.lee.core.domain.audiobook.Pronunciation

/** A section that opens and closes when its title is touched. */
@Composable
internal fun SectionHeader(title: String, detail: String, action: String, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = action, onClick = toggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(action, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun WordsHeader(count: Int, open: Boolean, toggle: () -> Unit) = SectionHeader(
    stringResource(R.string.audiobook_words),
    stringResource(R.string.audiobook_words_found, count),
    stringResource(if (open) R.string.audiobook_chapters_hide else R.string.audiobook_words_show),
    toggle,
)

internal fun LazyListScope.wordRows(state: AudiobookUiState, choices: ProjectChoices, enabled: Boolean, actions: AudiobookActions) {
    val save = { word: String, spoken: String? ->
        val key = Pronunciation.key(word)
        actions.choose(choices.copy(words = if (spoken == null) choices.words - key else choices.words + (key to spoken)))
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.audiobook_words_note), style = MaterialTheme.typography.bodySmall)
            NewWord(state.sampling, enabled, actions.hear, save)
        }
    }
    items(state.words, key = { "word-${Pronunciation.key(it.written)}" }) { word ->
        WordRow(word, Pronunciation.key(word.written) in choices.words, state.sampling, enabled, actions.hear, save)
    }
}

@Composable
private fun NewWord(sampling: Boolean, enabled: Boolean, hear: (String, String) -> Unit, save: (String, String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.audiobook_word_add))
    }
    if (open) WordDialog(null, corrected = false, sampling, hear, save) { open = false }
}

@Composable
private fun WordRow(
    word: DifficultWord,
    corrected: Boolean,
    sampling: Boolean,
    enabled: Boolean,
    hear: (String, String) -> Unit,
    save: (String, String?) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button) { open = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(word.written, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            word.spoken,
            color = if (corrected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
    if (open) WordDialog(word, corrected, sampling, hear, save) { open = false }
}

@Composable
private fun WordDialog(
    word: DifficultWord?,
    corrected: Boolean,
    sampling: Boolean,
    hear: (String, String) -> Unit,
    save: (String, String?) -> Unit,
    close: () -> Unit,
) {
    var written by rememberSaveable { mutableStateOf(word?.written.orEmpty()) }
    var spoken by rememberSaveable { mutableStateOf(word?.spoken.orEmpty()) }
    val ready = written.isNotBlank() && spoken.isNotBlank()
    AlertDialog(
        onDismissRequest = close,
        title = { Text(word?.written ?: stringResource(R.string.audiobook_word_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (word == null) Field(written, R.string.audiobook_word_written) { written = it }
                Field(spoken, R.string.audiobook_word_spoken) { spoken = it }
                Text(stringResource(R.string.audiobook_word_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { hear(written.trim(), spoken.trim()) }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (sampling) R.string.audiobook_sample_stop else R.string.audiobook_word_hear))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ready,
                onClick = {
                    if (spoken.trim() != word?.spoken) save(written, spoken.trim())
                    close()
                },
            ) { Text(stringResource(R.string.audiobook_word_save)) }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (corrected) save(written, null)
                    close()
                },
            ) { Text(stringResource(if (corrected) R.string.audiobook_word_automatic else R.string.audiobook_word_cancel)) }
        },
    )
}

@Composable
private fun Field(value: String, label: Int, change: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = change,
    label = { Text(stringResource(label)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth(),
)
