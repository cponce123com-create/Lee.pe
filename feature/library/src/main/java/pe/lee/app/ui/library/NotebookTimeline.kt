package pe.lee.app.ui.library

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import org.json.JSONObject
import pe.lee.feature.library.R

internal fun passagePercent(json: String): Int? {
    val locations = runCatching { JSONObject(json).optJSONObject("locations") }.getOrNull()
    return locations?.optDouble("totalProgression")?.takeIf { it in 0.0..1.0 }?.let { (it * 100).roundToInt() }
}

@Composable
internal fun NotebookBook(book: LocalBook, passages: List<Passage>) {
    val notes = passages.all { !it.entry.noteText.isNullOrBlank() }
    val count = passages.size
    val label = when {
        notes && count == 1 -> stringResource(R.string.edition_single_note)
        notes -> stringResource(R.string.edition_notes_count, count)
        count == 1 -> stringResource(R.string.edition_entry)
        else -> stringResource(R.string.edition_entries, count)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(54.dp, 78.dp).clip(RoundedCornerShape(4.dp))) {
            if (book.format == "EPUB") {
                LocalEpubCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            } else if (book.format == "PDF") {
                LocalPdfCover(book.uri, book.offlineCopyUri, Modifier.fillMaxSize())
            }
        }
        Column {
            val title = displayDetails(book).first
            Text(title, fontFamily = FontFamily.Serif, fontSize = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun TimelineEntry(passage: Passage, open: () -> Unit) {
    val entry = passage.entry
    val note = entry.noteText?.takeIf { it.isNotBlank() }
    val quote = entry.selectedText?.takeIf { it.isNotBlank() }
    var expanded by remember(entry.id) { mutableStateOf(false) }
    val kind = when {
        note != null -> R.string.edition_note
        quote != null -> R.string.edition_quote
        else -> R.string.edition_marker
    }
    val location = remember(entry) {
        passagePercent(entry.locatorJson)?.let { "$it%" } ?: DateFormat.getDateInstance().format(Date(entry.updatedAt))
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            Icon(Icons.Default.Bookmark, null, Modifier.background(MaterialTheme.colorScheme.surface), MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
                Text(stringResource(kind) + " · " + location, style = MaterialTheme.typography.labelLarge)
                if (expanded && quote != null && note != null) Text("«$quote»")
                Text(
                    note ?: quote.orEmpty(),
                    fontFamily = FontFamily.Serif,
                    fontSize = 18.sp,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val valid = remember(entry) { entry.hasPassage() }
            TextButton(onClick = open, enabled = valid) {
                Text(stringResource(if (valid) R.string.edition_return else R.string.notebook_lost))
            }
            EntryExtras(passage, quote, expanded)
        }
    }
}

@Composable
private fun PassageActions(passage: Passage) {
    val context = LocalContext.current
    passageText(passage.book.title, passage.entry)?.let { payload ->
        TextButton(onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, payload)
            context.openExternal(Intent.createChooser(send, null))
        }) { Text(stringResource(R.string.share_passage, passage.book.title)) }
        WritingHandoff(payload)
        StudioPassage(passage.entry.selectedText ?: passage.entry.noteText.orEmpty(), passage.book.title, passage.book.id)
    }
}

@Composable
private fun EntryExtras(passage: Passage, quote: String?, expanded: Boolean) {
    val entry = passage.entry
    if (expanded && quote != null) FavoritePhrase(entry.id)
    if (entry.kind == "BOOKMARK") BookmarkBadge(entry.id, expanded)
    if (expanded) PassageActions(passage)
}
