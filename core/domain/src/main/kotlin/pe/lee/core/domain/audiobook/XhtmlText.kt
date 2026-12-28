package pe.lee.core.domain.audiobook

/** Reads the paragraphs of an EPUB page. Tolerates the unbalanced markup found in real books. */
object XhtmlText {
    fun paragraphs(xhtml: String): List<BookParagraph> = Reader(xhtml).read()

    /** `* * *`, `—` and similar marks separate scenes; they are a pause, not words. */
    fun isSceneBreak(text: String): Boolean = text.isNotBlank() && text.none { it.isLetterOrDigit() } && text.length <= MAX_BREAK_LENGTH

    private const val MAX_BREAK_LENGTH = 12
    private val TOKEN = Regex(
        "<!--.*?-->|<!\\[CDATA\\[(.*?)]]>|<[!?][^>]*>|<(/?)([a-zA-Z][\\w:-]*)([^>]*?)(/?)>",
        RegexOption.DOT_MATCHES_ALL,
    )
    private const val LITERAL = 1
    private const val CLOSING = 2
    private const val TAG_NAME = 3
    private const val ATTRIBUTES = 4
    private const val SELF_CLOSING = 5
    private val CLASS = Regex("class\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
    private val QUOTE_CLASS = Regex("quote|cita|carta|letter|epigra", RegexOption.IGNORE_CASE)
    private val SPACES = Regex("[\\s\\u00A0]+")
    private val INVISIBLE = Regex("[\\u00AD\\u200B-\\u200D\\u2060\\uFEFF]")
    private val ENTITY = Regex("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z]{2,8});")
    private val SILENT = setOf("head", "script", "style", "svg", "math", "sup", "nav", "audio", "video")
    private val VOID = setOf("br", "hr", "img", "meta", "link", "input", "col", "source", "wbr")
    private val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    private val BLOCKS = HEADINGS +
        setOf("p", "div", "section", "article", "aside", "li", "ul", "ol", "blockquote", "pre", "body", "header", "footer", "main") +
        setOf("table", "tr", "figure", "figcaption", "dt", "dd")
    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "shy" to "",
        "aacute" to "á", "eacute" to "é", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ntilde" to "ñ", "uuml" to "ü",
        "Aacute" to "Á", "Eacute" to "É", "Iacute" to "Í", "Oacute" to "Ó", "Uacute" to "Ú", "Ntilde" to "Ñ", "Uuml" to "Ü",
        "iexcl" to "¡", "iquest" to "¿", "laquo" to "«", "raquo" to "»", "mdash" to "—", "ndash" to "–", "hellip" to "…",
        "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’", "ordf" to "ª", "ordm" to "º", "deg" to "°",
    )

    fun decodeEntities(text: String): String = ENTITY.replace(text) { match ->
        val name = match.groupValues[1]
        val code = when {
            name.startsWith("#x") -> name.drop(2).toIntOrNull(radix = 16)
            name.startsWith("#") -> name.drop(1).toIntOrNull()
            else -> null
        }
        when {
            code != null && Character.isValidCodePoint(code) -> String(Character.toChars(code))
            else -> NAMED[name] ?: match.value
        }
    }

    private class Element(val name: String, val quotes: Boolean)

    private class Reader(private val source: String) {
        private val open = ArrayDeque<Element>()
        private val buffer = StringBuilder()
        private val result = mutableListOf<BookParagraph>()

        fun read(): List<BookParagraph> {
            var position = 0
            TOKEN.findAll(source).forEach { token ->
                text(source.substring(position, token.range.first))
                position = token.range.last + 1
                val name = token.groupValues[TAG_NAME].lowercase()
                when {
                    name.isEmpty() -> text(token.groupValues[LITERAL])
                    token.groupValues[CLOSING].isNotEmpty() -> close(name)
                    else -> open(name, token.groupValues[ATTRIBUTES], token.groupValues[SELF_CLOSING].isNotEmpty())
                }
            }
            text(source.substring(position))
            flush()
            return result
        }

        private fun text(raw: String) {
            if (open.none { it.name in SILENT }) buffer.append(raw)
        }

        private fun open(name: String, attributes: String, empty: Boolean) {
            if (name in BLOCKS || name == "hr") flush()
            if (name == "hr") result += BookParagraph("", ParagraphKind.BREAK)
            if (name == "br") buffer.append(' ')
            if (empty || name in VOID) return
            val style = CLASS.find(attributes)?.groupValues?.get(1).orEmpty()
            open.addLast(Element(name, name == "blockquote" || name in BLOCKS && QUOTE_CLASS.containsMatchIn(style)))
        }

        private fun close(name: String) {
            if (name in BLOCKS) flush()
            if (open.none { it.name == name }) return
            do {
                val closed = open.removeLast()
            } while (closed.name != name)
        }

        private fun flush() {
            val text = decodeEntities(buffer.toString()).replace(INVISIBLE, "").replace(SPACES, " ").trim()
            buffer.clear()
            if (text.isEmpty()) return
            val kind = when {
                isSceneBreak(text) -> ParagraphKind.BREAK
                open.any { it.name in HEADINGS } -> ParagraphKind.HEADING
                open.any { it.quotes } -> ParagraphKind.QUOTE
                else -> ParagraphKind.BODY
            }
            result += BookParagraph(if (kind == ParagraphKind.BREAK) "" else text, kind)
        }
    }
}
