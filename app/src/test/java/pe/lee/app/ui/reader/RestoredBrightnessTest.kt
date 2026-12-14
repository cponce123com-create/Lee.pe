package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoredBrightnessTest {
    @Test
    fun invalidBrightnessFallsBackToTheSystem() {
        for (value in listOf(-1f, -0.1f, 1.01f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertEquals(-1f, restoredBrightness(value), 0f)
        }
    }

    @Test
    fun preservesValidBrightnessIncludingEndpoints() {
        for (value in listOf(0f, 0.25f, 1f)) {
            assertEquals(value, restoredBrightness(value), 0f)
        }
    }
}
