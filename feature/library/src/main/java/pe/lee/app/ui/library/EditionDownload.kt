package pe.lee.app.ui.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.app.data.local.BookEntity
import pe.lee.feature.library.R

private const val MAX_EDITION = 50 * 1024 * 1024
private const val PDF_HEADER = 5

internal fun copyEdition(input: InputStream, out: OutputStream, limit: Int = MAX_EDITION) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var available = limit
    while (true) {
        val count = input.read(buffer)
        if (count == -1) break
        require(count in 1..available)
        out.write(buffer, 0, count)
        available -= count
    }
    require(available < limit)
}

internal fun verifyEdition(file: File, format: String) {
    when (format) {
        "pdf" -> file.inputStream().use {
            val prefix = ByteArray(PDF_HEADER)
            require(it.read(prefix) == PDF_HEADER && prefix.decodeToString() == "%PDF-")
        }
        "epub" -> ZipFile(file).use { require(it.getEntry("META-INF/container.xml") != null) }
        else -> error("Invalid format")
    }
}

private fun storeEdition(context: Context, uri: Uri, id: String, title: String, format: String): BookEntity {
    require(uri.scheme == "content")
    val file = File.createTempFile("edition-", ".tmp", context.cacheDir)
    try {
        val mime = if (format == "pdf") "application/pdf" else "application/epub+zip"
        readRemote(editionUrl(id, format), mime) { input, _ -> file.outputStream().use { copyEdition(input, it) } }
        verifyEdition(file, format)
        val resolver = context.contentResolver
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        requireNotNull(resolver.openOutputStream(uri, "wt")).use { out -> file.inputStream().use { it.copyTo(out) } }
        return BookEntity(uri = uri.toString(), title = title, format = format.uppercase(), importedAt = System.currentTimeMillis())
    } finally {
        file.delete()
    }
}

@Composable
internal fun rememberEditionDownload(viewModel: LibraryViewModel, busy: (Boolean) -> Unit): (CatalogLink, String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var id by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var format by rememberSaveable { mutableStateOf("") }
    val receive: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            busy(true)
            scope.launch {
                try {
                    val book = withContext(Dispatchers.IO) { storeEdition(context, uri, id, title, format) }
                    viewModel.insertBook(book)
                    Toast.makeText(context, R.string.edition_added, Toast.LENGTH_SHORT).show()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.edition_error, Toast.LENGTH_LONG).show()
                } finally {
                    busy(false)
                }
            }
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf"), receive)
    val epub = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/epub+zip"), receive)
    return { entry, extension ->
        id = requireNotNull(entry.freeEdition)
        title = entry.title
        format = extension
        val launcher = if (extension == "pdf") pdf else epub
        launcher.launch("Lee-$id.$extension")
    }
}
