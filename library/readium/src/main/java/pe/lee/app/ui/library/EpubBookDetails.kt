package pe.lee.app.ui.library

import android.content.Context
import android.net.Uri
import org.readium.r2.shared.publication.Metadata

data class EpubBookDetails(val title: String?, val author: String?)

private const val MAX_FIELD = 500
private const val MAX_CREATORS = 6
private val spaces = Regex("""\s+""")

private fun String.cleanField() = take(MAX_FIELD).replace(spaces, " ").trim().takeIf { it.isNotEmpty() }

internal fun epubBookDetails(metadata: Metadata): EpubBookDetails {
    val names = metadata.authors.take(MAX_CREATORS).mapNotNull { it.localizedName.string.cleanField() }.distinct()
    return EpubBookDetails(metadata.localizedTitle?.string?.cleanField(), names.joinToString(", ").cleanField())
}

/** Uses the same local Readium parse and per-URI lock as LocalEpubCover. */
suspend fun localEpubDetails(context: Context, source: Uri): EpubBookDetails? =
    EpubCoverCache.details(context.applicationContext, source)
