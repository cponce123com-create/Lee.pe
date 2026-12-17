@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.readium.r2.navigator.epub.EpubPreferences
import pe.lee.app.R

class ReaderScaleTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun buttonsSliderAndRestoredSizeStayTogether() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = mutableStateOf(EpubPreferences(fontSize = 1.0))
        compose.setContent { ReaderSizeButtons(prefs.value, { prefs.value = it }) }
        compose.onNodeWithContentDescription(context.getString(R.string.reader_larger)).performClick()
        val larger = context.getString(R.string.reader_font_size, 110)
        compose.onNodeWithText(larger).assertExists()
        compose.onNodeWithContentDescription(larger).performSemanticsAction(SemanticsActions.SetProgress) { it(1.75f) }
        compose.onNodeWithText(context.getString(R.string.reader_font_size, 175)).assertExists()
        compose.runOnIdle { assertEquals(1.75, prefs.value.fontSize) }
        compose.onNodeWithText(context.getString(R.string.reader_default_size)).performClick()
        compose.runOnIdle { assertEquals(1.0, prefs.value.fontSize) }
    }
}
