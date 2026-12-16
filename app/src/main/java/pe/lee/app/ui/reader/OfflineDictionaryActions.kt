package pe.lee.app.ui.reader

import android.app.AlertDialog
import android.content.Context
import android.widget.Toast
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.app.R
import pe.lee.core.domain.LocalTextLimits
import pe.lee.core.domain.ReaderAnnotation

/** Shows the first selected word, since dictionary lookup is a headword exact match. */
internal fun showOfflineDictionary(
    context: Context,
    scope: CoroutineScope,
    selection: String,
    book: String,
    locator: String,
    save: suspend (ReaderAnnotation) -> Unit,
) {
    val term = WORD_PATTERN.find(selection)?.value.orEmpty()
    if (term.isBlank()) return

    var definition: String? = null
    val dialog = AlertDialog.Builder(context)
        .setTitle(context.getString(R.string.dictionary_title))
        .setMessage(context.getString(R.string.dictionary_loading))
        .setPositiveButton(R.string.dictionary_close, null)
        .setNeutralButton(R.string.save_word) { _, _ ->
            definition?.let { text ->
                scope.launch {
                    val message = try {
                        save(vocabularyNote(term, text, book, locator))
                        R.string.word_saved
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        R.string.word_save_failed
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        .create()
    dialog.show()
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isEnabled = false

    scope.launch {
        val result = runCatching { OfflineDictionaryRepository(context).lookup(term) }.getOrNull()
        val message = result?.let { entry ->
            buildString {
                append(entry.headword)
                append("\n\n")
                append(entry.definitions.joinToString("\n\n") { "• $it" }.take(MAX_DISPLAY_CHARS))
            }
        } ?: context.getString(R.string.dictionary_not_found, term)
        withContext(Dispatchers.Main) {
            if (dialog.isShowing) {
                dialog.setMessage(message)
                if (result != null && locator.length in 1..LocalTextLimits.LOCATOR_JSON) {
                    definition = message
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isEnabled = true
                }
            }
        }
    }
}

private val WORD_PATTERN = Regex("[\\p{L}\\p{M}]+(?:['’][\\p{L}\\p{M}]+)?")
private const val MAX_DISPLAY_CHARS = 8_000

internal fun vocabularyNote(term: String, definition: String, book: String, locator: String) = ReaderAnnotation(
    id = UUID.randomUUID().toString(),
    bookUri = book,
    kind = "NOTE",
    locatorJson = locator,
    selectedText = term.take(LocalTextLimits.ANNOTATION_TEXT),
    noteText = "#vocabulario\n$definition".take(LocalTextLimits.ANNOTATION_TEXT),
    createdAt = System.currentTimeMillis(),
)
