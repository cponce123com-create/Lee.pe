@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

internal fun editableText(value: String) = buildString {
    append("{\\rtf1\\ansi\\uc1 ")
    value.forEach { ch ->
        when (ch) {
            '\\', '{', '}' -> append("\\").append(ch)
            '\n' -> append("\\par\n")
            in ' '..'~' -> append(ch)
            else -> append("\\u").append(ch.code.toShort().toInt()).append('?')
        }
    }
    append('}')
}

private fun printDraft(text: String, stream: OutputStream) {
    val paint = TextPaint().apply { textSize = 13f }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, 515).build()
    val pdf = PdfDocument()
    try {
        var line = 0
        var number = 1
        while (line < layout.lineCount) {
            val top = layout.getLineTop(line)
            do {
                line++
            } while (line < layout.lineCount && layout.getLineBottom(line) - top <= 762)
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, number++).create())
            try {
                page.canvas.translate(40f, 40f - top)
                page.canvas.clipRect(0, top, 515, layout.getLineBottom(line - 1))
                layout.draw(page.canvas)
            } finally {
                pdf.finishPage(page)
            }
        }
        pdf.writeTo(stream)
    } finally {
        pdf.close()
    }
}

@Composable
internal fun ExportDraft(format: String, draft: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mime = when (format) {
        "pdf" -> "application/pdf"
        "rtf" -> "application/rtf"
        else -> "text/markdown"
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { stream ->
                            when (format) {
                                "pdf" -> printDraft(draft, stream)
                                "rtf" -> stream.write(editableText(draft).toByteArray())
                                else -> stream.write(draft.toByteArray())
                            }
                        }
                    }.isSuccess
                }
                if (!ok) Toast.makeText(context, R.string.lit_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    TextButton(onClick = { save.launch("Lee.pe.$format") }) { Text(format.uppercase()) }
}
