@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import pe.lee.feature.sharecard.R

internal class Poster(private val context: Context) {
    private val logo by lazy {
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        BitmapFactory.decodeResource(context.resources, R.drawable.leepe_brand_logo, opts)
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun draw(target: Bitmap, d: Design, zoom: Float = 1f): Boolean {
        val canvas = Canvas(target)
        val width = 1080f
        val height = width / d.ratio
        canvas.scale(target.width / width, target.height / height)
        Artwork.paint(context, canvas, d, height, zoom)
        canvas.drawColor(d.tint)
        val color = listOf(Color.WHITE, Color.BLACK, 0xffffe399.toInt())[d.ink]
        val tint = if (color == Color.BLACK) 255 else 0
        canvas.drawColor(Color.argb((255 * d.shade).toInt(), tint, tint, tint))
        val align = if (d.centered.not()) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER
        val space = height * .81f
        val credit = fit(d.credits, 912, space * .23f, textPaint(color, 1, d.shadow), 38, 22, align)
        val reserved = if (d.credits.isBlank()) 0 else credit.height + 26
        val font = textPaint(color, d.face, d.shadow)
        val body = fit(marked(d), 912, space - reserved, font, (112 * d.size).toInt(), 32, align)
        val total = body.height + reserved
        val left = 32 + 104 * d.x
        val top = height * .045f + (space - total).coerceAtLeast(0f) * d.y
        canvas.save()
        canvas.translate(left, top)
        body.draw(canvas)
        canvas.translate(0f, body.height + 26f)
        if (reserved > 0) credit.draw(canvas)
        canvas.restore()
        sign(canvas, d, height, color)
        return total <= space && reserved <= space * .23f + 26 && d.quote.isNotBlank()
    }

    private fun sign(canvas: Canvas, d: Design, height: Float, color: Int) {
        if (d.brand == 3) return
        val y = height * .923f
        val h = minOf(49f, height * .068f)
        val font = textPaint(color, 1, true).apply { textSize = h * .66f }
        val icon = if (d.brand == 2) 0f else h + 10
        val width = icon + if (d.brand == 1) 0f else font.measureText(d.signature)
        val x = listOf(64f, (1080 - width) / 2, 1016 - width)[d.position]
        if (icon > 0) canvas.drawBitmap(logo, null, RectF(x, y - h / 2, x + h, y + h / 2), paint)
        if (d.brand != 1) canvas.drawText(d.signature, x + icon, y + h * .23f, font)
    }
}

private fun textPaint(ink: Int, face: Int, shadow: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    color = ink
    val name = listOf("serif", "sans-serif", "sans-serif-black", "monospace", "serif")[face]
    typeface = Typeface.create(name, if (face == 4) Typeface.ITALIC else Typeface.NORMAL)
    if (shadow) setShadowLayer(5f, 0f, 2f, 0x77000000)
}

private fun marked(d: Design) = SpannableString(d.quote).apply {
    if (d.highlight.isNotBlank()) {
        Regex(Regex.escape(d.highlight), RegexOption.IGNORE_CASE).findAll(d.quote).forEach {
            val start = it.range.first
            val end = it.range.last + 1
            setSpan(BackgroundColorSpan(0xffffcf60.toInt()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(Color.BLACK), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}

private fun fit(
    text: CharSequence,
    width: Int,
    height: Float,
    paint: TextPaint,
    maximum: Int,
    minimum: Int,
    align: Layout.Alignment,
): StaticLayout {
    fun layout(size: Int): StaticLayout {
        val copy = TextPaint(paint).apply { textSize = size.toFloat() }
        return StaticLayout.Builder.obtain(text, 0, text.length, copy, width)
            .setAlignment(align)
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= 29) setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED)
            }
            .setLineSpacing(0f, 1.08f)
            .build()
    }
    var low = minimum
    var high = maximum
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (layout(mid).height <= height) low = mid else high = mid - 1
    }
    return layout(low)
}
