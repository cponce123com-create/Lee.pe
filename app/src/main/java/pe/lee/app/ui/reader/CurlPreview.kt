@file:Suppress("MagicNumber")

package pe.lee.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView

/** Read the adjacent column without scrolling Readium or changing its locator. */
internal fun captureCurlPreview(viewport: View, forward: Boolean, paper: Int): Bitmap? {
    val bounds = Rect()
    if (!viewport.getGlobalVisibleRect(bounds)) return null
    val page = viewport.visiblePage(bounds.centerX(), bounds.centerY()) ?: return null
    val direction = if (forward) 1 else -1
    if (!page.canScrollHorizontally(direction)) return null
    val origin = IntArray(2)
    val offset = IntArray(2)
    viewport.getLocationInWindow(origin)
    page.getLocationInWindow(offset)
    return capturePage(viewport) { canvas ->
        canvas.drawColor(paper)
        canvas.translate((offset[0] - origin[0]).toFloat(), (offset[1] - origin[1]).toFloat())
        drawAdjacentColumn(canvas, page, direction)
    }?.takeIf { it.hasVisibleContent() }
}

private fun View.visiblePage(x: Int, y: Int): WebView? {
    val rect = Rect()
    if (!isShown || !getGlobalVisibleRect(rect) || !rect.contains(x, y)) return null
    if (this is WebView) return this
    if (this is ViewGroup) {
        for (index in childCount - 1 downTo 0) {
            getChildAt(index).visiblePage(x, y)?.let { return it }
        }
    }
    return null
}

internal fun drawAdjacentColumn(canvas: Canvas, page: View, direction: Int) {
    canvas.clipRect(0, 0, page.width, page.height)
    canvas.translate(-(page.scrollX + direction * page.width).toFloat(), -page.scrollY.toFloat())
    page.draw(canvas)
}

// Some WebView implementations cull offscreen tiles. Never reveal an empty capture.
internal fun Bitmap.hasVisibleContent(): Boolean {
    val reference = getPixel(width / 2, height / 4)
    for (y in height / 8 until height * 7 / 8 step 7) {
        for (x in width / 8 until width * 7 / 8 step 7) {
            if (getPixel(x, y) != reference) return true
        }
    }
    return false
}
