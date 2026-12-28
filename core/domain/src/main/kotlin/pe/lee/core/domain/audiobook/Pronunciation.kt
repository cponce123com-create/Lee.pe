package pe.lee.core.domain.audiobook

/** A word that the voice may not know, how many times it appears and how it will be read. */
data class DifficultWord(val written: String, val count: Int, val spoken: String)

/** Finds the names and foreign words of a book so the reader can correct how they sound. */
object Pronunciation {
    private const val MAX_WORDS = 60
    private const val MIN_NAME = 3
    private const val MIN_EXAMPLE = 30
    private const val EXAMPLES = 40
    private val SENTENCE = Regex("(?<=[.!?…])\\s+")
    private val WORD = Regex("\\p{L}+(?:['’]\\p{L}+)*")
    private val NAME = Regex("(?<=[\\p{Ll}\\d,;] )\\p{Lu}\\p{Ll}+(?:['’]\\p{L}+)*")

    fun key(word: String): String = word.trim().lowercase().replace('’', '\'')

    /** Foreign words first; then the names, which always appear with a capital in the middle of a sentence. */
    fun difficultWords(chapters: List<BookChapter>, corrections: Map<String, String>): List<DifficultWord> {
        val texts = chapters.flatMap { chapter -> chapter.paragraphs.map { it.text } }
        val counts = mutableMapOf<String, Int>()
        val spelling = mutableMapOf<String, String>()
        val names = mutableSetOf<String>()
        texts.forEach { text ->
            NAME.findAll(text).forEach { names += key(it.value) }
            WORD.findAll(text).forEach { match ->
                val key = key(match.value)
                counts[key] = (counts[key] ?: 0) + 1
                spelling.getOrPut(key) { match.value }
            }
        }
        val found = counts.keys.filter { ForeignWords.isForeign(it) || it in names && it.length >= MIN_NAME }
        return (corrections.keys + found).distinct()
            .sortedWith(compareBy({ it !in corrections }, { !ForeignWords.isForeign(it) }, { -(counts[it] ?: 0) }))
            .take(MAX_WORDS)
            .map { DifficultWord(spelling[it] ?: it, counts[it] ?: 0, spoken(it, corrections)) }
    }

    /** The shortest comfortable sentence with the word. */
    fun example(chapters: List<BookChapter>, word: String): String {
        val key = key(word)
        val sentences = chapters.asSequence().flatMap { it.paragraphs }.flatMap { it.text.split(SENTENCE) }
            .filter { it.length >= MIN_EXAMPLE && WORD.findAll(it).any { match -> key(match.value) == key } }
        return sentences.take(EXAMPLES).minByOrNull { it.length } ?: "En este libro aparece $word varias veces."
    }

    fun spoken(word: String, corrections: Map<String, String>): String =
        corrections[key(word)] ?: SpanishSpeech.prepare(word).removeSuffix(".").lowercase()

    /** Tells which chapters must be recorded again after a correction. */
    fun mentions(chapter: BookChapter, words: Set<String>): Boolean = words.isNotEmpty() &&
        (chapter.paragraphs.asSequence().map { it.text } + chapter.title).any { text -> WORD.findAll(text).any { key(it.value) in words } }
}
