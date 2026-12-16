package pe.lee.app.ui.library

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.lee.feature.library.R

private const val MAX_DIMENSION = 32768
private const val TARGET_DIMENSION = 2048

private fun comicImage(bytes: ByteArray): ImageBitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    require(options.outWidth in 1..MAX_DIMENSION && options.outHeight in 1..MAX_DIMENSION)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > TARGET_DIMENSION) {
        options.inSampleSize *= 2
    }
    return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)).asImageBitmap()
}

@Composable
internal fun rememberOpenComic(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var comic by remember { mutableStateOf<ComicArchive?>(null) }
    var loading by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content" && !loading) {
            loading = true
            scope.launch {
                var pending: ComicArchive? = null
                try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openInputStream(uri)).use {
                            pending = openComic(it, context.cacheDir)
                        }
                    }
                    comic = pending
                    pending = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.comic_error, Toast.LENGTH_LONG).show()
                } finally {
                    pending?.file?.delete()
                    loading = false
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { comic?.file?.delete() }
    }
    if (loading) CircularProgressIndicator()
    comic?.let { book ->
        ComicDialog(book) {
            comic = null
            book.file.delete()
        }
    }
    return { picker.launch(arrayOf("application/vnd.comicbook+zip", "application/zip", "application/x-cbz", "application/octet-stream")) }
}

@Composable
private fun ComicDialog(book: ComicArchive, close: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var image by remember(index) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(index) { mutableStateOf(false) }
    val page = index
    LaunchedEffect(page) {
        try {
            image = withContext(Dispatchers.IO) { comicImage(book.page(page)) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = close) { Text(stringResource(R.string.action_close)) }
                val label = stringResource(R.string.comic_page, index + 1, book.pages.size)
                Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
                val bitmap = image
                androidx.compose.foundation.layout.Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        failed -> Text(stringResource(R.string.comic_bad_page))
                        bitmap == null -> CircularProgressIndicator()
                        else -> Image(bitmap, contentDescription = label, modifier = Modifier.fillMaxSize())
                    }
                }
                Row {
                    TextButton(onClick = { index-- }, enabled = index > 0) { Text(stringResource(R.string.comic_previous)) }
                    TextButton(onClick = { index++ }, enabled = index < book.pages.lastIndex) { Text(stringResource(R.string.comic_next)) }
                }
            }
        }
    }
}
