@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

internal data class Sound(val bed: Int = 0, val voice: Boolean = false, val volume: Float = .4f)

internal class Mixer(private val plan: Sequence, private val speech: ShortArray?) {
    private val random = Random(43)
    private val tones = doubleArrayOf(220.0, 329.63, 440.0, 493.88, 392.0, 329.63, 293.66, 246.94)
    private var low = 0.0

    fun sample(index: Int): Short {
        val time = index.toDouble() / SAMPLE_RATE
        val fade = minOf(time * 2, (plan.seconds - time) * 2, 1.0)
        val noise = random.nextDouble(-1.0, 1.0)
        low = low * .97 + noise * .03
        val ambient = when (plan.sound.bed) {
            1 -> sin(PI * 2 * tones[time.toInt() % tones.size] * time) * sin(PI * (time % 1)) * .45
            2 -> noise * .22 + low
            3 -> low * (2 + sin(time * 1.3))
            4 -> low + sin(PI * 2 * (2100 + 30 * sin(time)) * time) * maxOf(0.0, sin(time * 4) - .88)
            5 -> low + if (noise > .998) .48 else 0.0
            else -> 0.0
        }
        val voice = speech?.get(index)?.toInt() ?: 0
        val mixed = voice + ambient * plan.sound.volume * 28000 * fade
        return mixed.toInt().coerceIn(-32768, 32767).toShort()
    }
}

internal class Soundtrack(private val plan: Sequence, speech: ShortArray?) {
    private val mixer = Mixer(plan, speech)
    private val packets = ArrayDeque<Pair<Long, ByteArray>>()
    private lateinit var format: MediaFormat
    private var track = -1

    fun prepare(report: (Int) -> Unit) {
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val input = MediaFormat.createAudioFormat(mime, SAMPLE_RATE, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, 96000)
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        }
        val codec = MediaCodec.createEncoderByType(mime)
        try {
            codec.configure(input, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            compress(codec, report)
        } finally {
            codec.release()
        }
    }

    private fun compress(codec: MediaCodec, report: (Int) -> Unit) {
        val total = plan.seconds * SAMPLE_RATE
        val info = MediaCodec.BufferInfo()
        var cursor = 0
        val start = System.nanoTime()
        while (true) {
            check(System.nanoTime() - start < 90000000000L)
            report(0)
            val index = if (cursor <= total) codec.dequeueInputBuffer(2000) else -1
            if (index >= 0) {
                val buffer = checkNotNull(codec.getInputBuffer(index)).order(ByteOrder.LITTLE_ENDIAN)
                val count = minOf(total - cursor, buffer.remaining() / 2, 4096)
                repeat(count) { buffer.putShort(mixer.sample(cursor + it)) }
                val flags = if (count == 0) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                codec.queueInputBuffer(index, 0, count * 2, cursor * 1000000L / SAMPLE_RATE, flags)
                cursor += maxOf(count, 1)
            }
            val out = codec.dequeueOutputBuffer(info, 2000)
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.outputFormat
            if (out >= 0) {
                capture(codec, out, info)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
    }

    private fun capture(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.presentationTimeUs >= 0) {
            val bytes = ByteArray(info.size)
            checkNotNull(codec.getOutputBuffer(index)).get(bytes)
            packets.add(info.presentationTimeUs to bytes)
        }
        codec.releaseOutputBuffer(index, false)
    }

    fun attach(muxer: MediaMuxer) {
        check(packets.isNotEmpty())
        track = muxer.addTrack(format)
    }

    fun writeUntil(muxer: MediaMuxer, time: Long) {
        while (packets.isNotEmpty() && packets.first().first <= time) {
            val (pts, bytes) = packets.removeFirst()
            val info = MediaCodec.BufferInfo().apply { set(0, bytes.size, pts, 0) }
            muxer.writeSampleData(track, ByteBuffer.wrap(bytes), info)
        }
    }
}
