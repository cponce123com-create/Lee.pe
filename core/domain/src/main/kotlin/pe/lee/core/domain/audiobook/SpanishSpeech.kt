package pe.lee.core.domain.audiobook

/**
 * Prepares written Spanish for the voice model, which pronounces what it sees. The model learned from speakers in Spain,
 * so `c` and `z` are rewritten as `s` to keep the Latin American pronunciation.
 */
object SpanishSpeech {
    private const val VOWELS = "aeiouáéíóúü"
    private const val ACCENTED = "áéíóú"
    private const val MAX_SPOKEN_DIGITS = 9
    private val OPENING_MARKS = Regex("[«»“”\"¡¿()\\[\\]—―–*_]")
    private val REPEATED_MARKS = Regex("([.!?,])[.!?,]+")
    private val FINAL_MARK = Regex("[;:,]$")
    private val SYMBOLS = Regex("[@·•#|/\\\\<>=]")
    private val MILLIONS = Regex("(?<=\\d)['’´](?=\\d{3})")
    private val CAPITALS = Regex("\\b\\p{Lu}{4,}\\b")
    private val SPACES = Regex("\\s+")
    private val WORD = Regex("\\p{L}+(?:['’]\\p{L}+)*")
    private val HYPHEN = Regex("(?<=\\p{L})-(?=\\p{L})")

    /** `—Hola —dijo Ana` needs a pause where the dash was. */
    private val INNER_DASH = Regex("(?<=[\\p{L}\\d])\\s*[—―–]\\s*(?=[\\p{L}¿¡«“])")
    private val ROMAN = Regex("\\b(siglo|cap[íi]tulo|parte|tomo|volumen|libro|acto|secci[óo]n) ([IVXLC]+)\\b", RegexOption.IGNORE_CASE)
    private val HOUR = Regex("(?<![\\d:])([01]?\\d|2[0-3]):([0-5]\\d)(?![\\d:])")
    private val GROUPED = Regex("(?<![\\d.,])\\d{1,3}(?:([.,  ])\\d{3})(?:\\1\\d{3})*(?!\\d|[.,]\\d{3})")
    private val DECIMAL = Regex("(?<![\\d.,])(\\d{1,9})[.,](\\d{1,2})(?![.,]?\\d)")
    private val MONEY = Regex("(S/\\.?|US\\$|\\$|€) ?(\\d[\\d.,]*\\d|\\d)")
    private val NUMBER = Regex("\\d+")
    private val CURRENCIES = mapOf("S/" to "soles", "S/." to "soles", "US$" to "dólares", "$" to "dólares", "€" to "euros")
    private val ABBREVIATIONS = listOf(
        "Sra." to "señora", "Srta." to "señorita", "Sr." to "señor", "Dra." to "doctora", "Dr." to "doctor", "Ing." to "ingeniero",
        "Lic." to "licenciado", "Prof." to "profesor", "Ud." to "usted", "Uds." to "ustedes", "etc." to "etcétera.",
        "EE. UU." to "Estados Unidos",
        "EE.UU." to "Estados Unidos", "Av." to "avenida", "Jr." to "jirón", "N.º" to "número", "n.º" to "número", "núm." to "número",
        "pág." to "página",
    ).map { (short, full) -> Regex("(?<!\\p{L})" + Regex.escape(short)) to full }

    /** Surnames ending in `z` keep their stress on the previous syllable without a written accent. */
    private val FLAT_SURNAMES = (
        "perez lopez gomez sanchez rodriguez fernandez gonzalez gonzales hernandez martinez ramirez gutierrez alvarez jimenez vasquez " +
            "vazquez suarez dominguez chavez nuñez ordoñez marquez juarez benitez velasquez velazquez bermudez melendez valdez yañez " +
            "ibañez narvaez galvez lapiz"
        ).split(' ').toSet()

    /** [corrections] holds how the reader wants some words to sound, by [Pronunciation.key]. */
    fun prepare(text: String, corrections: Map<String, String> = emptyMap()): String {
        val expanded = ABBREVIATIONS.fold(INNER_DASH.replace(text, ", ")) { current, (pattern, full) -> pattern.replace(current, full) }
        // A word in capitals could be spelled out letter by letter.
        val lowered = CAPITALS.replace(numbers(expanded)) { it.value.lowercase() }.replace(HYPHEN, " ")
        val spoken = WORD.replace(lowered) { word ->
            corrections[Pronunciation.key(word.value)] ?: ForeignWords.respell(word.value).split(' ').joinToString(" ", transform = ::seseo)
        }
        val clean = spoken.replace(
            "&",
            " y ",
        ).replace("+", " más ").replace(OPENING_MARKS, " ").replace(SYMBOLS, " ").replace("…", ".").replace(SPACES, " ")
            .replace(" ,", ",").replace(" .", ".").replace(REPEATED_MARKS, "$1").trim().replace(FINAL_MARK, ".")
        return if (clean.lastOrNull()?.isLetterOrDigit() == true) "$clean." else clean
    }

