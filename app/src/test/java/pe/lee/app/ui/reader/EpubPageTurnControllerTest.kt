package pe.lee.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubPageTurnControllerTest {
    @Test
    fun disabledEffectNavigatesOnceAndLeavesDragToTheReader() {
        val controller = EpubPageTurnController()
        var navigations = 0

        controller.turn(isForward = true) {
            navigations++
            true
        }

        assertEquals(1, navigations)
        assertFalse(controller.beginDrag(forward = true))
    }

    @Test
    fun dragForwardsDirectionProgressAndCancellationWithoutNavigatingTwice() {
        val controller = EpubPageTurnController()
        val positions = mutableListOf<Float>()
        val turns = mutableListOf<Boolean>()
        var cancellations = 0
        controller.onBeginDrag = { forward -> !forward }
        controller.onUpdateDrag = { positions.add(it) }
        controller.onEndDrag = { commit, navigate -> if (commit) navigate?.invoke(false) }
        controller.onCancel = { cancellations++ }
        assertFalse(controller.beginDrag(true))
        assertTrue(controller.beginDrag(false))
        controller.updateDrag(.25f)
        controller.updateDrag(.55f)
        controller.endDrag(true) { turns.add(it) }
        controller.endDrag(false, null)
        controller.cancel()
        assertEquals(listOf(.25f, .55f), positions)
        assertEquals(listOf(false), turns)
        assertEquals(1, cancellations)
    }

    @Test
    fun installedTurnHandlerOwnsNavigation() {
        val controller = EpubPageTurnController()
        var calls = 0
        controller.onStart = { forward, navigate ->
            assertTrue(forward)
            assertFalse(navigate())
        }
        controller.turn(true) {
            calls++
            false
        }
        assertEquals(1, calls)
    }
}
