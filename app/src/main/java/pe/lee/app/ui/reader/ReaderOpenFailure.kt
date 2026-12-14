package pe.lee.app.ui.reader

import android.system.ErrnoException
import android.system.OsConstants
import java.io.FileNotFoundException
import java.io.IOException
import pe.lee.app.R
import pe.lee.core.domain.StorageException

private const val MAX_CAUSES = 16

/** Providers and publication openers can wrap the underlying storage exception. */
internal fun readerOpenFailureMessage(error: Throwable): Int {
    val causes = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList()
    return when {
        causes.any { it is SecurityException } -> R.string.epub_permission_lost
        causes.any { it is FileNotFoundException } -> R.string.epub_file_unavailable
        causes.any { it is IOException } -> R.string.epub_storage_read_failed
        else -> R.string.epub_open_failed
    }
}

internal fun pdfOpenFailureMessage(error: Throwable): Int {
    val causes = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList()
    return when {
        causes.any { it is SecurityException } -> R.string.epub_permission_lost
        causes.any(::isOutOfSpace) -> R.string.pdf_open_no_space
        causes.any { it is FileNotFoundException } -> R.string.epub_file_unavailable
        causes.any { it is StorageException } -> R.string.pdf_open_read_failed
        else -> R.string.pdf_open_failed
    }
}

private fun isOutOfSpace(error: Throwable): Boolean = when (error) {
    is StorageException -> error.reason == StorageException.Reason.INSUFFICIENT_SPACE
    is ErrnoException -> error.errno == OsConstants.ENOSPC
    else -> false
}
