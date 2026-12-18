package pe.lee.app.ui.reader

import kotlin.math.roundToInt

internal const val MIN_READER_SIZE = 0.75f
internal const val MAX_READER_SIZE = 2.5f
internal const val LARGE_READER_SIZE = 1.5f
private const val SIZE_STEP = 0.1f
private const val EDGE_ZONE = 0.12f
private const val SLOW_TURN_MS = 1100
private const val MIN_FINISH_MS = 180

internal fun adjustedTextSize(size: Float, increase: Boolean): Float {
    val delta = if (increase) SIZE_STEP else -SIZE_STEP
    val rounded = ((size + delta) * 100).roundToInt() / 100f
    return rounded.coerceIn(MIN_READER_SIZE, MAX_READER_SIZE)
}

internal fun canStartPageDrag(startX: Float, width: Int, elapsed: Long, longPress: Int): Boolean {
    val edge = width * EDGE_ZONE
    return elapsed < longPress || (width > 0 && (startX <= edge || startX >= width - edge))
}

internal fun pageTurnDuration(style: PageTurnStyle, progress: Float, usualMillis: Int): Int = if (style == PageTurnStyle.SLOW_CURL) {
    (SLOW_TURN_MS * (1f - progress.coerceIn(0f, 1f))).roundToInt().coerceAtLeast(MIN_FINISH_MS)
} else {
    usualMillis
}

internal const val PDF_LARGE_ZOOM = 1.75f
private const val PDF_MAX_ZOOM = 3f

internal fun accessiblePdfZoom(current: Float) = current.coerceIn(PDF_LARGE_ZOOM, PDF_MAX_ZOOM)
