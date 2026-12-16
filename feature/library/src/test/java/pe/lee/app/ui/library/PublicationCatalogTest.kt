package pe.lee.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicationCatalogTest {
    private val rel = "http://opds-spec.org/acquisition"
    private val url = "https://books.example/a.epub"
    private val book = """
        {"metadata":{"title":{"en":"Tree","es":"Árbol"}},
         "links":[{"href":"$url","rel":["alternate","$rel/open-access"]}]}
    """.trimIndent()

    @Test
    fun mergesGroupsWithoutRepeatingLinksAndFiltersTitles() {
        val other = """{"metadata":{"title":"Río"},"links":[{"href":"$url?b","rel":"$rel"}]}"""
        val feed = """{"publications":[$book],"groups":[{"publications":[$book,$other]},{}]}"""
        val entries = parseCatalog("\uFEFF  $feed")
        assertEquals(listOf(CatalogLink("Árbol", url), CatalogLink("Río", "$url?b")), entries)
        assertEquals(entries, filterCatalog(entries, " "))
        assertEquals(entries.take(1), filterCatalog(entries, " ÁRB "))
        assertTrue(filterCatalog(entries, "sol").isEmpty())
    }

    @Test
    fun ignoresUnrelatedLinksAndInvalidPublications() {
        val links = """
            {"publications":[null,{},{"links":[{},
                {"href":"http://books.example/b","rel":"$rel"},
                {"href":"$url","rel":"$rel-other"},
                {"href":"$url","rel":false},
                {"href":"$url","rel":"$rel"}
            ]}]}
        """.trimIndent()
        assertEquals(listOf(CatalogLink("", url)), parseCatalog(links))
    }

    @Test
    fun rejectsExcessiveDepthTruncationAndExtraDocuments() {
        val feed = """{"publications":[$book]}"""
        val nested = """{"x":""" + "[".repeat(40) + "]".repeat(40) + "}"
        for (bad in listOf(nested, feed.dropLast(1), feed + feed, "{}", "{/*comment*/}", feed + "]")) {
            assertTrue(runCatching { parseCatalog(bad) }.isFailure)
        }
        val quoted = book.replace("Árbol", "Cita \\\"[libro]\\\" #1")
        assertEquals("Cita \"[libro]\" #1", parseCatalog("""{"publications":[$quoted]}""").single().title)
    }
}
