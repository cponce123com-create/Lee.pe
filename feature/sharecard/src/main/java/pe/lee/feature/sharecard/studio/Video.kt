@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File

private const val FPS = 10
private const val AVC = "video/avc"

internal class Video(private val file: File, private val plan: Sequence, private val audio: Soundtrack?) {
    private val info = MediaCodec.BufferInfo()
    private val pixels = IntArray(plan.width)
    private var track = -1
    private var last = 0L

    fun write(frames: Frames, report: (Int) -> Unit) {
        val format = MediaFormat.createVideoFormat(AVC, plan.width, plan.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, plan.width * 3500)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(AVC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                pump(codec, muxer, frames, report)
                audio?.writeUntil(muxer, Long.MAX_VALUE)
                muxer.stop()
            } finally {
                muxer.release()
            }
        } finally {
            codec.release()
        }
    }

    private fun pump(codec: MediaCodec, muxer: MediaMuxer, frames: Frames, report: (Int) -> Unit) {
        val count = plan.seconds * FPS
        var next = 0
        last = System.nanoTime()
        while (true) {
            report(next.coerceAtMost(count) * 99 / count)
            val index = if (next <= count) codec.dequeueInputBuffer(10000) else -1
            if (index >= 0) {
                val time = next * 1000000L / FPS
                if (next == count) {
                    codec.queueInputBuffer(index, 0, 0, time, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                } else {
                    val bitmap = frames.render(next.toFloat() / count)
                    fill(checkNotNull(codec.getInputImage(index)), bitmap)
                    codec.queueInputBuffer(index, 0, plan.width * plan.height * 3 / 2, time, 0)
                }
                next++
                last = System.nanoTime()
            }
            if (drain(codec, muxer)) break
            check(System.nanoTime() - last < 30000000000L)
        }
    }

    private fun drain(codec: MediaCodec, muxer: MediaMuxer): Boolean {
        val index = codec.dequeueOutputBuffer(info, 10000)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            track = muxer.addTrack(codec.outputFormat)
            audio?.attach(muxer)
            muxer.start()
        } else if (index >= 0) {
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                audio?.writeUntil(muxer, info.presentationTimeUs)
                muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(index)), info)
            }
            codec.releaseOutputBuffer(index, false)
            last = System.nanoTime()
            return info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        }
        return false
    }

    private fun fill(image: Image, bitmap: Bitmap) {
        val planes = image.planes
        val buffers = planes.map { it.buffer }
        val step = planes.map { it.pixelStride }.toIntArray()
        val rows = planes.map { it.rowStride }.toIntArray()
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(pixels, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (x in pixels.indices) {
                val rgb = pixels[x]
                val r = rgb shr 16 and 255
                val g = rgb shr 8 and 255
                val b = rgb and 255
                buffers[0].put(y * rows[0] + x * step[0], (16 + (66 * r + 129 * g + 25 * b + 128) / 256).toByte())
                if (x % 2 == 0 && y % 2 == 0) {
                    buffers[1].put(y / 2 * rows[1] + x / 2 * step[1], (128 + (-38 * r - 74 * g + 112 * b) / 256).toByte())
                    buffers[2].put(y / 2 * rows[2] + x / 2 * step[2], (128 + (112 * r - 94 * g - 18 * b) / 256).toByte())
                }
            }
        }
    }
}
