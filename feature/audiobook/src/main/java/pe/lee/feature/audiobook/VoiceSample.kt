package pe.lee.feature.audiobook

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import pe.lee.core.domain.audiobook.NarrationLine
import pe.lee.core.domain.audiobook.SpeechAudio

/** Plays the beginning of a chapter with the chosen voices, before committing hours of work. */
internal object VoiceSample {
    private const val SECONDS = 45
    private const val BUFFER_SECONDS = 1
    private const val MILLIS = 1000L
    private const val RATE = VoiceEngine.SAMPLE_RATE

    suspend fun play(context: Context, cast: VoiceCast, lines: List<NarrationLine>, words: Map<String, String>) {
        val job = kotlin.coroutines.coroutineContext[Job]
        val isActive = { job?.isActive != false }
        val track = track()
        try {
            track.play()
            VoiceEngine(context).use { engine ->
                var remaining = RATE * SECONDS
                for (line in lines) {
                    if (remaining <= 0 || !isActive()) break
                    val audio = engine.speak(line.text, cast.voice(line.role), words) + SpeechAudio.silence(line.pauseMs, RATE)
                    write(track, audio, isActive)
                    remaining -= audio.size
                }
            }
            track.stop()
            delay(BUFFER_SECONDS * MILLIS)
        } finally {
            track.release()
        }
    }

    private fun track(): AudioTrack {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        return AudioTrack.Builder()
            .setAudioAttributes(attributes.build())
            .setAudioFormat(format.build())
            .setBufferSizeInBytes(RATE * Short.SIZE_BYTES * BUFFER_SECONDS)
            .build()
    }

    /** Writes in short blocks so the sample stops as soon as it is asked to. */
    private fun write(track: AudioTrack, audio: ShortArray, isActive: () -> Boolean) {
        var position = 0
        while (position < audio.size && isActive()) {
            val written = track.write(audio, position, minOf(audio.size - position, RATE / 4))
            if (written <= 0) break
            position += written
        }
    }
}
