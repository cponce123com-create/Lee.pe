package pe.lee.app.ui.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

private val whitespace = Regex("""\s+""")
private val markdownSymbols = Regex("""[\\`*_{}\[\]()<>#!|~]""")

internal fun studyLine(title: String, quote: String, note: String, anki: Boolean): String {
    val fields = listOf(quote, note, title).map { it.replace(whitespace, " ").trim() }
    return if (anki) {
        fields.joinToString("\t") { value ->
            val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@', '#')) "'$value" else value
            "\"${safe.replace("\"", "\"\"")}\""
        }
    } else {
        val (front, back, book) = fields.map { field -> markdownSymbols.replace(field) { "\\${it.value}" } }
        "## $book\n\n> $front\n\n$back\n"
    }
}

@Composable
internal fun StudyExport(entries: List<Passage>, anki: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf(emptyList<Passage>()) }
    val mime = if (anki) "text/tab-separated-values" else "text/markdown"
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val selected = snapshot
        snapshot = emptyList()
        if (uri != null && selected.isNotEmpty()) {
            scope.launch {
                val result = try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { writer ->
                            if (anki) writer.write("#separator:tab\n#html:false\n")
                            selected.forEach {
                                val quote = it.entry.selectedText.orEmpty()
                                val note = it.entry.noteText.orEmpty()
                                writer.write(studyLine(it.book.title, quote, note, anki))
                                writer.newLine()
                            }
                        }
                    }
                    R.string.study_saved
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    R.string.study_failed
                }
                Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val exportable = remember(entries, anki) {
        entries.filter { passage ->
            val front = !passage.entry.selectedText.isNullOrBlank()
            val back = !passage.entry.noteText.isNullOrBlank()
            if (anki) front && back else front || back
        }
    }
    TextButton(
        enabled = exportable.isNotEmpty(),
        onClick = {
            snapshot = exportable
            save.launch(if (anki) "Lee-Anki.tsv" else "Lee-Obsidian.md")
        },
    ) {
        Text(stringResource(if (anki) R.string.to_anki else R.string.to_obsidian, exportable.size))
    }
}
