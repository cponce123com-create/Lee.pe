package pe.lee.app.ui.reader

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import pe.lee.app.R
import pe.lee.core.domain.StorageException

/** Copies abandoned by a killed process are removed before the next open. */
private const val STALE_COPY_AGE_MS = 7L * 24L * 60L * 60L * 1000L

private fun purgeStaleCopies(context: Context) {
    val cutoff = System.currentTimeMillis() - STALE_COPY_AGE_MS
    context.cacheDir?.listFiles { file ->
        file.isFile &&
            file.name.startsWith("lee-pe-") &&
            file.name.endsWith(".pdf") &&
            file.lastModified() < cutoff
    }?.forEach { stale -> runCatching { stale.delete() } }
}

internal class PdfHandle(val renderer: PdfRenderer, val cachedCopy: File?) : AutoCloseable {
    override fun close() {
        try {
            renderer.close()
        } finally {
            cachedCopy?.delete()
        }
    }
}

internal suspend fun openReaderPdf(context: Context, uri: Uri, offline: Uri?): PdfHandle =
    openReaderResource(uri, offline, PdfHandle::close) { source ->
        if (source != uri && source.scheme == "file") {
            val path = source.path ?: throw IOException(context.getString(R.string.pdf_open_read_failed))
            if (!hasPdfHeader(File(path))) throw IOException(context.getString(R.string.pdf_open_failed))
        }
        openPdf(context, source)
    }

// Avoid passing incomplete offline copies to the native renderer. Accept leading bytes before the header.
private const val PDF_HEADER_WINDOW = 1024

internal fun hasPdfHeader(file: File): Boolean = file.inputStream().use { input ->
    val prefix = ByteArray(PDF_HEADER_WINDOW)
    val length = input.read(prefix)
    length > 0 && String(prefix, 0, length, Charsets.ISO_8859_1).contains("%PDF-")
}

private suspend fun openPdf(context: Context, uri: Uri): PdfHandle {
    purgeStaleCopies(context)
    val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
        ?: throw IOException(context.getString(R.string.pdf_open_provider_failed))
    val sourceSizeBytes = runCatching { descriptor.statSize }.getOrDefault(-1L)
    return try {
        PdfHandle(openRenderer(descriptor), null)
    } catch (_: IllegalArgumentException) {
        // A non-seekable provider needs a private, seekable file.
        openSeekableCopy(context, uri, sourceSizeBytes)
    }
}

private fun openRenderer(descriptor: ParcelFileDescriptor): PdfRenderer {
    var transferred = false
    return try {
        PdfRenderer(descriptor).also { transferred = true }
    } finally {
        if (!transferred) runCatching { descriptor.close() }
    }
}

private suspend fun openSeekableCopy(context: Context, uri: Uri, sourceSizeBytes: Long): PdfHandle {
    val copy = File.createTempFile("lee-pe-", ".pdf", context.cacheDir)
    var transferred = false
    return try {
        val availableBytes = StatFs(context.cacheDir.path).availableBytes
        if (sourceSizeBytes > 0L && sourceSizeBytes > availableBytes) {
            throw StorageException(StorageException.Reason.INSUFFICIENT_SPACE)
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            copy.outputStream().use { output ->
                copyPdfBytes(input, output, availableBytes)
            }
        } ?: throw IOException(context.getString(R.string.pdf_open_read_failed))
        coroutineContext.ensureActive()
        val descriptor = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)
        PdfHandle(openRenderer(descriptor), copy).also { transferred = true }
    } finally {
        if (!transferred) copy.delete()
    }
}

internal suspend fun copyPdfBytes(input: InputStream, output: OutputStream, availableBytes: Long) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var remaining = availableBytes
    while (true) {
        coroutineContext.ensureActive()
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) throw StorageException(StorageException.Reason.SOURCE_UNAVAILABLE)
        if (count > remaining) throw StorageException(StorageException.Reason.INSUFFICIENT_SPACE)
        output.write(buffer, 0, count)
        remaining -= count
    }
}
