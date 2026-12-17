package pe.lee.app.ui.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val slug = Regex("""[\p{Ll}\d]+(?:[-_][\p{Ll}\d]+){2,}""")
private val separators = Regex("""[-_]+""")
private val authorDivider = Regex("""\s+[-–—]\s+""")

internal fun bookIdentity(stored: String, file: String?, title: String?, author: String?): Pair<String, String?> {
    val raw = stored.trim()
    val original = file?.substringBeforeLast('.')?.trim()
    val automatic = raw == original || (original == null && slug.matches(raw))
    val pieces = raw.split(authorDivider, limit = 2)
    val creator = author?.takeIf { it.isNotBlank() }
    val metadata = title?.trim()?.takeUnless { it.isBlank() || it.equals("untitled", true) }
    val fallback = if (automatic && slug.matches(raw)) raw.replace(separators, " ").replaceFirstChar { it.titlecase() } else raw
    val display = when {
        automatic && metadata != null -> metadata
        creator != null && pieces.getOrNull(1).equals(creator, true) -> pieces.first()
        else -> fallback
    }
    return display to creator
}

private fun originalName(context: Context, uri: Uri): String? = try {
    if (uri.scheme == "file") {
        uri.lastPathSegment
    } else {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst() && it.columnCount > 0) it.getString(0) else null
        }
    }
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
} catch (_: android.database.SQLException) {
    null
}

@Composable
internal fun displayDetails(book: LocalBook): Pair<String, String?> {
    val context = LocalContext.current.applicationContext
    val source = book.offlineCopyUri ?: book.uri
    return key(book.uri, source, book.title) {
        val identity by produceState<Pair<String, String?>>(book.title to null) {
            if (book.format == "EPUB") {
                value = withContext(Dispatchers.IO) {
                    val data = localEpubDetails(context, source)
                    val name = originalName(context, book.uri)
                    bookIdentity(book.title, name, data?.title, data?.author)
                }
            }
        }
        identity
    }
}

@Composable
internal fun BookTitle(book: LocalBook, featured: Boolean = false) {
    val (title, author) = displayDetails(book)
    Text(
        title,
        fontFamily = FontFamily.Serif,
        fontSize = if (featured) 23.sp else 19.sp,
        lineHeight = if (featured) 27.sp else 23.sp,
        fontWeight = if (featured) FontWeight.Bold else FontWeight.Normal,
        maxLines = if (featured) 5 else 3,
        overflow = TextOverflow.Ellipsis,
    )
    val subtitle = author ?: book.collectionNames.firstOrNull()
    if (subtitle != null) {
        Text(subtitle, fontStyle = FontStyle.Italic, fontFamily = FontFamily.Serif, fontSize = 16.sp, maxLines = 2)
    }
}

@Composable
internal fun GridTitle(title: String, modifier: Modifier) {
    Text(
        title,
        modifier = modifier,
        fontFamily = FontFamily.Serif,
        fontSize = 15.sp,
        lineHeight = 19.sp,
        minLines = 2,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}
