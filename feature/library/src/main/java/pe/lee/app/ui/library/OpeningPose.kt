@file:Suppress("MagicNumber")

package pe.lee.app.ui.library

import androidx.compose.ui.geometry.Rect

internal data class OpeningPose(val scale: Float, val x: Float, val y: Float, val opacity: Float, val shadow: Float)

internal fun openingPose(source: Rect?, frame: Rect, width: Float, progress: Float): OpeningPose {
    val t = progress.coerceIn(0f, 1f)
    val start = source?.takeIf { it.width > 0f && it.height > 0f && it.overlaps(frame) }
    val center = start?.center ?: frame.center
    val scale = if (start != null && width > 0f) start.width / width else .8f
    val dx = center.x - frame.center.x
    val dy = center.y - frame.center.y
    val spine = width * .10f
    return OpeningPose(
        scale = scale + (1f - scale) * t,
        x = dx * (1f - t) + spine * t,
        y = dy * (1f - t),
        opacity = (t * 12f).coerceAtMost(1f),
        shadow = 12f * t,
    )
}

internal fun leafAngle(progress: Float, index: Int): Float {
    val sweep = progress.coerceIn(0f, 1f) * 42f
    val delay = index * 4f
    return (sweep - delay).coerceAtLeast(0f)
}

internal fun frontOpacity(degrees: Float): Float {
    val remaining = 90f - degrees
    return (remaining / 6f).coerceIn(0f, 1f)
}

internal fun fittedCover(bounds: Rect, ratio: Float): Rect {
    if (!ratio.isFinite() || ratio <= 0f || bounds.isEmpty) return Rect.Zero
    val width = minOf(bounds.width, bounds.height * ratio)
    val height = minOf(bounds.height, bounds.width / ratio)
    val center = bounds.center
    return Rect(
        center.x - width / 2,
        center.y - height / 2,
        center.x + width / 2,
        center.y + height / 2,
    )
}
