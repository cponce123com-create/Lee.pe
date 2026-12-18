@file:Suppress("MagicNumber")

package pe.lee.app.ui.reader

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

internal fun shadeFold(canvas: Canvas, path: Path, paint: Paint, frame: EpubPageTurnFrame) {
    val width = canvas.width.toFloat()
    val p = frame.progress.floatValue
    val edge = foldShadow(width, p, frame.isForward)
    val span = curlRadius(width, p) * if (frame.isForward) 2f else -2f
    paint.alpha = 255
    paint.shader = LinearGradient(
        edge,
        0f,
        edge - span,
        0f,
        intArrayOf(0x49000000, 0x24FFFFFF, 0x00000000),
        floatArrayOf(0f, .36f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawPath(path, paint)
}
