package pe.lee.core.domain.audiobook

enum class ParagraphKind { BODY, HEADING, QUOTE, BREAK }

data class BookParagraph(val text: String, val kind: ParagraphKind = ParagraphKind.BODY)

/** One source document: an EPUB resource or a run of PDF pages. */
data class BookDocument(val title: String?, val paragraphs: List<BookParagraph>)

data class BookChapter(val title: String, val paragraphs: List<BookParagraph>) {
    val characters: Int = paragraphs.sumOf { it.text.length }

    /** Index, credits and similar pages stay available, but are not narrated unless the reader asks. */
    val isNarrative: Boolean = characters >= MIN_NARRATIVE_CHARACTERS && !FRONT_MATTER.containsMatchIn(title.trim())

    val estimatedSeconds: Int = (characters / CHARACTERS_PER_SECOND).toInt()

    private companion object {
        const val MIN_NARRATIVE_CHARACTERS = 200
        const val CHARACTERS_PER_SECOND = 13.8
        val FRONT_MATTER = Regex(
            "^(índice|indice|contenido|tabla de contenido|créditos|creditos|copyright|página legal|derechos|portad|cubierta|" +
                "colofón|colofon|contents|table of contents|cover|credits)",
            RegexOption.IGNORE_CASE,
        )
    }
}

/** Groups source documents into the chapters a listener expects. */
object BookChapters {
    private val CHAPTER_HEADING = Regex(
        "^(cap[íi]tulo\\b|pr[óo]logo\\b|ep[íi]logo\\b|introducci[óo]n\\b|prefacio\\b|chapter\\b|prologue\\b|epilogue\\b)",
        RegexOption.IGNORE_CASE,
    )
    private const val MAX_TITLE = 120

    fun isChapterHeading(text: String): Boolean = CHAPTER_HEADING.containsMatchIn(text.trim())

    fun from(documents: List<BookDocument>, untitled: (Int) -> String): List<BookChapter> {
        val groups = mutableListOf<Pair<String?, MutableList<BookParagraph>>>()
        documents.forEach { document ->
            split(document).forEach { part ->
                val title = part.title
                // Some editions cut a chapter into several files. Only the first one carries a title.
                if (title == null && groups.isNotEmpty()) {
                    groups.last().second += part.paragraphs
                } else {
                    groups += title to part.paragraphs.toMutableList()
                }
            }
        }
        return groups.filter { (_, paragraphs) -> paragraphs.any { it.kind != ParagraphKind.BREAK } }
            .mapIndexed { index, (title, paragraphs) -> BookChapter(title ?: untitled(index + 1), paragraphs) }
    }

    private fun split(document: BookDocument): List<BookDocument> {
        val parts = mutableListOf<MutableList<BookParagraph>>(mutableListOf())
        document.paragraphs.forEach { paragraph ->
            val opensChapter = paragraph.kind == ParagraphKind.HEADING && isChapterHeading(paragraph.text)
            if (opensChapter && parts.last().any { it.kind != ParagraphKind.HEADING }) parts += mutableListOf<BookParagraph>()
            parts.last() += paragraph
        }
        return parts.mapIndexed { index, paragraphs ->
            BookDocument(document.title?.trim()?.takeIf { index == 0 && it.isNotEmpty() } ?: headingTitle(paragraphs), paragraphs)
        }
    }

    private fun headingTitle(paragraphs: List<BookParagraph>): String? = paragraphs
        .dropWhile { it.kind == ParagraphKind.BREAK }
        .takeWhile { it.kind == ParagraphKind.HEADING }
        .joinToString(". ") { it.text.trim().trimEnd('.') }
        .take(MAX_TITLE)
        .ifBlank { null }
}
