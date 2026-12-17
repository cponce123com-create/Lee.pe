@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile

private fun OutputStream.le(value: Int, bytes: Int = 2) {
    repeat(bytes) { write(value ushr (it * 8)) }
}

private fun OutputStream.tag(value: String) = write(value.toByteArray(Charsets.US_ASCII))

internal fun animation(file: File, plan: Sequence, frames: Frames, report: (Int) -> Unit) {
    val gif = plan.output == Output.GIF
    val count = if (plan.effect == 0) plan.scenes else minOf(80, plan.seconds * 4)
    val delay = plan.seconds * 1000 / count
    file.outputStream().buffered().use { stream ->
        if (gif) stream.gifHeader(plan) else stream.webpHeader(plan)
        repeat(count) { i ->
            report(i * 100 / count)
            val bitmap = frames.render((i + .01f) / count)
            if (gif) stream.gifFrame(bitmap, delay) else stream.webpFrame(bitmap, delay)
        }
        if (gif) stream.write(59)
    }
    if (!gif) {
        RandomAccessFile(file, "rw").use {
            it.seek(4)
            it.writeInt(Integer.reverseBytes((it.length() - 8).toInt()))
        }
    }
}

private fun OutputStream.webpHeader(plan: Sequence) {
    tag("RIFF")
    le(0, 4)
    tag("WEBPVP8X")
    le(10, 4)
    le(2, 4)
    le(plan.width - 1, 3)
    le(plan.height - 1, 3)
    tag("ANIM")
    le(6, 4)
    le(0, 6)
}

private fun OutputStream.webpFrame(bitmap: Bitmap, delay: Int) {
    val bytes = ByteArrayOutputStream().use {
        check(bitmap.compress(Bitmap.CompressFormat.WEBP, 86, it))
        it.toByteArray()
    }
    var offset = 12
    while (offset + 8 <= bytes.size && String(bytes, offset, 4, Charsets.US_ASCII) !in listOf("VP8 ", "VP8L")) {
        val size = java.nio.ByteBuffer.wrap(bytes, offset + 4, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
        offset += 8 + size + size % 2
    }
    check(offset + 8 <= bytes.size)
    tag("ANMF")
    le(16 + bytes.size - offset, 4)
    le(0, 6)
    le(bitmap.width - 1, 3)
    le(bitmap.height - 1, 3)
    le(delay, 3)
    write(2)
    write(bytes, offset, bytes.size - offset)
}

private fun OutputStream.gifHeader(plan: Sequence) {
    tag("GIF89a")
    le(plan.width)
    le(plan.height)
    le(247, 3)
    repeat(256) {
        write((it shr 5) * 255 / 7)
        write((it shr 2 and 7) * 255 / 7)
        write((it and 3) * 85)
    }
    write(byteArrayOf(33, -1, 11))
    tag("NETSCAPE2.0")
    write(byteArrayOf(3, 1, 0, 0, 0))
}

private fun OutputStream.gifFrame(bitmap: Bitmap, delay: Int) {
    write(byteArrayOf(33, -7, 4, 4))
    le(delay / 10)
    le(0)
    write(44)
    le(0, 4)
    le(bitmap.width)
    le(bitmap.height)
    write(0)
    write(8)
    val row = IntArray(bitmap.width)
    val codes = GifCodes(this)
    for (y in 0 until bitmap.height) {
        bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
        for (color in row) codes.add((color shr 16 and 224) or (color shr 11 and 28) or (color shr 6 and 3))
    }
    codes.finish()
}

private class GifCodes(val stream: OutputStream) {
    private var bits = 0
    private var buffer = 0
    private var count = 0
    private val block = ByteArrayOutputStream()

    fun add(value: Int) {
        if (count++ % 240 == 0) code(256)
        code(value)
    }

    private fun code(value: Int) {
        buffer = buffer or (value shl bits)
        bits += 9
        while (bits >= 8) {
            block.write(buffer)
            if (block.size() == 255) flush()
            buffer = buffer ushr 8
            bits -= 8
        }
    }

    private fun flush() {
        stream.write(block.size())
        block.writeTo(stream)
        block.reset()
    }

    fun finish() {
        code(257)
        if (bits > 0) block.write(buffer)
        if (block.size() > 0) flush()
        stream.write(0)
    }
}
