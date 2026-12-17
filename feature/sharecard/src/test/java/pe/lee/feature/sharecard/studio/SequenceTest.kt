package pe.lee.feature.sharecard.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.lee.feature.sharecard.domain.model.QuoteCard

class SequenceTest {
    @Test
    fun preservesTextAndSplitsOnlyBeyondTarget() {
        val quote = "á".repeat(179) + "📖"
        assertEquals(listOf(quote), slides(quote))
        assertEquals(listOf(quote, "f"), slides(quote + "f"))
        assertEquals(listOf("Lima", "Cusco"), slides("Lima\n---\nCusco"))
        assertTrue(slides("  ").isEmpty())
    }

    @Test
    fun quoteStaysFixedOnDifferentBackgrounds() {
        val card = Design("Cielo", "Autora", "Libro")
        val plan = Sequence(card, Output.MP4, backgrounds = listOf(1, 2, 4))
        assertEquals(3, plan.scenes)
        assertEquals(listOf(1, 2, 4), (0..2).map { plan.at(it).style })
        assertTrue((0..2).all { plan.at(it).quote == card.quote })
        assertEquals(24, groups.size)
        assertTrue(related("El mar").isNotEmpty())
    }

    @Test
    fun undoAndNewChangeDiscardFuture() {
        val history = Changes(QuoteCard("Texto", "Libro", "Autor"))
        val modified = history.original.copy(face = 2)
        history.add(modified)
        assertEquals(history.original, history.move(-1))
        assertEquals(modified, history.move(1))
        history.move(-1)
        val last = history.add(history.original.copy(style = 4))
        assertEquals(last, history.move(1))
    }
}
