@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import java.io.FileNotFoundException
import pe.lee.feature.sharecard.R
import pe.lee.feature.sharecard.ui.theme.PremiumCrop
import pe.lee.feature.sharecard.ui.theme.editorialCrop
import pe.lee.feature.sharecard.ui.theme.editorialThemes
import pe.lee.feature.sharecard.ui.theme.premiumCrop
import pe.lee.feature.sharecard.ui.theme.premiumThemes

internal object Artwork {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024 + 1
    }

    fun invalidatePack() {
        for (id in 60..67) cache.remove(id.toString())
    }

    fun paint(context: Context, canvas: Canvas, d: Design, height: Float, zoom: Float) {
        val key = d.photo.ifBlank { d.style.toString() }
        val bitmap = cache.get(key) ?: load(context, d)?.also { cache.put(key, it) }
        if (bitmap == null) {
            gradient(canvas, d.style, height)
            return
        }
        val scale = maxOf(1080f / bitmap.width, height / bitmap.height) * zoom
        val x = (1080 - bitmap.width * scale) * if (d.style == 0) .75f else .5f
        val y = (height - bitmap.height * scale) * if (d.style >= FIRST_PRINT) .5f else .6f
        val area = RectF(x, y, x + bitmap.width * scale, y + bitmap.height * scale)
        canvas.drawBitmap(bitmap, null, area, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun load(context: Context, d: Design): Bitmap? {
        if (d.photo.isNotBlank()) return personal(context, Uri.parse(d.photo))
        return local(context, d.style)
    }

    private fun local(context: Context, id: Int): Bitmap? {
        val (res, crop) = when (id) {
            in FIRST_PRINT until FIRST_PRINT + COLLECTIONS * PRINT_COUNT -> {
                val tile = (id - FIRST_PRINT) % PRINT_COUNT
                0 to PremiumCrop(tile % 4 * TILE + 1, tile / 4 * TILE + 1, TILE - 2, TILE - 2)
            }

            in 60..67 -> 0 to PremiumCrop(id % 4 * 384 + 2, (id - 60) / 4 * 512 + 2, 380, 508)
            in 0..7 -> R.drawable.studio_art to PremiumCrop(id % 4 * 384 + 2, id / 4 * 512 + 2, 380, 508)
            in 8..47 -> R.drawable.quote_premium_atlas to premiumCrop(premiumThemes[id - 8])
            in 48..57 -> R.drawable.quote_editorial_atlas to editorialCrop(editorialThemes[id - 48])
            else -> return null
        }
        val rect = Rect(crop.left, crop.top, crop.left + crop.width, crop.top + crop.height)
        val source = if (res == 0) {
            val group = (id - FIRST_PRINT) / PRINT_COUNT
            val asset = if (id >= FIRST_PRINT) "v1/$group.webp" else "peru.webp"
            try {
                context.assets.open(asset)
            } catch (_: FileNotFoundException) {
                val file = if (id >= FIRST_PRINT) collectionFile(context, group) else packFile(context)
                file.takeIf { it.isFile }?.inputStream()
            }
        } else {
            context.resources.openRawResource(res)
        }
        return source?.use {
            val decoder = checkNotNull(BitmapRegionDecoder.newInstance(it, false))
            try {
                decoder.decodeRegion(rect, BitmapFactory.Options())
            } finally {
                decoder.recycle()
            }
        }
    }

    private fun personal(context: Context, uri: Uri): Bitmap {
        require(uri.scheme == "content")
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        fun decode() = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        decode()
        require(options.outWidth in 1..50000 && options.outHeight in 1..50000)
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1600) options.inSampleSize *= 2
        return checkNotNull(decode())
    }

    private fun gradient(canvas: Canvas, id: Int, height: Float) {
        val hue = (id * 137 % 360).toFloat()
        val a = Color.HSVToColor(floatArrayOf(hue, .48f, .24f))
        val b = Color.HSVToColor(floatArrayOf((hue + 42) % 360, .78f, .86f))
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        brush.shader = LinearGradient(0f, 0f, 1080f, height, a, b, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1080f, height, brush)
        brush.shader = null
        brush.color = 0x33ffffff
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 3f
        repeat(18) { canvas.drawCircle((id * 91 % 1080).toFloat(), height * .93f, 92f + it * (8 + id % 17), brush) }
    }
}
