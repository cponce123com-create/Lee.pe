package pe.lee.core.domain.audiobook

import kotlin.math.max

/** Rebuilds paragraphs from the lines recognized on PDF pages, leaving out folios and running heads. */
object PdfText {
    private const val EDGE_LINES = 2
    private const val MIN_REPETITIONS = 3
    private const val SHORT_LINE = 0.72
    private const val MAX_HEADING = 80
    private val FOLIO = Regex("^[-–—\\s]*(\\d{1,4}|[ivxlc]{1,7})[-–—\\s]*$", RegexOption.IGNORE_CASE)
    private val DIGITS = Regex("\\d+")
    private val SPACES = Regex("\\s+")
    private val ENDS_SENTENCE = Regex("[.!?…:»”\"')]$")

    fun document(pages: List<String>): BookDocument {
        val lines = pages.map { page -> page.lines().map { it.replace(SPACES, " ").trim() }.filter { it.isNotEmpty() } }
        val heads = runningHeads(lines)
        val body = lines.flatMap { page ->
            page.filterIndexed { index, line ->
                val edge = index < EDGE_LINES || index >= page.size - EDGE_LINES
                !(edge && (FOLIO.matches(line) || key(line) in heads))
            }
        }
        return BookDocument(null, paragraphs(body))
    }

    /** A line repeated at the edge of several pages is a running head, even if its page number changes. */
    private fun runningHeads(pages: List<List<String>>): Set<String> = pages
        .flatMap { page -> (page.take(EDGE_LINES) + page.takeLast(EDGE_LINES)).map(::key).distinct() }
        .filter { it.isNotBlank() }
        .groupingBy { it }
        .eachCount()
        .filterValues { it >= MIN_REPETITIONS }
        .keys

    private fun key(line: String) = line.replace(DIGITS, "").trim().lowercase()

    private fun paragraphs(lines: List<String>): List<BookParagraph> {
        if (lines.isEmpty()) return emptyList()
        val usual = lines.map { it.length }.sorted()[lines.size / 2]
        val result = mutableListOf<BookParagraph>()
        val current = StringBuilder()
        var previous = ""

        fun flush() {
            if (current.isNotBlank()) result += BookParagraph(current.toString().trim())
            current.clear()
        }
        lines.forEach { line ->
            val kind = when {
                XhtmlText.isSceneBreak(line) -> ParagraphKind.BREAK
                line.length <= MAX_HEADING && BookChapters.isChapterHeading(line) -> ParagraphKind.HEADING
                else -> ParagraphKind.BODY
            }
            if (kind != ParagraphKind.BODY || startsParagraph(line, previous, usual)) flush()
            if (kind == ParagraphKind.BODY) {
                join(current, line)
            } else {
                result += BookParagraph(if (kind == ParagraphKind.BREAK) "" else line, kind)
            }
            previous = if (kind == ParagraphKind.BODY) line else ""
        }
        flush()
        return result
    }

    private fun startsParagraph(line: String, previous: String, usual: Int): Boolean = when {
        line.startsWith("—") || previous.isEmpty() -> true
        else -> ENDS_SENTENCE.containsMatchIn(previous) && previous.length < max(1.0, usual * SHORT_LINE)
    }

    private fun join(current: StringBuilder, line: String) {
        val cutsWord = current.length > 1 && current.last() == '-' && current[current.length - 2].isLetter() && line.first().isLowerCase()
        when {
            cutsWord -> current.setLength(current.length - 1)
            current.isNotEmpty() -> current.append(' ')
        }
        current.append(line)
    }
}
