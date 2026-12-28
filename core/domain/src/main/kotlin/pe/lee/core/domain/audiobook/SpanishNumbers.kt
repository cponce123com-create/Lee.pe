package pe.lee.core.domain.audiobook

/** Writes whole numbers the way they are read aloud in Spanish. */
object SpanishNumbers {
    private const val MILLION = 1_000_000L
    private const val THOUSAND = 1000L
    private const val HUNDRED = 100
    private const val TEN = 10
    private const val FIRST_COMPOUND = 30
    private const val TWENTY_ONE = 21
    private val SMALL = (
        "cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho " +
            "diecinueve veinte veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve"
        ).split(' ')
    private val TENS = listOf("", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
    private val HUNDREDS = (
        "- ciento doscientos trescientos cuatrocientos quinientos seiscientos setecientos ochocientos novecientos"
        ).split(' ')
    private val ROMAN = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100)

    /** [beforeNoun] drops the final vowel: `veintiún días`, but `el día veintiuno`. */
    fun words(number: Long, beforeNoun: Boolean = false): String = when {
        number < 0 -> "menos " + words(-number, beforeNoun)
        number < THOUSAND -> belowThousand(number.toInt(), beforeNoun)
        else -> aboveThousand(number, beforeNoun)
    }

    private fun aboveThousand(number: Long, beforeNoun: Boolean): String {
        val millions = number / MILLION
        val thousands = number % MILLION / THOUSAND
        val rest = (number % THOUSAND).toInt()
        return listOfNotNull(
            when (millions) {
                0L -> null
                1L -> "un millón"
                else -> words(millions, beforeNoun = true) + " millones"
            },
            when (thousands) {
                0L -> null
                1L -> "mil"
                else -> belowThousand(thousands.toInt(), beforeNoun = true) + " mil"
            },
            belowThousand(rest, beforeNoun).takeIf { rest > 0 },
        ).joinToString(" ")
    }

    fun roman(text: String): Int? {
        val values = text.map { ROMAN[it] ?: return null }
        return values.foldIndexed(0) { index, sum, value -> if (value < (values.getOrNull(index + 1) ?: 0)) sum - value else sum + value }
    }

    private fun belowThousand(number: Int, beforeNoun: Boolean): String {
        if (number == HUNDRED) return "cien"
        val rest = number % HUNDRED
        val tail = when {
            rest == 0 && number > 0 -> null
            rest == 1 && beforeNoun -> "un"
            rest == TWENTY_ONE && beforeNoun -> "veintiún"
            rest < FIRST_COMPOUND -> SMALL[rest]
            rest % TEN == 0 -> TENS[rest / TEN]
            else -> TENS[rest / TEN] + " y " + if (rest % TEN == 1 && beforeNoun) "un" else SMALL[rest % TEN]
        }
        return listOfNotNull(HUNDREDS[number / HUNDRED].takeIf { number > HUNDRED }, tail).joinToString(" ")
    }
}
