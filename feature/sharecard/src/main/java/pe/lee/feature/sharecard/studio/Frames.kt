@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class Frames(context: Context, private val plan: Sequence) {
    private val renderer = Poster(context)
    private val frame = Bitmap.createBitmap(plan.width, plan.height, Bitmap.Config.ARGB_8888)
    private val overlay by lazy { Bitmap.createBitmap(plan.width, plan.height, Bitmap.Config.ARGB_8888) }

    fun render(fraction: Float): Bitmap {
        val time = fraction.coerceIn(0f, .999999f) * plan.scenes
        val index = time.toInt()
        val local = time - index
        val zoom = if (plan.effect == 2) 1 + local * .14f else 1f
        val card = if (plan.series) plan.at(index) else plan.design
        check(renderer.draw(frame, card, zoom))
        if (plan.effect == 1 && local > .8f && index < plan.scenes - 1) {
            check(renderer.draw(overlay, plan.at(index + 1)))
            val brush = Paint().apply { alpha = ((local - .8f) * 1275).toInt().coerceIn(0, 255) }
            Canvas(frame).drawBitmap(overlay, 0f, 0f, brush)
        }
        return frame
    }
}

internal suspend fun encode(context: Context, file: File, plan: Sequence, report: (Int) -> Unit) {
    require(plan.pages.isNotEmpty() && plan.scenes <= 20)
    val frames = Frames(context, plan)
    when (plan.output) {
        Output.MP4 -> {
            val speech = if (plan.sound.voice) narrate(context, plan) else null
            val audio = if (speech == null && plan.sound.bed == 0) null else Soundtrack(plan, speech)
            audio?.prepare(report)
            Video(file, plan, audio).write(frames, report)
        }
        Output.GIF, Output.ANIMATED -> animation(file, plan, frames, report)
        Output.ZIP -> ZipOutputStream(file.outputStream().buffered()).use { zip ->
            repeat(plan.scenes) { i ->
                report(i * 100 / plan.scenes)
                zip.putNextEntry(ZipEntry("Lee.pe-${i + 1}.png"))
                check(frames.render((i + .1f) / plan.scenes).compress(Bitmap.CompressFormat.PNG, 100, zip))
                zip.closeEntry()
            }
        }
        else -> file.outputStream().buffered().use {
            val format = listOf(Bitmap.CompressFormat.PNG, Bitmap.CompressFormat.JPEG, Bitmap.CompressFormat.WEBP)[plan.output.ordinal]
            check(frames.render(0f).compress(format, 94, it))
        }
    }
    report(100)
}
