package pe.lee.app.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPreferenceTest {
    private val uri = "content://books/document/primary:Novelas:1"

    @Test
    fun requiresTheWholeUriIncludingProviderAndColons() {
        assertTrue(isBookPreference("tts-speed:$uri", uri))
        assertFalse(isBookPreference("tts-speed:content://other/document:$uri", uri))
        assertFalse(isBookPreference("tts-speed:$uri", "Novelas:1"))
        assertFalse(isBookPreference("tts-speed:$uri", "1"))
    }

    @Test
    fun doesNotTreatGlobalOrEmptyKeysAsBookSettings() {
        assertFalse(isBookPreference("relink_staged_uri", "relink_staged_uri"))
        assertFalse(isBookPreference(":$uri", uri))
        assertFalse(isBookPreference("pdf-page:", ""))
    }

    @Test
    fun differentEscapesQueriesAndFragmentsAreDistinct() {
        val key = "locator:$uri?edition=2#chapter"
        assertTrue(isBookPreference(key, "$uri?edition=2#chapter"))
        assertFalse(isBookPreference(key, uri))
        assertFalse(isBookPreference("locator:$uri", uri.replace("primary:", "primary%3A")))
    }
}
