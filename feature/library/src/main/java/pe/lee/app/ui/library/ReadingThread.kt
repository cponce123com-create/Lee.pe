package pe.lee.app.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pe.lee.core.domain.LocalTextLimits
import pe.lee.core.domain.ReaderAnnotation
import pe.lee.feature.library.R

internal fun ReaderAnnotation.hasPassage(): Boolean {
    if (locatorJson.length !in 1..LocalTextLimits.LOCATOR_JSON) return false
    return runCatching {
        val locator = JSONObject(locatorJson)
        when (locator.optString("format")) {
            "pdf-page", "pdf-text" -> locator.optInt("pageIndex", -1) >= 0
            else -> locator.optString("href").isNotBlank()
        }
    }.getOrDefault(false)
}

internal fun latestThread(entries: List<ReaderAnnotation>): ReaderAnnotation? = entries.asSequence()
    .filter { it.hasPassage() }
    .filter { !it.noteText.isNullOrBlank() || !it.selectedText.isNullOrBlank() }
    .maxByOrNull { it.updatedAt }

@Composable
internal fun ReadingThread(viewModel: LibraryViewModel, book: LocalBook, open: (LocalBook, String) -> Unit) {
    if (book.format == "Audio") return
    key(book.uri) {
        val source = remember(viewModel, book.uri) {
            viewModel.readingThread(book.uri.toString()).map { entries ->
                withContext(Dispatchers.Default) { latestThread(entries) }
            }.catch { emit(null) }
        }
        val latest by source.collectAsStateWithLifecycle(initialValue = null)
        val chapter = remember(book.locator) { chapterName(book.locator) }
        if (chapter != null) Text(chapter, style = MaterialTheme.typography.labelLarge)
        latest?.let { entry -> ThreadCard(entry) { open(book, entry.locatorJson) } }
    }
}

@Composable
private fun ThreadCard(entry: ReaderAnnotation, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val note = entry.noteText?.takeIf { it.isNotBlank() }
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = open),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceVariant.copy(alpha = .28f),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Bookmark, null, tint = colors.primary)
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EditionLabel(R.string.edition_thread)
                Text(stringResource(if (note != null) R.string.edition_last_note else R.string.edition_last_quote))
                Text(
                    note ?: entry.selectedText.orEmpty(),
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(stringResource(R.string.edition_return), color = colors.primary)
            }
        }
    }
}
