package pe.lee.app.ui.library

import androidx.compose.material3.AlertDialog
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.Test
import pe.lee.app.data.local.BackupTarget
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.local.LocalBackupSnapshot

class BackupMatchSummaryTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun reviewCanReachLastTitleMatchWithoutShowingPrivateUris() {
        val books = List(100) { BookEntity(uri = "saved/$it", title = "Libro $it", format = "PDF", importedAt = 1) }
        val snapshot = LocalBackupSnapshot(books, emptyList(), emptyList())
        val archive = LocalBackupArchive(snapshot, emptyMap(), null)
        val targets = books.associate { it.uri to BackupTarget(it.id, "local/" + it.id) }
        val preview = LocalBackupPreview(archive, targets)
        compose.setContent {
            AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { BackupMatchSummary(preview) })
        }
        compose.onNodeWithTag("backup-match-summary").performScrollToNode(hasText("Libro 99 · PDF"))
        compose.onNodeWithText("Libro 99 · PDF").assertIsDisplayed()
        compose.onNodeWithText("saved/99", substring = true).assertDoesNotExist()
    }
}
