package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCatalogTest {
    @Test
    fun fictionBookOnlyIncludesBodyAndPreservesInlineText() {
        val fb2 = """<FictionBook><description>hidden</description><body><p>Un <emphasis>sol</emphasis></p></body></FictionBook>"""
        assertEquals("Un sol", fictionText(fb2).trim())
        assertTrue(runCatching { fictionText("<!DOCTYPE FictionBook>$fb2") }.isFailure)
        assertTrue(runCatching { fictionText("<FictionBook><body>") }.isFailure)
        assertTrue(runCatching { fictionText("<FictionBook><body><p>texto</p></body>") }.isFailure)
        assertEquals("Un sol", fictionText("$fb2\n").trim())
    }

    @Test
    fun acquisitionLinksBelongToTheEntryAndIgnoreNonHttps() {
        val feed = """
            <feed xmlns="http://www.w3.org/2005/Atom">
                <entry>
                    <link rel="http://opds-spec.org/acquisition/open-access" href="https://books.example/a"/>
                    <title>Libro A</title>
                </entry>
                <entry>
                    <title>Libro B</title>
                    <link rel="http://opds-spec.org/acquisition" href="http://books.example/b"/>
                </entry>
            </feed>
        """.trimIndent()
        assertEquals(listOf(CatalogLink("Libro A", "https://books.example/a")), catalogLinks(feed))
        assertTrue(runCatching { catalogLinks(feed.substringBefore("</feed>")) }.isFailure)
        assertTrue(runCatching { catalogLinks("<feed/>") }.isFailure)
    }
}