    internal fun numbers(text: String): String {
        val romans = ROMAN.replace(text) { match ->
            val (noun, numeral) = match.destructured
            val value = if (numeral == numeral.uppercase()) SpanishNumbers.roman(numeral) else null
            if (value == null) match.value else "$noun ${SpanishNumbers.words(value.toLong())}"
        }
        if (romans.none { it.isDigit() }) return romans
        val money = MONEY.replace(romans.replace(MILLIONS, ".")) { "${it.groupValues[2]} ${CURRENCIES.getValue(it.groupValues[1])}" }
        val hours = HOUR.replace(money) { match ->
            val (hour, minute) = match.destructured
            hour + if (minute.toInt() == 0) " en punto" else " y ${minute.toInt()}"
        }
        val grouped = GROUPED.replace(hours) { match -> match.value.filter { it.isDigit() } }
        val decimals = DECIMAL.replace(grouped) { match ->
            val (whole, fraction) = match.destructured
            when {
                fraction.all { it == '0' } -> whole
                fraction.startsWith("0") -> "$whole con 0 ${fraction.drop(1)}"
                else -> "$whole con $fraction"
            }
        }
        return NUMBER.replace(decimals) { spokenNumber(decimals, it) }.replace("%", " por ciento").replace(SPACES, " ")
    }

    private fun spokenNumber(text: String, match: MatchResult): String {
        val digits = match.value
        val before = text.getOrNull(match.range.first - 1)
        val rest = text.substring(match.range.last + 1)
        val next = rest.trimStart().takeWhile { it.isLetter() }
        // Codes and telephone numbers are read digit by digit.
        val spoken = if (digits.length > MAX_SPOKEN_DIGITS || digits.length > 1 && digits.startsWith("0")) {
            digits.map { SpanishNumbers.words(it.digitToInt().toLong()) }.joinToString(" ")
        } else {
            SpanishNumbers.words(digits.toLong(), beforeNoun = rest.startsWith(" ") && next.length > 2 && next != "con")
        }
        return (if (before?.isLetter() == true) " " else "") + spoken + if (rest.firstOrNull()?.isLetter() == true) " " else ""
    }

    internal fun seseo(word: String): String {
        if (word.none { it in "zZcC" }) return word
        val accented = if (needsAccent(word)) accent(word) else word
        val result = StringBuilder()
        accented.forEachIndexed { index, letter ->
            val next = accented.getOrNull(index + 1)?.lowercaseChar()
            val soft = letter in "zZ" || letter in "cC" && next != null && next in "eiéí"
            when {
                !soft -> result.append(letter)
                // `Escena` and `excelente` already carry the sound in the previous letter.
                letter in "cC" && result.lastOrNull()?.lowercaseChar()?.let { it in "sx" } == true -> Unit
                else -> result.append(if (letter.isUpperCase()) 'S' else 's')
            }
        }
        return result.toString()
    }

    /** Without its `z`, `feliz` would be stressed on the first syllable: it becomes `felís`. */
    private fun needsAccent(word: String): Boolean {
        val lower = word.lowercase()
        return lower.endsWith("z") && lower.none { it in ACCENTED } && nuclei(lower).size > 1
    }

    private fun accent(word: String): String = stressed(word, if (word.lowercase() in FLAT_SURNAMES) 2 else 1)

    /** Marks the stressed syllable, unless the word is a monosyllable or already shows it. */
    internal fun stressed(word: String, syllableFromEnd: Int): String {
        val lower = word.lowercase()
        val nuclei = nuclei(lower)
        val position = nuclei.getOrNull(nuclei.size - syllableFromEnd) ?: 0
        val plain = "aeiou".indexOf(lower[position])
        if (plain < 0 || nuclei.size < 2 || lower.any { it in ACCENTED }) return word
        val vowel = ACCENTED[plain].let { if (word[position].isUpperCase()) it.uppercaseChar() else it }
        return word.replaceRange(position, position + 1, vowel.toString())
    }

    /** Position of the strong vowel in each syllable. */
    private fun nuclei(word: String): List<Int> {
        val result = mutableListOf<Int>()
        var index = 0
        while (index < word.length) {
            if (word[index] !in VOWELS || isSilentU(word, index)) {
                index++
                continue
            }
            var end = index
            while (end + 1 < word.length && word[end + 1] in VOWELS) end++
            result += (index..end).lastOrNull { word[it] in "aeoáéó" } ?: end
            index = end + 1
        }
        return result
    }

    private fun isSilentU(word: String, index: Int): Boolean = word[index] == 'u' &&
        word.getOrNull(index - 1).let { it == 'q' || it == 'g' } &&
        word.getOrNull(index + 1).let { it == 'e' || it == 'i' }
}
