package pe.lee.feature.audiobook

import android.content.Context
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import pe.lee.core.domain.audiobook.SpanishSpeech
import pe.lee.core.domain.audiobook.SpeechAudio

/** Generates speech on the phone, without sending the book anywhere. Use it from a single thread. */
internal class VoiceEngine(context: Context) : Closeable {
    private val folder = VoicePack.folder(context).also {
        // The native engine ends the whole process when a file is missing.
        check(VoicePack.isReady(context)) { "The voices are not downloaded" }
    }
    private val voices = mutableMapOf<Int, FloatArray>()
    private val tts = OfflineTts(
        config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                pocket = OfflineTtsPocketModelConfig(
                    lmFlow = path("lm_flow.int8.onnx"),
                    lmMain = path("lm_main.int8.onnx"),
                    encoder = path("encoder.onnx"),
                    decoder = path("decoder.int8.onnx"),
                    textConditioner = path("text_conditioner.onnx"),
                    vocabJson = path("vocab.json"),
                    tokenScoresJson = path("token_scores.json"),
                ),
                numThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, MAX_THREADS),
            ),
        ),
    )

    private fun path(name: String) = File(folder, name).path

    /** Tries again when the voice stops early or rambles, and keeps the last attempt if none is convincing. */
    fun speak(text: String, voice: Int, words: Map<String, String> = emptyMap()): ShortArray {
        val spoken = SpanishSpeech.prepare(text, words)
        if (spoken.none { it.isLetterOrDigit() }) return ShortArray(0)
        var result = ShortArray(0)
        for (attempt in 1..MAX_ATTEMPTS) {
            val audio = tts.generateWithConfig(
                spoken,
                GenerationConfig(
                    silenceScale = 1f,
                    referenceAudio = voices.getOrPut(voice) { load(voice) },
                    referenceSampleRate = SAMPLE_RATE,
                    numSteps = STEPS,
                    extra = mapOf(
                        "max_frames" to (BASE_FRAMES + spoken.length * 2).coerceAtMost(MAX_FRAMES).toString(),
                        "seed" to attempt.toString(),
                        "temperature" to (if (spoken.length < SHORT_LINE) CALM[1] else CALM[attempt - 1]).toString(),
                    ),
                ),
            )
            check(audio.sampleRate == SAMPLE_RATE) { "Unexpected sample rate: ${audio.sampleRate}" }
            result = SpeechAudio.finish(audio.samples, SAMPLE_RATE)
            if (SpeechAudio.isPlausible(spoken, result.size, SAMPLE_RATE)) break
        }
        return result
    }

    /** Each file already holds the encoded voice, so the phone does not need the 40 MB encoder. */
    private fun load(voice: Int): FloatArray {
        val values = ByteBuffer.wrap(File(folder, "voz_$voice.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(values.remaining()).also { values.get(it) }
    }

    override fun close() = tts.release()

    companion object {
        const val SAMPLE_RATE = 24_000

        /** The model was made for a single step: more of them take longer and sound the same. */
        private const val STEPS = 1

        /** Freedom of the voice in each attempt. Loose words and second attempts need a calmer reading. */
        private val CALM = listOf(0.7f, 0.5f, 0.4f)
        private const val SHORT_LINE = 30
        private const val MAX_THREADS = 4
        private const val MAX_ATTEMPTS = 3
        private const val BASE_FRAMES = 60
        private const val MAX_FRAMES = 500
    }
}
