package pe.lee.feature.audiobook

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun AudiobookScreen(state: AudiobookUiState, recording: Recording, busyElsewhere: Boolean, actions: AudiobookActions) {
    var chaptersOpen by rememberSaveable { mutableStateOf(false) }
    val book = state.book
    val choices = state.choices
    val editable = recording !is Recording.Running && !state.saving
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            modifier = Modifier.safeDrawingPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Header(book?.title, actions.close) }
            state.reading?.let { item { Progress(stringResource(R.string.audiobook_reading), it) } }
            state.error?.let { item { Text(stringResource(it), color = MaterialTheme.colorScheme.error) } }
            if (book != null && choices != null) {
                item { MainAction(state, recording, busyElsewhere, actions) }
                if (state.voicesReady) item { Voices(choices, editable, state.sampling, actions) }
                item { ChaptersHeader(book, choices, chaptersOpen) { chaptersOpen = !chaptersOpen } }
                if (chaptersOpen) {
                    itemsIndexed(book.chapters) { index, chapter ->
                        ChapterRow(chapter.title, chapter.estimatedSeconds, index in choices.selected, editable) { checked ->
                            actions.choose(choices.copy(selected = if (checked) choices.selected + index else choices.selected - index))
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.audiobook_rights),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(title: String?, close: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = close) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.audiobook_back))
        }
        Column(Modifier.padding(start = 4.dp)) {
            Text(
                stringResource(R.string.audiobook_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics {
                    heading()
                },
            )
            if (title != null) {
                Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Progress(label: String, fraction: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label)
        LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
    }
}

/** Shows the only step that makes sense at each moment. */
@Composable
private fun MainAction(state: AudiobookUiState, recording: Recording, busyElsewhere: Boolean, actions: AudiobookActions) {
    val hasSelection = state.choices?.selected?.isNotEmpty() == true
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            state.downloading != null -> Progress(stringResource(R.string.audiobook_downloading), state.downloading)
            !state.voicesReady -> {
                Text(stringResource(R.string.audiobook_download_note))
                WideButton(stringResource(R.string.audiobook_download, VoicePack.MEGABYTES), onClick = actions.download)
            }
            recording is Recording.Running -> {
                Progress(stringResource(R.string.audiobook_creating, (recording.fraction * 100).toInt()), recording.fraction)
                Text(recording.chapter, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.audiobook_background_note), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = actions.pause, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.audiobook_pause))
                }
            }
            state.savedUri != null -> Text(stringResource(R.string.audiobook_saved), style = MaterialTheme.typography.titleMedium)
            state.finished -> {
                Text(stringResource(R.string.audiobook_ready), style = MaterialTheme.typography.titleMedium)
                WideButton(
                    stringResource(if (state.saving) R.string.audiobook_saving else R.string.audiobook_save),
                    !state.saving,
                    actions.save,
                )
            }
            else -> {
                if (recording is Recording.Paused && recording.failed) {
                    Text(stringResource(R.string.audiobook_error_voice), color = MaterialTheme.colorScheme.error)
                }
                if (busyElsewhere) Text(stringResource(R.string.audiobook_busy))
                val label = if (recording is Recording.Paused) R.string.audiobook_continue else R.string.audiobook_create
                WideButton(stringResource(label), hasSelection && !busyElsewhere, actions.create)
            }
        }
    }
}

@Composable
private fun WideButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(label) }
}

@Composable
private fun Voices(choices: ProjectChoices, enabled: Boolean, sampling: Boolean, actions: AudiobookActions) {
    val cast = choices.cast
    Card(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            VoiceRow(R.string.audiobook_narrator, cast.narrator, enabled) { voice ->
                voice?.let { actions.choose(choices.copy(cast = cast.copy(narrator = it))) }
            }
            VoiceRow(R.string.audiobook_quotes, cast.quotes, enabled) { voice ->
                voice?.let { actions.choose(choices.copy(cast = cast.copy(quotes = it))) }
            }
            VoiceRow(R.string.audiobook_dialogue, cast.dialogue, enabled, optional = true) { voice ->
                actions.choose(choices.copy(cast = cast.copy(dialogue = voice)))
            }
            OutlinedButton(onClick = actions.sample, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Icon(
                    if (sampling) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    stringResource(if (sampling) R.string.audiobook_sample_stop else R.string.audiobook_sample),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun VoiceRow(@StringRes label: Int, voice: Int?, enabled: Boolean, optional: Boolean = false, choose: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val same = stringResource(R.string.audiobook_same_voice)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled, role = Role.DropdownList) { open = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Text(voice?.let(VoicePack.NAMES::get) ?: same, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val options = (if (optional) listOf(null) else emptyList()) + VoicePack.NAMES.indices
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option?.let(VoicePack.NAMES::get) ?: same) },
                    onClick = {
                        open = false
                        choose(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ChaptersHeader(book: ProjectBook, choices: ProjectChoices, open: Boolean, toggle: () -> Unit) {
    val seconds = choices.selected.sumOf { book.chapters[it].estimatedSeconds }
    val label = stringResource(if (open) R.string.audiobook_chapters_hide else R.string.audiobook_chapters_show)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = label, onClick = toggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.audiobook_chapters, choices.selected.size, book.chapters.size),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(duration(seconds), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(label, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ChapterRow(title: String, seconds: Int, selected: Boolean, enabled: Boolean, choose: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = choose),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
        Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            duration(seconds),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun duration(seconds: Int): String {
    // Rounded up, so a short chapter never shows zero minutes.
    val minutes = (seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE
    return if (minutes < MINUTES_PER_HOUR) {
        stringResource(R.string.audiobook_minutes, minutes)
    } else {
        stringResource(R.string.audiobook_hours, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
    }
}

private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
