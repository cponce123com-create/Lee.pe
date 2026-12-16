package pe.lee.app.ui.audio

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.ExperimentalReadiumApi
import pe.lee.app.MainActivity
import pe.lee.app.data.repository.AudioProgressStore

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalReadiumApi::class)
class PlaybackServiceDeviceTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application

    @Test
    fun narrationCanReconnectAfterUnbindingWithoutStartingSpeech() = runBlocking {
        repeat(2) {
            val binding = TtsPlaybackService.bind(app)
            try {
                assertNull(binding.binder.currentSession)
            } finally {
                binding.unbind()
                binding.unbind()
            }
        }
    }

    @Test
    fun pausedSeekIsSavedByTheRealAudioService() {
        val file = File.createTempFile("audio-test", ".wav", app.cacheDir)
        val id = "content://test/${file.name}"
        try {
            file.writeBytes(silentWav())
            ActivityScenario.launch(MainActivity::class.java).use {
                runBlocking { verifyPlayback(id, file) }
            }
        } finally {
            AudioProgressStore.remove(app, id)
            file.delete()
        }
    }

    private suspend fun verifyPlayback(id: String, file: File) {
        val token = SessionToken(app, ComponentName(app, AudioPlaybackService::class.java))
        val future = withContext(Dispatchers.Main) { MediaController.Builder(app, token).buildAsync() }
        try {
            val player = future.get(20, TimeUnit.SECONDS)
            withContext(Dispatchers.Main) {
                player.setMediaItem(MediaItem.Builder().setMediaId(id).setUri(Uri.fromFile(file)).build())
                player.prepare()
                player.play()
                withTimeout(20_000L) {
                    while (!player.isPlaying || player.currentPosition < 100L) delay(50)
                }
                player.pause()
                player.seekTo(2_000L)
                withTimeout(10_000L) {
                    while (AudioProgressStore.get(app, id) != 2_000L) delay(50)
                }
                assertEquals(id, player.currentMediaItem?.mediaId)
                verifyPausedControls(player, id)
                player.clearMediaItems()
                withTimeout(10_000L) {
                    while (player.currentMediaItem != null) delay(50)
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                if (future.isDone && !future.isCancelled) runCatching { future.get().stop() }
                MediaController.releaseFuture(future)
            }
        }
    }

    private suspend fun verifyPausedControls(player: MediaController, id: String) {
        val model = AudioPlayerViewModel()
        try {
            model.setVisible(true)
            model.attach(player, id)
            model.setVisible(false)
            player.seekTo(1_000L)
            withTimeout(10_000L) {
                while (AudioProgressStore.get(app, id) != 1_000L) delay(50)
            }
            model.setVisible(true)
            assertEquals(1_000L, model.state.value.positionMs)
            val previousSpeed = player.playbackParameters.speed
            model.attach(player, "content://other/book")
            assertEquals(true, model.state.value.replaced)
            model.seekTo(0L)
            model.playPause()
            model.setSpeed(2f)
            assertEquals(1_000L, player.currentPosition)
            assertEquals(false, player.playWhenReady)
            assertEquals(previousSpeed, player.playbackParameters.speed, 0f)
        } finally {
            model.detach()
        }
        assertEquals(AudioPlayerState(), model.state.value)
    }

    private fun silentWav(): ByteArray {
        val sampleRate = 16000
        val length = sampleRate * 2 * 20
        return ByteBuffer.allocate(44 + length).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + length)
            .put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(length).array()
    }
}
