package pe.lee.app.ui.reader

import android.graphics.Bitmap
import android.view.View

internal class PageSnapshot {
    private var image: Bitmap? = null
    private var width = 0
    private var height = 0

    fun refresh(view: View) {
        width = view.width
        height = view.height
        image = capturePage(view)
    }

    fun get(view: View): Bitmap? = image?.takeIf { width == view.width && height == view.height }

    fun clear() {
        image = null
    }
}
