package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCurlGeometryTest {
    private val count = (PAGE_CURL_COLUMNS + 1) * (PAGE_CURL_ROWS + 1)
    private val vertices = FloatArray(count * 2)
    private val back = BooleanArray(count)

    @Test
    fun shadowFollowsTheFoldAndMirrorsInBothDirections() {
        var previous = Float.MAX_VALUE
        repeat(101) { step ->
            val p = step / 100f
            val edge = foldShadow(400f, p, true)
            assertTrue(edge < previous)
            assertEquals(400f, edge + foldShadow(400f, p, false), .001f)
            assertTrue(curlRadius(400f, p) > 0f)
            previous = edge
        }
    }

    @Test
    fun sheetIsFlatAtRestAndLeavesViewportAtCompletion() {
        fillPageCurlMesh(vertices, back, 400f, 720f, 0f, true)
        assertEquals(0f, vertices.first(), .01f)
        assertEquals(400f, vertices[PAGE_CURL_COLUMNS * 2], .01f)
        assertFalse(back.any { it })

        fillPageCurlMesh(vertices, back, 400f, 720f, 1f, true)
        assertTrue((0 until count).all { vertices[it * 2] < 0f })
    }

    @Test
    fun intermediateSheetHasReturningTailAndMirrorsDirection() {
        fillPageCurlMesh(vertices, back, 400f, 720f, .55f, true)
        val forward = vertices.copyOf()
        assertTrue(back.any { it })
        assertTrue(back.any { !it })
        assertTrue(forward.all { it.isFinite() })
        assertTrue(forward[PAGE_CURL_COLUMNS * 2] < forward[(PAGE_CURL_COLUMNS - 1) * 2])

        fillPageCurlMesh(vertices, back, 400f, 720f, .55f, false)
        for (column in 0..PAGE_CURL_COLUMNS) {
            assertEquals(400f - forward[(PAGE_CURL_COLUMNS - column) * 2], vertices[column * 2], .01f)
        }
    }

    @Test
    fun dragTracksFingerIndependentlyOfPreviewAvailability() {
        assertEquals(.5f, dragDisplayProgress(.5f), .001f)
        assertEquals(0f, dragDisplayProgress(-.2f), .001f)
        assertEquals(1f, dragDisplayProgress(1.2f), .001f)
        assertTrue(shouldCommitPageCurl(.5f, 0f, 400))
    }

    @Test
    fun shortSlowDragCancelsAndIntentionalFlingCompletes() {
        assertFalse(shouldCommitPageCurl(.1f, 1000f, 400))
        assertFalse(shouldCommitPageCurl(.3f, -800f, 400))
        assertTrue(shouldCommitPageCurl(.35f, 0f, 400))
        assertTrue(shouldCommitPageCurl(.2f, 600f, 400))
    }

    @Test
    fun reverseUsesReadableColumnsInBothDirectionsAndNeverDrawsTheFront() {
        val reverse = FloatArray(vertices.size)
        for (forward in listOf(true, false)) {
            fillPageCurlMesh(vertices, back, 400f, 720f, .55f, forward)
            reversePageMesh(vertices, back, reverse, forward)
            for (row in 0..PAGE_CURL_ROWS) {
                val first = row * (PAGE_CURL_COLUMNS + 1)
                val last = first + PAGE_CURL_COLUMNS
                val folded = (first..last).filter { back[it] }.reversed()
                assertTrue(folded.size > 1)
                assertEquals(vertices[folded.first() * 2], reverse[first * 2], .001f)
                assertEquals(vertices[folded.last() * 2], reverse[last * 2], .001f)
                for (column in first until last) {
                    assertTrue(reverse[column * 2] <= reverse[(column + 1) * 2])
                }
            }
        }
    }
}
