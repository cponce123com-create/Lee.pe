package pe.lee.app.ui.library

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookOpeningTest {
    private val frame = Rect(10f, 20f, 410f, 820f)
    private val cover = Rect(20f, 40f, 120f, 190f)

    @Test
    fun startsAtVisibleCoverAndFinishesWithSpaceForBothPages() {
        assertEquals(OpeningPose(.5f, -140f, -305f, 0f, 0f), openingPose(cover, frame, 200f, 0f))
        val end = openingPose(cover, frame, 200f, 1f)
        assertEquals(1f, end.scale, .001f)
        assertEquals(92f, end.x, .001f)
        assertEquals(0f, end.y, .001f)
        assertEquals(1f, end.opacity, .001f)
        assertEquals(12f, end.shadow, .001f)
        val middle = openingPose(cover, frame, 200f, .5f)
        assertEquals(.75f, middle.scale, .001f)
        assertEquals(-24f, middle.x, .001f)
    }

    @Test
    fun missingOrScrolledAwayCoversUseCenteredFallback() {
        val centered = OpeningPose(.8f, 0f, 0f, 0f, 0f)
        for (rect in listOf(null, Rect.Zero, Rect(800f, 80f, 910f, 140f))) {
            assertEquals(centered, openingPose(rect, frame, 0f, -1f))
        }
    }

    @Test
    fun pagesFollowTheSpineWithoutMirroringCoverText() {
        assertEquals(0f, leafAngle(.1f, 2), .001f)
        assertEquals(158f, leafAngle(1f, 0), .001f)
        assertEquals(124f, leafAngle(1f, 2), .001f)
        assertEquals(1f, frontOpacity(60f), .001f)
        assertEquals(.5f, frontOpacity(87f), .001f)
        assertEquals(0f, frontOpacity(100f), .001f)
        for (step in 0..100) {
            val angles = (0..2).map { leafAngle(step / 100f, it) }
            assertTrue(angles.zipWithNext().all { (first, second) -> first >= second })
        }
    }
}
