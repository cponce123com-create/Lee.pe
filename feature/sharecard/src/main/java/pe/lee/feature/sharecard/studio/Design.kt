@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import pe.lee.feature.sharecard.domain.model.QuoteCard

internal data class Design(
    val quote: String,
    val author: String,
    val book: String,
    val highlight: String = "",
    val style: Int = 0,
    val photo: String = "",
    val face: Int = 0,
    val shape: Int = 0,
    val ink: Int = 0,
    val brand: Int = 0,
    val position: Int = 0,
    val x: Float = .5f,
    val y: Float = .38f,
    val size: Float = 1f,
    val shade: Float = .38f,
    val shadow: Boolean = true,
    val centered: Boolean = false,
    val tint: Int = 0,
    val signature: String = "Lee.pe",
) {
    val ratio get() = listOf(9f / 16, .8f, 1f, 16f / 9, 2f / 3)[shape]
    val count get() = quote.codePointCount(0, quote.length)
    val credits get() = listOf(author, book).filter { it.isNotBlank() }.joinToString(" · ")
}

internal class Changes(card: QuoteCard) {
    val original = Design(card.text, card.author, card.bookTitle)
    private val history = mutableListOf(original)
    private var cursor = 0
    val current get() = history[cursor]

    fun add(value: Design): Design {
        if (value != current) {
            history.subList(cursor + 1, history.size).clear()
            history.add(value)
            if (history.size > 60) history.removeAt(0)
            cursor = history.lastIndex
        }
        return current
    }

    fun move(step: Int): Design {
        cursor = (cursor + step).coerceIn(0, history.lastIndex)
        return current
    }
}
