@file:Suppress("MagicNumber")

package pe.lee.app.ui.reader

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val PAGE_CURL_COLUMNS = 40
internal const val PAGE_CURL_ROWS = 8

/** Maps the page onto a flat surface, a cylindrical bend and the returning tail. */
internal fun fillPageCurlMesh(vertices: FloatArray, back: BooleanArray, width: Float, height: Float, progress: Float, forward: Boolean) {
    val p = progress.coerceIn(0f, 1f)
    val radius = curlRadius(width, p)
    val retreat = curlRetreat(width, p)
    for (row in 0..PAGE_CURL_ROWS) {
        val v = row.toFloat() / PAGE_CURL_ROWS
        val fold = foldPosition(width, p, v)
        for (column in 0..PAGE_CURL_COLUMNS) {
            val u = column.toFloat() / PAGE_CURL_COLUMNS
            val x = width * if (forward) u else 1f - u
            val distance = (x - fold).coerceAtLeast(0f)
            val angle = (distance / radius).coerceAtMost(PI.toFloat())
            val depth = radius * (1f - cos(angle))
            val tail = (distance - radius * PI.toFloat()).coerceAtLeast(0f)
            val projected = minOf(x, fold) + radius * sin(angle) - tail - retreat
            val perspective = 1f + depth / (width * 3.5f)
            val offset = (row * (PAGE_CURL_COLUMNS + 1) + column) * 2
            vertices[offset] = if (forward) projected else width - projected
            vertices[offset + 1] = height * (.5f + (v - .5f) * perspective)
            back[offset / 2] = angle > PI.toFloat() / 2f
        }
    }
}

internal fun shouldCommitPageCurl(progress: Float, towardDestinationVelocity: Float, width: Int): Boolean =
    progress >= .35f || (progress >= .12f && towardDestinationVelocity >= width * 1.4f)

// The adjacent texture can arrive later. It must never change the distance under the finger.
internal fun dragDisplayProgress(progress: Float): Float = progress.coerceIn(0f, 1f)

/** Reverse the texture coordinates on the folded surface. Collapse the front so it cannot overpaint the back. */
internal fun reversePageMesh(vertices: FloatArray, back: BooleanArray, reverse: FloatArray, forward: Boolean) {
    val stride = PAGE_CURL_COLUMNS + 1
    for (row in 0..PAGE_CURL_ROWS) {
        val start = row * stride
        var edge = start + if (forward) PAGE_CURL_COLUMNS else 0
        for (step in 0..PAGE_CURL_COLUMNS) {
            val source = start + if (forward) PAGE_CURL_COLUMNS - step else step
            if (back[source]) edge = source
            val target = start + if (forward) step else PAGE_CURL_COLUMNS - step
            reverse[target * 2] = vertices[edge * 2]
            reverse[target * 2 + 1] = vertices[edge * 2 + 1]
        }
    }
}

internal fun curlRadius(width: Float, p: Float) = width * (.055f + .055f * sin(PI.toFloat() * p))

internal fun curlRetreat(width: Float, p: Float) = width * ((p - .75f).coerceAtLeast(0f) * 2f)

internal fun foldPosition(width: Float, p: Float, row: Float) = width * (1f - p * (1.03f + .16f * row))

internal fun foldShadow(width: Float, p: Float, forward: Boolean): Float {
    val edge = foldPosition(width, p, .5f) + curlRadius(width, p) - curlRetreat(width, p)
    return if (forward) edge else width - edge
}
