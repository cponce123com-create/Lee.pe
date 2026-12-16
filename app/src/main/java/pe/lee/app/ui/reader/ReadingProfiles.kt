@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import kotlin.math.roundToInt
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme

private const val SENIOR_SIZE = 1.75
private const val SENIOR_LINE = 1.6
private const val DYSLEXIA_LINE = 1.7
private const val LETTER_STEP = 0.025
private const val WORD_STEP = 0.075
internal const val SPACING_LEVELS = 6
internal const val DYSLEXIA_SPACING = 3

internal fun seniorProfile(current: EpubPreferences) = current.copy(
    fontSize = maxOf(current.fontSize ?: 1.0, SENIOR_SIZE),
    lineHeight = SENIOR_LINE,
    fontFamily = FontFamily.SANS_SERIF,
    publisherStyles = false,
    textAlign = TextAlign.START,
    theme = Theme.LIGHT,
    textColor = Color(android.graphics.Color.BLACK),
    backgroundColor = Color(android.graphics.Color.WHITE),
)

internal fun spacedProfile(current: EpubPreferences, level: Int): EpubPreferences {
    val step = level.coerceIn(0, SPACING_LEVELS)
    return current.copy(publisherStyles = false, letterSpacing = step * LETTER_STEP, wordSpacing = step * WORD_STEP)
}

internal fun dyslexiaProfile(current: EpubPreferences) = spacedProfile(current, DYSLEXIA_SPACING).copy(
    fontFamily = FontFamily.OPEN_DYSLEXIC,
    lineHeight = DYSLEXIA_LINE,
    textAlign = TextAlign.START,
)

internal fun spacingLevel(current: EpubPreferences) =
    ((current.letterSpacing ?: 0.0) / LETTER_STEP).roundToInt().coerceIn(0, SPACING_LEVELS)
