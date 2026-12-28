package pe.lee.core.domain.audiobook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTextTest {
    private val body = "Una frase cualquiera de la historia. ".repeat(10).trim()

    @Test
    fun readsParagraphsHeadingsQuotesAndBreaks() {
        val page = """
            <?xml version="1.0"?><!DOCTYPE html><html><head><title>No leer</title><style>p{}</style></head><body>
            <h1>Cap&iacute;tulo 2</h1><!-- nota --><p class="first">Las f&#225;bricas<br/>eran de <i>ladrillo</i>.<sup>3</sup></p>
            <p>* * *</p><blockquote><p>Querida Inés:</p></blockquote><div class="carta">Aqu&#xed; llueve.</div><hr/><p>Cerró la puerta&hellip;</p>
            </body></html>
        """.trimIndent()

        assertEquals(
            listOf(
                BookParagraph("Capítulo 2", ParagraphKind.HEADING),
                BookParagraph("Las fábricas eran de ladrillo."),
                BookParagraph("", ParagraphKind.BREAK),
                BookParagraph("Querida Inés:", ParagraphKind.QUOTE),
                BookParagraph("Aquí llueve.", ParagraphKind.QUOTE),
                BookParagraph("", ParagraphKind.BREAK),
                BookParagraph("Cerró la puerta…"),
            ),
            XhtmlText.paragraphs(page),
        )
    }

    @Test
    fun toleratesUnbalancedMarkupAndUnknownEntities() {
        val paragraphs = XhtmlText.paragraphs("<p>Uno<p>Dos <b>tres</p></em><p>R&D &raro; &#99999999;<![CDATA[ x < y ]]>")
        assertEquals(listOf("Uno", "Dos tres", "R&D &raro; &#99999999; x < y"), paragraphs.map { it.text })
        assertTrue(XhtmlText.paragraphs("").isEmpty())
    }

    @Test
    fun joinsFilesOfOneChapterAndSplitsLongDocuments() {
        val documents = listOf(
            BookDocument("Prólogo", listOf(BookParagraph(body))),
            BookDocument(null, listOf(BookParagraph("Sigue el prólogo."))),
            BookDocument(
                null,
                listOf(
                    BookParagraph("PARTE I", ParagraphKind.HEADING),
                    BookParagraph("Capítulo 1.", ParagraphKind.HEADING),
                    BookParagraph(body),
                    BookParagraph("Capítulo 2", ParagraphKind.HEADING),
                    BookParagraph(body),
                ),
            ),
        )

        val chapters = BookChapters.from(documents) { "Sección $it" }

        assertEquals(listOf("Prólogo", "PARTE I. Capítulo 1", "Capítulo 2"), chapters.map { it.title })
        assertEquals(2, chapters.first().paragraphs.size)
        assertTrue(chapters.all { it.isNarrative })
        assertTrue(chapters.first().estimatedSeconds in 20..40)
    }

    @Test
    fun leavesIndexAndShortPagesOutByDefault() {
        assertFalse(BookChapter("Índice", listOf(BookParagraph(body))).isNarrative)
        assertFalse(BookChapter("Dedicatoria", listOf(BookParagraph("A mi madre."))).isNarrative)
        assertEquals(
            "Sección 1",
            BookChapters.from(listOf(BookDocument(null, listOf(BookParagraph("Hola"))))) {
                "Sección $it"
            }.single().title,
        )
    }

    @Test
    fun rebuildsPdfParagraphsWithoutFoliosOrRunningHeads() {
        val pages = (1..4).map { page ->
            listOf(
                "El faro de los inviernos $page",
                "Historia número ${"i".repeat(page)}: las tardes eran de pesca y nadie más usaba la sema-",
                "na, porque así lo habían decidido.",
                "—Las redes son nuestras, Joaquín, y no quiero volver a encontrarlas",
                "en el muelle ${"a".repeat(page)}.",
                "$page",
            ).joinToString("\n")
        }

        val document = PdfText.document(listOf("Capítulo 1\n* * *") + pages)

        assertEquals(ParagraphKind.HEADING, document.paragraphs[0].kind)
        assertEquals(ParagraphKind.BREAK, document.paragraphs[1].kind)
        assertEquals(
            "Historia número i: las tardes eran de pesca y nadie más usaba la semana, porque así lo habían decidido.",
            document.paragraphs[2].text,
        )
        assertEquals("—Las redes son nuestras, Joaquín, y no quiero volver a encontrarlas en el muelle a.", document.paragraphs[3].text)
        assertEquals(10, document.paragraphs.size)
        assertTrue(PdfText.document(emptyList()).paragraphs.isEmpty())
    }
}
