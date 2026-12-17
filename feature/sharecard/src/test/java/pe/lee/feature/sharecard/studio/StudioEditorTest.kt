@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pe.lee.feature.sharecard.domain.model.QuoteCard

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioEditorTest {
    @get:Rule
    val compose = createComposeRule()

    private val card = QuoteCard("Luz de luna", "Noches", "Ana")

    @Test
    fun editorOpensAndReturnsToReader() {
        var closed = false
        compose.setContent { Studio(card) { closed = true } }
        compose.onNodeWithText("‹ Lee.pe Studio").performClick()
        assertTrue(closed)
    }

    @Test
    fun undoDropsOldestRevisionAndBranchesFromCursor() {
        val history = Changes(card)
        assertEquals("Ana · Noches", history.current.credits)
        repeat(61) { history.add(history.original.copy(quote = "🌙$it")) }
        assertEquals(3, history.current.count)
        assertEquals("🌙1", history.move(-100).quote)
        history.add(history.current)
        assertEquals("🌙2", history.move(1).quote)
        history.add(history.original)
        assertEquals(history.original, history.move(100))
    }

    @Test
    fun postersFitLongQuotesAndRejectBlankText() {
        val poster = Poster(RuntimeEnvironment.getApplication())
        val phrase = "Cada noche trae una luna nueva. ".repeat(6).take(180)
        val design = Design(phrase, "Ana", "Noches", highlight = "luna")
        assertEquals(180, design.count)
        repeat(5) { shape ->
            val sample = design.copy(shape = shape, brand = shape % 4, position = shape % 3, face = shape)
            val image = Bitmap.createBitmap(270, (270 / sample.ratio).toInt(), Bitmap.Config.ARGB_8888)
            try {
                assertTrue("shape=$shape", poster.draw(image, sample))
                assertFalse(poster.draw(image, sample.copy(quote = "", book = "", author = "")))
            } finally {
                image.recycle()
            }
        }
    }
}
