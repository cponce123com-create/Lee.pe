package pe.lee.core.domain.audiobook

/** Who says a line. Quotes are letters, epigraphs and other passages set apart in the book. */
enum class NarrationRole { NARRATOR, DIALOGUE, QUOTE }

data class NarrationLine(val text: String, val role: NarrationRole, val pauseMs: Int)

/** Turns a chapter into short lines with their pauses. Long lines make the voice lose its breath. */
object NarrationScript {
    private const val MAX_LINE = 230
    private const val MAX_QUOTE_LINE = 150

    /** The voice stumbles over a couple of loose words: it needs a sentence around them. */
    private const val SHORT_LINE = 45
    private const val SENTENCE_PAUSE = 380
    private const val QUOTE_SENTENCE_PAUSE = 500
    private const val TAG_PAUSE = 160
    private const val DIALOGUE_PAUSE = 380
    private const val PARAGRAPH_PAUSE = 650
    private const val QUOTE_PAUSE = 850
    private const val QUOTE_EDGE_PAUSE = 1300
    private const val HEADING_PAUSE = 1400
    private const val SCENE_PAUSE = 2000
    private val SENTENCE_END = Regex("(?<=[.!?…»”])\\s+(?=[\\p{Lu}\\d¿¡«“—])")
    private val CLAUSE_END = Regex("(?<=[,;:])\\s+")
    private val DASH = Regex("[—―]")
    private val LEADING_MARKS = Regex("^[.,;:\\s]+")

    /** With [oneVoice], a character and the narrator share the line instead of being recorded in pieces. */
    fun of(chapter: BookChapter, oneVoice: Boolean = false): List<NarrationLine> {
        val lines = mutableListOf<NarrationLine>()
        val spokenTitle = chapter.paragraphs.firstOrNull { it.kind != ParagraphKind.BREAK }?.kind == ParagraphKind.HEADING
        if (!spokenTitle) lines += NarrationLine(chapter.title, NarrationRole.NARRATOR, HEADING_PAUSE)
        chapter.paragraphs.forEachIndexed { index, paragraph ->
            if (paragraph.kind == ParagraphKind.BREAK) {
                if (lines.isNotEmpty()) lines += lines.removeAt(lines.lastIndex).copy(pauseMs = SCENE_PAUSE)
            } else {
                lines += lines(paragraph, chapter.paragraphs.getOrNull(index + 1), oneVoice)
            }
        }
        return lines.fold(mutableListOf()) { joined, line ->
            val last = joined.lastOrNull()
            if (last != null && belongTogether(last, line)) joined[joined.lastIndex] = join(last, line) else joined += line
            joined
        }
    }

    private fun belongTogether(first: NarrationLine, second: NarrationLine): Boolean {
        val headings = first.pauseMs == HEADING_PAUSE && second.pauseMs == HEADING_PAUSE
        return first.role == second.role &&
            first.text.length + second.text.length < MAX_LINE &&
            (headings || first.pauseMs <= PARAGRAPH_PAUSE && minOf(first.text.length, second.text.length) < SHORT_LINE)
    }

    private fun join(first: NarrationLine, second: NarrationLine): NarrationLine {
        val separator = if (first.text.last().isLetterOrDigit()) ". " else " "
        return second.copy(text = first.text + separator + second.text)
    }

    private fun lines(paragraph: BookParagraph, next: BookParagraph?, oneVoice: Boolean): List<NarrationLine> {
        val quote = paragraph.kind == ParagraphKind.QUOTE
        val parts = when {
            !isDialogue(paragraph) -> listOf(plainRole(quote) to paragraph.text)
            oneVoice -> listOf(NarrationRole.NARRATOR to paragraph.text.drop(1).trim())
            else -> speech(paragraph.text)
        }
        val spoken = parts.flatMapIndexed { index, (role, text) ->
            val pieces = pieces(text, if (quote) MAX_QUOTE_LINE else MAX_LINE)
            pieces.mapIndexed { piece, value ->
                val inner = if (quote) QUOTE_SENTENCE_PAUSE else SENTENCE_PAUSE
                NarrationLine(value, role, if (piece == pieces.lastIndex && index < parts.lastIndex) TAG_PAUSE else inner)
            }
        }
        return spoken.dropLast(1) + listOfNotNull(spoken.lastOrNull()?.copy(pauseMs = closingPause(paragraph, next)))
    }

    private fun plainRole(quote: Boolean) = if (quote) NarrationRole.QUOTE else NarrationRole.NARRATOR

    private fun isDialogue(paragraph: BookParagraph) =
        paragraph.kind == ParagraphKind.BODY && paragraph.text.firstOrNull()?.let { DASH.matches(it.toString()) } == true

    private fun closingPause(paragraph: BookParagraph, next: BookParagraph?): Int = when {
        paragraph.kind == ParagraphKind.HEADING -> HEADING_PAUSE
        next != null && (paragraph.kind == ParagraphKind.QUOTE) != (next.kind == ParagraphKind.QUOTE) -> QUOTE_EDGE_PAUSE
        paragraph.kind == ParagraphKind.QUOTE -> QUOTE_PAUSE
        next != null && isDialogue(paragraph) && isDialogue(next) -> DIALOGUE_PAUSE
        else -> PARAGRAPH_PAUSE
    }

    /** `—Hola —dijo Ana—. ¿Vienes?` alternates between the character and the narrator. */
    private fun speech(text: String): List<Pair<NarrationRole, String>> = text.drop(1).split(DASH)
        .mapIndexed { index, part ->
            val role = if (index % 2 == 0) NarrationRole.DIALOGUE else NarrationRole.NARRATOR
            role to part.trim().replace(LEADING_MARKS, "")
        }
        .filter { (_, part) -> part.any { it.isLetterOrDigit() } }

    private fun pieces(text: String, limit: Int): List<String> = pack(text.split(SENTENCE_END), limit)
        .flatMap { if (it.length <= limit * 2) listOf(it) else pack(it.split(CLAUSE_END), limit) }
        .flatMap { if (it.length <= limit * 2) listOf(it) else pack(it.split(' '), limit) }
        .filter { piece -> piece.any { it.isLetterOrDigit() } }

    private fun pack(parts: List<String>, limit: Int): List<String> = parts.fold(mutableListOf()) { packed, part ->
        val last = packed.lastOrNull()
        if (last != null && last.length + part.length < limit) {
            packed[packed.lastIndex] = "$last $part"
        } else {
            packed += part
        }
        packed
    }
}
