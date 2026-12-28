package pe.lee.core.domain.audiobook

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

data class ChapterMark(val startMs: Long, val title: String)

data class AudiobookTags(val title: String, val author: String?, val comment: String?, val cover: ByteArray?)

/**
 * Adds chapters, title and cover to an MP4 file, turning it into an M4B audiobook.
 *
 * The new `moov` box goes at the end and the old one becomes free space, so the audio offsets stay valid wherever the
 * encoder put its index.
 */
object Mp4Chapters {
    private const val HEADER = 8
    private const val WIDE_HEADER = 16
    private const val MAX_INDEX = 64L * 1024 * 1024
    private const val MAX_CHAPTERS = 255
    private const val MAX_TITLE_BYTES = 255
    private const val TICKS_PER_MS = 10_000L
    private const val CHAPTER_VERSION = 0x01000000
    private const val TYPE_TEXT = 1
    private const val TYPE_JPEG = 13
    private const val HANDLER_PADDING = 9
    private const val COPYRIGHT_SIGN = 0xA9

    private class Box(val type: String, val start: Long, val size: Long)

    fun write(file: File, chapters: List<ChapterMark>, tags: AudiobookTags) = RandomAccessFile(file, "rw").use { media ->
        val index = boxes(media).firstOrNull { it.type == "moov" } ?: throw IOException("MP4 index is missing")
        if (index.size > MAX_INDEX) throw IOException("MP4 index is too large")
        val content = ByteArray((index.size - HEADER).toInt())
        media.seek(index.start + HEADER)
        media.readFully(content)
        val updated = box("moov", withoutUserData(content), box("udta", chapterList(chapters), metadata(tags)))
        media.seek(media.length())
        media.write(updated)
        // Last step: a process killed before this point leaves the original file playable.
        media.seek(index.start + Int.SIZE_BYTES)
        media.write("free".toByteArray(Charsets.ISO_8859_1))
    }

    private fun boxes(media: RandomAccessFile): List<Box> {
        val result = mutableListOf<Box>()
        var position = 0L
        while (position + HEADER <= media.length()) {
            media.seek(position)
            val short = media.readInt().toLong() and UInt.MAX_VALUE.toLong()
            val type = ByteArray(Int.SIZE_BYTES).also(media::readFully).toString(Charsets.ISO_8859_1)
            val size = when (short) {
                0L -> media.length() - position
                1L -> media.readLong()
                else -> short
            }
            if (size < (if (short == 1L) WIDE_HEADER else HEADER) || position + size > media.length()) throw IOException("Invalid MP4 box")
            result += Box(type, position, size)
            position += size
        }
        return result
    }

    private fun withoutUserData(content: ByteArray): ByteArray {
        val kept = ByteArrayOutputStream(content.size)
        val buffer = java.nio.ByteBuffer.wrap(content)
        while (buffer.remaining() >= HEADER) {
            val start = buffer.position()
            val size = buffer.getInt(start)
            if (size < HEADER || size > buffer.remaining()) throw IOException("Invalid MP4 index")
            val type = String(content, start + Int.SIZE_BYTES, Int.SIZE_BYTES, Charsets.ISO_8859_1)
            if (type != "udta") kept.write(content, start, size)
            buffer.position(start + size)
        }
        return kept.toByteArray()
    }

    private fun chapterList(chapters: List<ChapterMark>): ByteArray = box("chpl") {
        val marks = chapters.take(MAX_CHAPTERS)
        writeInt(CHAPTER_VERSION)
        writeInt(0)
        writeByte(marks.size)
        marks.forEach { mark ->
            val title = shorten(mark.title)
            writeLong(mark.startMs * TICKS_PER_MS)
            writeByte(title.size)
            write(title)
        }
    }

    private fun shorten(title: String): ByteArray {
        var text = title
        while (text.toByteArray().size > MAX_TITLE_BYTES) text = text.dropLast(1)
        return text.toByteArray()
    }

    private fun metadata(tags: AudiobookTags): ByteArray {
        val items = listOfNotNull(
            text("nam", tags.title),
            text("alb", tags.title),
            tags.author?.let { text("ART", it) },
            tags.comment?.let { text("cmt", it) },
            tags.cover?.let { box("covr", data(TYPE_JPEG, it)) },
        )
        val handler = box("hdlr") {
            writeInt(0)
            writeInt(0)
            writeBytes("mdirappl")
            write(ByteArray(HANDLER_PADDING))
        }
        return box("meta", ByteArray(Int.SIZE_BYTES), handler, box("ilst", *items.toTypedArray()))
    }

    private fun text(name: String, value: String): ByteArray = box(COPYRIGHT_SIGN.toChar() + name, data(TYPE_TEXT, value.toByteArray()))

    private fun data(type: Int, value: ByteArray): ByteArray = box("data") {
        writeInt(type)
        writeInt(0)
        write(value)
    }

    private fun box(type: String, vararg contents: ByteArray): ByteArray = box(type) { contents.forEach(::write) }

    private fun box(type: String, fill: DataOutputStream.() -> Unit): ByteArray {
        val body = ByteArrayOutputStream().also { DataOutputStream(it).use(fill) }.toByteArray()
        val result = ByteArrayOutputStream(body.size + HEADER)
        DataOutputStream(result).use {
            it.writeInt(body.size + HEADER)
            it.write(type.toByteArray(Charsets.ISO_8859_1))
            it.write(body)
        }
        return result.toByteArray()
    }
}
