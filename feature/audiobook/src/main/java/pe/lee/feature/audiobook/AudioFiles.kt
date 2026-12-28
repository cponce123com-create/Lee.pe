package pe.lee.feature.audiobook

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/** Compresses narrated chapters and joins them without encoding twice. */
internal object AudioFiles {
    private const val BIT_RATE = 64_000
    private const val TIMEOUT_US = 10_000L
    private const val MICROS = 1_000_000L
    private const val MILLIS = 1000L
    private const val BYTES_PER_SAMPLE = 2
    private const val MAX_INPUT = 16 * 1024
    private const val SAMPLE_BUFFER = 256 * 1024
    private const val SAMPLES_PER_FRAME = 1024L

    fun encode(pcm: File, target: File, sampleRate: Int, isActive: () -> Boolean) {
        val partial = File(target.path + ".part")
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_INPUT)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val muxer = MediaMuxer(partial.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                pcm.inputStream().buffered().use { Encoding(codec, muxer, it, sampleRate).run(isActive) }
                muxer.stop()
            } finally {
                muxer.release()
            }
            if (!partial.renameTo(target)) throw IOException("Could not store ${target.name}")
        } finally {
            codec.release()
            partial.delete()
        }
    }

    private class Encoding(
        private val codec: MediaCodec,
        private val muxer: MediaMuxer,
        private val input: InputStream,
        private val sampleRate: Int,
    ) {
        private val info = MediaCodec.BufferInfo()
        private val chunk = ByteArray(MAX_INPUT / 2)
        private var bytesRead = 0L
        private var inputEnded = false
        private var track = -1

        fun run(isActive: () -> Boolean) {
            while (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) {
                if (!isActive()) throw InterruptedException()
                if (!inputEnded) feed()
                drain()
            }
        }

        private fun feed() {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index < 0) return
            val buffer = codec.getInputBuffer(index) ?: return
            val count = input.readNBytesCompat(chunk, minOf(chunk.size, buffer.capacity()) / BYTES_PER_SAMPLE * BYTES_PER_SAMPLE)
            val time = bytesRead / BYTES_PER_SAMPLE * MICROS / sampleRate
            buffer.clear()
            buffer.put(chunk, 0, count)
            bytesRead += count
            inputEnded = count == 0
            codec.queueInputBuffer(index, 0, count, time, if (inputEnded) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
        }

        private fun drain() {
            val index = codec.dequeueOutputBuffer(info, if (inputEnded) TIMEOUT_US else 0)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
            }
            if (index < 0) {
                info.flags = 0
                return
            }
            val configuration = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            if (info.size > 0 && !configuration) {
                codec.getOutputBuffer(index)?.let { muxer.writeSampleData(track, it, info) }
            }
            codec.releaseOutputBuffer(index, false)
        }
    }

    /** Fills [target] unless the stream ends, so 16-bit samples are never cut in half. */
    private fun InputStream.readNBytesCompat(target: ByteArray, limit: Int): Int {
        var total = 0
        while (total < limit) {
            val count = read(target, total, limit - total)
            if (count < 0) break
            total += count
        }
        return total
    }

    /** Returns the start of each part in milliseconds. */
    fun join(parts: List<File>, target: File, sampleRate: Int, isActive: () -> Boolean): List<Long> {
        val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val joining = Joining(muxer, sampleRate)
            val starts = parts.map { joining.append(it, isActive) }
            if (!isActive()) throw InterruptedException()
            muxer.stop()
            return starts
        } finally {
            muxer.release()
        }
    }

    private class Joining(private val muxer: MediaMuxer, private val sampleRate: Int) {
        private val buffer = ByteBuffer.allocateDirect(SAMPLE_BUFFER)
        private val info = MediaCodec.BufferInfo()
        private var track = -1
        private var frames = 0L

        fun append(part: File, isActive: () -> Boolean): Long {
            val start = frames * SAMPLES_PER_FRAME * MILLIS / sampleRate
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(part.path)
                extractor.selectTrack(0)
                if (track < 0) {
                    track = muxer.addTrack(extractor.getTrackFormat(0))
                    muxer.start()
                }
                while (isActive() && copyFrame(extractor)) extractor.advance()
            } finally {
                extractor.release()
            }
            return start
        }

        /** Counting frames avoids gaps between chapters and accumulated rounding. */
        private fun copyFrame(extractor: MediaExtractor): Boolean {
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) return false
            info.set(0, size, frames * SAMPLES_PER_FRAME * MICROS / sampleRate, MediaCodec.BUFFER_FLAG_KEY_FRAME)
            muxer.writeSampleData(track, buffer, info)
            frames++
            return true
        }
    }
}
