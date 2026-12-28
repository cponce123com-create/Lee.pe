package pe.lee.core.domain.audiobook

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Mp4ChaptersTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val tags = AudiobookTags("Mi libro", "Carlos", null, byteArrayOf(1, 2, 3))

    private fun box(type: String, body: ByteArray): ByteArray = ByteArrayOutputStream().also {
        DataOutputStream(it).run {
            writeInt(body.size + 8)
            writeBytes(type)
            write(body)
        }
    }.toByteArray()

    private fun file(vararg boxes: ByteArray): File = folder.newFile().apply { writeBytes(boxes.reduce(ByteArray::plus)) }

    @Test
    fun keepsTheAudioInPlaceAndMovesTheIndexToTheEnd() {
        val start = box("ftyp", ByteArray(8))
        val index = box("moov", box("mvhd", ByteArray(20)) + box("udta", "viejo".toByteArray()))
        val audio = box("mdat", ByteArray(500) { it.toByte() })
        val media = file(start, index, audio)

        Mp4Chapters.write(media, listOf(ChapterMark(0, "Prólogo"), ChapterMark(61_000, "Capítulo 1")), tags)

        val bytes = media.readBytes()
        val text = bytes.toString(Charsets.ISO_8859_1)
        val from = start.size + index.size
        assertArrayEquals(audio, bytes.copyOfRange(from, from + audio.size))
        assertEquals("free", text.substring(start.size + 4, start.size + 8))
        assertEquals("moov", text.substring(from + audio.size + 4, from + audio.size + 8))
        assertTrue("viejo" !in text.substring(from))
        assertTrue(listOf("mvhd", "chpl", "ilst", "covr", "©nam").all { it in text.substring(from) })
        assertTrue("Capítulo 1" in bytes.toString(Charsets.UTF_8))
    }

    @Test
    fun shortensLongTitlesWithoutBreakingLetters() {
        val media = file(box("moov", box("mvhd", ByteArray(4))))
        Mp4Chapters.write(
            media,
            List(300) {
                ChapterMark(it * 1000L, "ñ".repeat(200))
            },
            tags.copy(author = null, cover = null, comment = "Voz de IA"),
        )
        assertTrue('\uFFFD' !in media.readBytes().toString(Charsets.UTF_8).substringAfter("chpl").drop(20).take(100))
    }

    @Test
    fun rejectsFilesWithoutAValidIndex() {
        assertThrows(IOException::class.java) { Mp4Chapters.write(file(box("mdat", ByteArray(4))), emptyList(), tags) }
        assertThrows(IOException::class.java) { Mp4Chapters.write(file(byteArrayOf(0, 0, 9, 9, 1, 1, 1, 1)), emptyList(), tags) }
        assertThrows(IOException::class.java) { Mp4Chapters.write(file(box("moov", ByteArray(12))), emptyList(), tags) }
    }
}
