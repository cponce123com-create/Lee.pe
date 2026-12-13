package pe.lee.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import java.io.IOException

/** Retry once at half the dimensions. Never recycle a bitmap already handed to Compose. */
internal fun <T> withPdfMemoryFallback(size: PdfBitmapSize, draw: (PdfBitmapSize) -> T): T = try {
    draw(size)
} catch (failure: OutOfMemoryError) {
    val smaller = PdfBitmapSize((size.width / 2).coerceAtLeast(1), (size.height / 2).coerceAtLeast(1))
    if (size == smaller) throw IOException(failure)
    try {
        draw(smaller)
    } catch (second: OutOfMemoryError) {
        throw IOException(second)
    }
}

internal fun renderPdfBitmap(page: PdfRenderer.Page, maxWidthPx: Int, pixelBudget: Long, maxHeightPx: Int? = null): Bitmap {
    val size = pdfBitmapSize(page.width, page.height, maxWidthPx, maxHeightPx, pixelBudget)
    return withPdfMemoryFallback(size) { dimensions ->
        val bitmap = Bitmap.createBitmap(dimensions.width, dimensions.height, Bitmap.Config.ARGB_8888)
        var completed = false
        try {
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            completed = true
            bitmap
        } finally {
            if (!completed) bitmap.recycle()
        }
    }
}
