package pe.lee.feature.audiobook

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import pe.lee.core.domain.audiobook.BookChapter
import pe.lee.core.domain.audiobook.BookParagraph
import pe.lee.core.domain.audiobook.NarrationRole
import pe.lee.core.domain.audiobook.ParagraphKind

class ProjectJsonTest {
    @Test
    fun restoresTheBookAndTheChoices() {
        val chapter = BookChapter("Uno", listOf(BookParagraph("—Hola «tú»"), BookParagraph("", ParagraphKind.BREAK)))
        listOf(ProjectBook("Título", null, listOf(chapter)), ProjectBook("Título", "Autora", emptyList())).forEach { book ->
            assertEquals(book, ProjectJson.book(JSONObject(ProjectJson.of(book).toString())))
        }
        listOf(null, 6).forEach { dialogue ->
            val choices = ProjectChoices(VoiceCast(5, 3, dialogue), setOf(4, 1), mapOf("o'connor" to "okónor"))
            assertEquals(choices, ProjectJson.choices(JSONObject(ProjectJson.of(choices).toString())))
        }
    }

    @Test
    fun projectsWithoutCorrectionsStillOpen() {
        val saved = JSONObject("""{"narrator":5,"quotes":3,"dialogue":-1,"selected":[0]}""")
        assertEquals(ProjectChoices(VoiceCast(5, 3, null), setOf(0)), ProjectJson.choices(saved))
    }

    @Test
    fun dialogueUsesTheNarratorUnlessItHasItsOwnVoice() {
        assertEquals(listOf(5, 5, 3), NarrationRole.entries.map(VoiceCast(narrator = 5, quotes = 3, dialogue = null)::voice))
        assertEquals(7, VoiceCast(narrator = 5, quotes = 3, dialogue = 7).voice(NarrationRole.DIALOGUE))
    }
}
