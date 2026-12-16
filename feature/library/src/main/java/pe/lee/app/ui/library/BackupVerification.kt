package pe.lee.app.ui.library

import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

internal fun automaticBackupDue(last: Long, now: Long): Boolean = last <= 0L || now < last || now - last >= TimeUnit.DAYS.toMillis(1)

internal fun verifyBackupCopy(expected: ByteArray, source: InputStream) {
    source.use {
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        var offset = 0
        while (offset < expected.size) {
            val count = it.read(chunk, 0, minOf(chunk.size, expected.size - offset))
            if (count <= 0) throw IOException("Incomplete backup")
            verifyChunk(expected, offset, chunk, count)
            offset += count
        }
        if (it.read() != -1) throw IOException("Unexpected trailing data")
    }
}

private fun verifyChunk(expected: ByteArray, offset: Int, chunk: ByteArray, count: Int) {
    for (index in 0 until count) {
        if (chunk[index] != expected[offset + index]) throw IOException("Backup mismatch")
    }
}
