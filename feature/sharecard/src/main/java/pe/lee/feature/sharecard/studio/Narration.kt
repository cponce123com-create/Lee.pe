@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

import android.content.Context
import android.media.AudioFormat
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout

internal const val SAMPLE_RATE = 44100

internal suspend fun narrate(context: Context, plan: Sequence): ShortArray = withTimeout(90000L) {
    val ready = CompletableDeferred<Int>()
    val engine = TextToSpeech(context) { ready.complete(it) }
    try {
        check(ready.await() == TextToSpeech.SUCCESS)
        val voice = engine.voices.first { !it.isNetworkConnectionRequired && it.locale.language == "es" }
        check(engine.setVoice(voice) == TextToSpeech.SUCCESS)
        val samples = ShortArray(plan.seconds * SAMPLE_RATE)
        for ((index, page) in plan.pages.withIndex()) {
            val start = (index * plan.scenes + plan.pages.size - 1) / plan.pages.size
            val end = ((index + 1) * plan.scenes + plan.pages.size - 1) / plan.pages.size
            val from = (samples.size.toLong() * start / plan.scenes).toInt()
            val to = (samples.size.toLong() * end / plan.scenes).toInt()
            val speech = synthesize(context, engine, page)
            val speed = maxOf(speech.rate.toDouble() / SAMPLE_RATE, speech.pcm.size.toDouble() / (to - from))
            require(speed <= 1.6 * speech.rate / SAMPLE_RATE)
            for (i in from until to) {
                val pos = ((i - from) * speed).toInt()
                if (pos >= speech.pcm.size) break
                samples[i] = speech.pcm[pos]
            }
        }
        samples
    } finally {
        engine.stop()
        engine.shutdown()
    }
}

private data class Speech(val pcm: ShortArray, val rate: Int)

private suspend fun synthesize(context: Context, engine: TextToSpeech, page: String): Speech {
    val result = CompletableDeferred<Speech>()
    val file = File.createTempFile("voice", ".wav", context.cacheDir)
    try {
        engine.setOnUtteranceProgressListener(VoiceCapture(result))
        check(engine.synthesizeToFile(page, Bundle(), file, file.name) == TextToSpeech.SUCCESS)
        return result.await()
    } finally {
        file.delete()
    }
}

private class VoiceCapture(private val result: CompletableDeferred<Speech>) : UtteranceProgressListener() {
    private val bytes = ByteArrayOutputStream()
    private var rate = 0

    override fun onStart(utteranceId: String) = Unit

    override fun onBeginSynthesis(utteranceId: String, sampleRateInHz: Int, audioFormat: Int, channelCount: Int) {
        if (channelCount == 1 && audioFormat == AudioFormat.ENCODING_PCM_16BIT) rate = sampleRateInHz
    }

    override fun onAudioAvailable(utteranceId: String, audio: ByteArray) {
        if (bytes.size() < 6000000) bytes.write(audio) else onError(utteranceId)
    }

    override fun onDone(utteranceId: String) {
        if (rate == 0 || bytes.size() == 0) {
            onError(utteranceId)
        } else {
            val data = ByteBuffer.wrap(bytes.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val samples = ShortArray(data.remaining())
            data.get(samples)
            result.complete(Speech(samples, rate))
        }
    }

    @Deprecated("Android callback")
    override fun onError(utteranceId: String) {
        result.completeExceptionally(IllegalStateException("TTS"))
    }
}
