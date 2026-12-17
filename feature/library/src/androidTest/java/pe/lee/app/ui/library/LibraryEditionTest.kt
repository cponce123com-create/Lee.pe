package pe.lee.app.ui.library

import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import pe.lee.feature.library.R

class LibraryEditionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun largeShelfPreservesActiveBookAndStableTies() {
        val seed = LocalBook("0", Uri.EMPTY, "Libro", "TXT", false, 0L, null, 0f, null, null)
        val shelf = List(10_000) { index -> seed.copy(id = index.toString(), importedAt = index / 2L) }
        val active = seed.copy(id = "reading", lastOpenedAt = 1L, readProgress = .75f)
        val recent = homeSelection(shelf.drop(1) + active)
        assertEquals(listOf("reading", "9998", "9999", "9996"), recent.map { it.id })
        assertEquals("9998", homeSelection(shelf).first().id)
    }

    @Test
    fun resumeGridAndSavedBooksUseTheExpectedSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = LocalBook("one", Uri.EMPTY, "Andes", "TXT", false, 10L, 20L, .42f, null, null)
        val saved = first.copy(id = "two", title = "Mar", isFavorite = true, lastOpenedAt = null, readProgress = 0f)
        val books = listOf(first, saved)
        val tab = mutableStateOf(Edition.HOME)
        val query = mutableStateOf("")
        var opened: String? = null
        compose.setContent {
            LibraryEdition(
                page = tab.value,
                books = books,
                catalog = books,
                search = false,
                query = query,
                sort = LibrarySortMode.LAST_READ,
                sortBy = {},
                select = { tab.value = it },
                notebook = { tab.value = Edition.NOTES },
                notes = { Text("Notas de prueba") },
                action = { book, action -> if (action == LibraryBookAction.OPEN) opened = book.id },
                saving = null,
                header = {},
                addBook = {},
            )
        }
        val resume = context.getString(R.string.edition_resume)
        compose.waitUntil(5000L) { compose.onAllNodesWithText(resume).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(resume).performClick()
        compose.runOnIdle { assertEquals("one", opened) }
        compose.onNodeWithText(context.getString(R.string.edition_shelf)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.edition_list)).performClick()
        compose.onNodeWithText("42%").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.edition_saved)).performClick()
        compose.onNodeWithContentDescription("Mar").performClick()
        compose.runOnIdle { assertEquals("two", opened) }
        compose.onNodeWithText("0%").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.edition_notes)).performClick()
        compose.onNodeWithText("Notas de prueba").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.edition_home)).performClick()
        compose.onNodeWithText(resume).assertIsDisplayed()
    }
}
