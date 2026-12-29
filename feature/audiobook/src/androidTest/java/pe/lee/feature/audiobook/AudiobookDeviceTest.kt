package pe.lee.feature.audiobook

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pe.lee.core.domain.audiobook.BookChapter
import pe.lee.core.domain.audiobook.BookParagraph
import pe.lee.core.domain.audiobook.NarrationScript
import pe.lee.core.domain.audiobook.ParagraphKind

@RunWith(AndroidJUnit4::class)
class AudiobookDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val project = AudiobookProject.of(context, "content://test/book")
    private val chapters = List(3) { number ->
        BookChapter("Capítulo ${number + 1}", List(4) { BookParagraph("Una frase de prueba con el tamaño justo, la número $it.") })
    }
    private val tone = ShortArray(VoiceEngine.SAMPLE_RATE) { (8000 * sin(2 * PI * 200 * it / VoiceEngine.SAMPLE_RATE)).toInt().toShort() }

    @Before
    fun prepare() {
        project.create(ProjectBook("Mi libro", "Autora", chapters), null)
        project.choose(ProjectChoices(VoiceCast(0, 1, null), setOf(0, 2)))
    }

    @After
    fun clean() {
        project.delete()
    }

    private fun maker(spoken: MutableList<String>, limit: Int = Int.MAX_VALUE) = AudiobookMaker(
        project = project,
        voiceNote = "Prueba",
        speak = { text, _, _ ->
            spoken += text
            tone
        },
        isActive = { spoken.size < limit },
        onProgress = { _, _ -> },
    )

    @Test
    fun resumesAnInterruptedNarrationWithoutRepeatingLines() {
        val expected = listOf(0, 2).flatMap { NarrationScript.of(chapters[it], oneVoice = true) }.map { it.text }
        val before = mutableListOf<String>()
        assertTrue(runCatching { maker(before, limit = 7).run() }.exceptionOrNull() is InterruptedException)
        assertTrue(project.chapterAudio(0).exists())
        assertFalse(project.result.exists())

        val after = mutableListOf<String>()
        val result = maker(after).run()

        assertEquals(expected, before + after)
        val data = MediaMetadataRetriever()
        data.setDataSource(result.path)
        val seconds = requireNotNull(data.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)).toLong() / 1000.0
        val pauses = listOf(0, 2).flatMap { NarrationScript.of(chapters[it], oneVoice = true) }.sumOf { it.pauseMs } / 1000.0
        assertEquals(expected.size + pauses, seconds, 1.0)
        data.release()
        assertTrue("Capítulo 3" in result.readBytes().toString(Charsets.UTF_8).substringAfterLast("chpl"))
    }

    @Test
    fun keepsRecordedChaptersUnlessTheVoiceChanges() {
        maker(mutableListOf()).run()
        project.choose(ProjectChoices(VoiceCast(0, 1, null), setOf(0)))
        assertTrue(project.chapterAudio(0).exists())
        assertFalse(project.result.exists())
        project.choose(ProjectChoices(VoiceCast(4, 1, null), setOf(0)))
        assertFalse(project.chapterAudio(0).exists())
        assertEquals(ProjectChoices(VoiceCast(4, 1, null), setOf(0)), project.choices())
        assertEquals(chapters, project.book()?.chapters)
    }

    @Test
    fun aCorrectedWordOnlyInvalidatesTheChaptersThatMentionIt() {
        val named = BookChapter("Capítulo 4", listOf(BookParagraph("Burthon llegó tarde a la cena.")))
        project.create(ProjectBook("Mi libro", null, chapters + named), null)
        val choices = ProjectChoices(VoiceCast(0, 1, null), setOf(0, 3))
        project.choose(choices)
        maker(mutableListOf()).run()
        project.choose(choices.copy(words = mapOf("burthon" to "burton")))
        assertTrue(project.chapterAudio(0).exists())
        assertFalse(project.chapterAudio(3).exists())
        assertFalse(project.result.exists())
    }

    /** Starting a foreground service with the wrong type closes the app on recent Android versions. */
    @Test
    fun theServiceStartsAndReportsMissingVoices() {
        assumeTrue(!VoicePack.isReady(context))
        ActivityScenario.launch<AudiobookActivity>(
            AudiobookActivity.intent(context, Uri.parse("content://test/book"), null, "Mi libro", "EPUB"),
        ).use {
            AudiobookService.start(context, project.id)
            val outcome = runBlocking {
                withTimeout(20_000) { AudiobookService.recording.first { it is Recording.Paused } }
            }
            assertEquals(Recording.Paused(project.id, failed = true), outcome)
        }
    }

    @Test
    fun readsAnEpub() = runBlocking {
        val file = File(context.cacheDir, "prueba.epub").also(::writeEpub)
        val book = BookTextReader.read(context, Uri.fromFile(file), pdf = false) {}
        assertEquals(listOf("El comienzo", "Capítulo 2"), book.chapters.map { it.title })
        assertEquals("Ana Ruiz", book.author)
        assertEquals(ParagraphKind.QUOTE, book.chapters[1].paragraphs.last().kind)
        file.delete()
        Unit
    }

    private fun writeEpub(file: File) = ZipOutputStream(file.outputStream()).use { zip ->
        fun entry(name: String, text: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.toByteArray())
            zip.closeEntry()
        }

        fun page(body: String) = "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">" +
            "<head><title>x</title></head><body>$body</body></html>"
        entry("mimetype", "application/epub+zip")
        entry(
            "META-INF/container.xml",
            "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles>" +
                "<rootfile full-path=\"OPS/book.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>",
        )
        entry(
            "OPS/book.opf",
            "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"id\">" +
                "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"id\">x</dc:identifier>" +
                "<dc:title>Libro</dc:title>" +
                "<dc:creator>Ana Ruiz</dc:creator><dc:language>es</dc:language></metadata><manifest>" +
                "<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>" +
                "<item id=\"a\" href=\"text/a.xhtml\" media-type=\"application/xhtml+xml\"/>" +
                "<item id=\"b\" href=\"text/b.xhtml\" media-type=\"application/xhtml+xml\"/></manifest>" +
                "<spine><itemref idref=\"a\"/><itemref idref=\"b\"/></spine></package>",
        )
        entry("OPS/nav.xhtml", page("<nav epub:type=\"toc\"><ol><li><a href=\"text/a.xhtml#x\">El comienzo</a></li></ol></nav>"))
        entry("OPS/text/a.xhtml", page("<p>Había una vez una casa.</p>"))
        entry("OPS/text/b.xhtml", page("<h1>Capítulo 2</h1><p>Abrió el sobre.</p><blockquote><p>Querida Inés:</p></blockquote>"))
    }

    /** Downloads 128 MB, so it only runs on request: `-e realVoices true`. */
    @Test
    fun narratesWithTheRealVoices() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("realVoices") == "true")
        VoicePack.download(context) {}
        assertTrue(VoicePack.isReady(context))
        val chapter = BookChapter(
            "Capítulo 2. El faro",
            listOf(
                BookParagraph("El faro llevaba tres inviernos apagado. Nadie subía ya la escalera, salvo el viento."),
                BookParagraph("—¿Trajiste las llaves? —preguntó Tomás."),
                BookParagraph("El barco salió temprano y volvió con las redes vacías.", ParagraphKind.QUOTE),
            ),
        )
        project.create(ProjectBook("Las voces reales", null, listOf(chapter)), null)
        project.choose(ProjectChoices(VoiceCast(VoicePack.DEFAULT_NARRATOR, VoicePack.DEFAULT_QUOTES, null), setOf(0)))
        val started = System.nanoTime()
        val result = VoiceEngine(context).use { engine ->
            AudiobookMaker(project, "Prueba", engine::speak, { true }) { _, _ -> }.run()
        }
        println("audiobook seconds of work: ${(System.nanoTime() - started) / 1e9}")
        val copy = File(context.getExternalFilesDir(null), "voces-reales.m4b")
        result.copyTo(copy, overwrite = true)
        assertTrue(copy.length() > 50_000)
    }
}
