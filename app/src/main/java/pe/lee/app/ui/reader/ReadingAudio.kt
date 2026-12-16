@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package pe.lee.app.ui.reader

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val BUFFER_SAMPLES = 1024
private const val TRACK_BYTES = 8192

@Composable
internal fun ReadingAudio(activity: ReaderActivity, tools: ReadingTools, session: EpubReaderSessionState) {
    val level = tools[Tool.LEVEL]
    val ambience = tools[Tool.AMBIENCE]
    val sound = tools[Tool.RUSTLE]
    val navigator = session.navigator.value
    val ready = !session.loading.value && !tools.open
    val audible = ready && level > 0 && !session.ttsIsPlaying.value
    val paged = session.epubPreferences.value.scroll != true
    LaunchedEffect(audible, level, ambience) {
        if (audible && ambience != 0) {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                playReadingAudio(ambience, 0, level)
            }
        }
    }
    LaunchedEffect(audible, navigator, level, sound, paged) {
        val rustling = sound != 0 && paged
        if (audible && navigator != null && rustling) {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                navigator.currentLocator.drop(1).collectLatest {
                    playReadingAudio(0, sound, level)
                }
            }
        }
    }
}

private fun readingTrack(): AudioTrack {
    val channel = AudioFormat.CHANNEL_OUT_MONO
    val encoding = AudioFormat.ENCODING_PCM_16BIT
    val minimum = AudioTrack.getMinBufferSize(READING_RATE, channel, encoding)
    val format = AudioFormat.Builder().setChannelMask(channel).setEncoding(encoding).setSampleRate(READING_RATE).build()
    val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
    return AudioTrack.Builder().setAudioAttributes(attributes.build()).setAudioFormat(format)
        .setBufferSizeInBytes(maxOf(TRACK_BYTES, minimum)).build()
}

private suspend fun playReadingAudio(room: Int, paper: Int, level: Int) = withContext(Dispatchers.IO) {
    try {
        val sound = ReadingSound(System.nanoTime().toInt())
        val track = readingTrack()
        try {
            val buffer = ShortArray(BUFFER_SAMPLES)
            val limit = if (paper == 0) Long.MAX_VALUE else (paperDuration(paper) * READING_RATE).toLong()
            var written = 0L
            track.play()
            while (currentCoroutineContext().isActive && written < limit) {
                sound.fill(buffer, room, paper, level)
                val count = track.write(buffer, 0, buffer.size)
                if (count <= 0) break
                written += count
            }
            if (currentCoroutineContext().isActive) track.stop() else track.pause()
        } finally {
            track.release()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IllegalStateException) {
        // Keep reading if the audio device becomes unavailable.
    } catch (_: IllegalArgumentException) {
        // This output device does not support the requested PCM format.
    }
}
