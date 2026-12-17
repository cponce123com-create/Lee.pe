package pe.lee.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCurlViewportTest {
    @Test
    fun foldedPageDrawsDestinationOnlyInsideTheFoldInBothDirections() {
        val destination = Bitmap.createBitmap(400, 720, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(400, 720, Bitmap.Config.ARGB_8888)
        val count = (PAGE_CURL_COLUMNS + 1) * (PAGE_CURL_ROWS + 1)
        val vertices = FloatArray(count * 2)
        val back = BooleanArray(count)
        val page = FoldedPage()
        try {
            destination.eraseColor(Color.BLUE)
            for (forward in listOf(true, false)) {
                output.eraseColor(Color.RED)
                val frame = EpubPageTurnFrame(output, forward, Color.WHITE, PageTurnStyle.CURL, preview = destination)
                val canvas = Canvas(output)
                fillPageCurlMesh(vertices, back, 400f, 720f, 0f, forward)
                page.draw(canvas, frame, vertices, back)
                assertEquals(Color.RED, output.getPixel(200, 360))
                fillPageCurlMesh(vertices, back, 400f, 720f, .55f, forward)
                page.draw(canvas, frame, vertices, back)
                val pixel = output.getPixel(if (forward) 130 else 270, 360)
                assertTrue(Color.blue(pixel) > Color.red(pixel))
                assertEquals(Color.RED, output.getPixel(10, 360))
                assertEquals(Color.RED, output.getPixel(390, 360))
            }
        } finally {
            output.recycle()
            destination.recycle()
        }
    }

    @Test
    fun previewSamplesBothAdjacentColumnsWithoutMovingTheReader() = withViewport { viewport, _ ->
        val page = object : View(viewport.context) {
            override fun onDraw(canvas: Canvas) {
                val paint = Paint()
                paint.color = Color.RED
                canvas.drawRect(0f, 0f, 50f, 100f, paint)
                paint.color = Color.BLUE
                canvas.drawRect(200f, 0f, 250f, 100f, paint)
            }
        }
        page.layout(0, 0, 100, 100)
        page.scrollTo(100, 0)
        for ((direction, color) in listOf(-1 to Color.RED, 1 to Color.BLUE)) {
            val preview = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            assertFalse(preview.hasVisibleContent())
            drawAdjacentColumn(Canvas(preview), page, direction)
            assertTrue(preview.hasVisibleContent())
            assertEquals(color, preview.getPixel(25, 50))
            assertEquals(100, page.scrollX)
        }
    }

    @Test
    fun verticalEdgeMotionStaysWithNavigator() = withViewport { viewport, controller ->
        controller.onBeginDrag = { error("Vertical gesture must not start a curl") }
        val start = SystemClock.uptimeMillis()
        send(start, 0, MotionEvent.ACTION_DOWN, 390f, 100f, viewport::onInterceptTouchEvent)
        assertFalse(send(start, 60, MotionEvent.ACTION_MOVE, 370f, 200f, viewport::onInterceptTouchEvent))
    }

    @Test
    fun releasingBeforeThresholdCancelsButLongDragCommits() = withViewport { viewport, controller ->
        val completions = mutableListOf<Boolean>()
        controller.onBeginDrag = { it }
        controller.onEndDrag = { commit, _ -> completions += commit }

        for (endX in listOf(325f, 220f)) {
            val start = SystemClock.uptimeMillis()
            send(start, 0, MotionEvent.ACTION_DOWN, 390f, 100f, viewport::onInterceptTouchEvent)
            assertTrue(send(start, 100, MotionEvent.ACTION_MOVE, 335f, 100f, viewport::onInterceptTouchEvent))
            send(start, 500, MotionEvent.ACTION_MOVE, endX, 100f, viewport::onTouchEvent)
            send(start, 750, MotionEvent.ACTION_UP, endX, 100f, viewport::onTouchEvent)
        }

        assertEquals(listOf(false, true), completions)
    }

    @Test
    fun swipeOverTextCancelsChildBeforeItCanScroll() = withViewport { viewport, controller ->
        val received = mutableListOf<Int>()
        val child = View(viewport.context).apply {
            setOnTouchListener { view, event ->
                received += event.actionMasked
                view.parent.requestDisallowInterceptTouchEvent(true)
                true
            }
        }
        viewport.addView(child)
        child.layout(0, 0, 400, 800)
        var forward: Boolean? = null
        controller.onBeginDrag = {
            forward = it
            true
        }
        val start = SystemClock.uptimeMillis()
        send(start, 0, MotionEvent.ACTION_DOWN, 200f, 100f, viewport::dispatchTouchEvent)
        send(start, 60, MotionEvent.ACTION_MOVE, 285f, 100f, viewport::dispatchTouchEvent)
        send(start, 90, MotionEvent.ACTION_CANCEL, 285f, 100f, viewport::dispatchTouchEvent)

        assertEquals(false, forward)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), received)
    }

    @Test
    fun slowEdgeDragCanPauseThenCompleteWithoutFling() = withViewport { viewport, controller ->
        var committed = false
        controller.onBeginDrag = { true }
        controller.onEndDrag = { commit, _ -> committed = commit }
        val start = SystemClock.uptimeMillis()
        send(start, 0, MotionEvent.ACTION_DOWN, 395f, 100f, viewport::onInterceptTouchEvent)
        assertTrue(send(start, 3000, MotionEvent.ACTION_MOVE, 310f, 100f, viewport::onInterceptTouchEvent))
        send(start, 4500, MotionEvent.ACTION_MOVE, 200f, 100f, viewport::onTouchEvent)
        send(start, 6000, MotionEvent.ACTION_UP, 200f, 100f, viewport::onTouchEvent)
        assertTrue(committed)
    }

    @Test
    fun dragMovesAndReversesBeforeRelease() = withViewport { viewport, controller ->
        val positions = mutableListOf<Float>()
        controller.onBeginDrag = { true }
        controller.onUpdateDrag = { positions += it }
        controller.onEndDrag = { _, _ -> error("The finger has not lifted") }
        val start = SystemClock.uptimeMillis()
        send(start, 0, MotionEvent.ACTION_DOWN, 380f, 100f, viewport::onInterceptTouchEvent)
        send(start, 60, MotionEvent.ACTION_MOVE, 280f, 100f, viewport::onInterceptTouchEvent)
        send(start, 120, MotionEvent.ACTION_MOVE, 180f, 100f, viewport::onTouchEvent)
        send(start, 180, MotionEvent.ACTION_MOVE, 280f, 100f, viewport::onTouchEvent)
        assertEquals(listOf(.25f, .5f, .25f), positions)
        controller.onEndDrag = null
        send(start, 190, MotionEvent.ACTION_CANCEL, 280f, 100f, viewport::onTouchEvent)
    }

    private fun withViewport(block: (PageCurlViewport, EpubPageTurnController) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val controller = EpubPageTurnController()
            val viewport = PageCurlViewport(instrumentation.targetContext, controller)
            viewport.layout(0, 0, 400, 800)
            viewport.onNavigate = { true }
            block(viewport, controller)
        }
    }

    private fun send(start: Long, elapsed: Long, action: Int, x: Float, y: Float, dispatch: (MotionEvent) -> Boolean): Boolean {
        val event = MotionEvent.obtain(start, start + elapsed, action, x, y, 0)
        return try {
            dispatch(event)
        } finally {
            event.recycle()
        }
    }
}
