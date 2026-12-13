package pe.lee.app.ui.audio

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pe.lee.app.LeePeApplication
import pe.lee.app.MainActivity
import pe.lee.app.data.repository.AudioProgressStore

@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var progressSaveJob: Job? = null
    private val sleepTimer = BookSleepTimer(serviceScope)
    private val checkpoints = AudioCheckpoints { id, position -> AudioProgressStore.put(this, id, position) }
    private val playback get() = (application as LeePeApplication).playback

    override fun onCreate() {
        super.onCreate()

        val exoPlayer = ExoPlayer.Builder(this).setWakeMode(C.WAKE_MODE_LOCAL).build()
        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true,
        )
        exoPlayer.setHandleAudioBecomingNoisy(true)
        player = exoPlayer
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    playback.activate(exoPlayer) { exoPlayer.pause() }
                    startProgressSaveLoop(exoPlayer)
                } else {
                    if (!exoPlayer.playWhenReady) playback.release(exoPlayer)
                    progressSaveJob?.cancel()
                    progressSaveJob = null
                    savePosition(exoPlayer)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) playback.activate(exoPlayer) { exoPlayer.pause() } else playback.release(exoPlayer)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    playback.release(exoPlayer)
                    sleepTimer.cancel()
                    savePosition(exoPlayer)
                }
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                val previousId = oldPosition.mediaItem?.mediaId
                if (!previousId.isNullOrBlank() && previousId != newPosition.mediaItem?.mediaId) {
                    checkpoints.leave(previousId, oldPosition.positionMs)
                }
                savePosition(exoPlayer)
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                sleepTimer.cancel()
                savePosition(exoPlayer)
                mediaItem?.let { item ->
                    val openPlayer = Intent(this@AudioPlaybackService, AudioPlayerActivity::class.java)
                        .setData(Uri.parse(item.mediaId))
                        .putExtra(AudioPlayerActivity.EXTRA_TITLE, item.mediaMetadata.title?.toString().orEmpty())
                    val playerIntent = PendingIntent.getActivity(
                        this@AudioPlaybackService,
                        item.mediaId.hashCode(),
                        openPlayer,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    mediaSession?.setSessionActivity(playerIntent)
                }
            }
        })

        val activityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(activityIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SET_SLEEP_TIMER) {
            sleepTimer.schedule(
                book = intent.getStringExtra(EXTRA_TIMER_BOOK),
                minutes = intent.getIntExtra(EXTRA_SLEEP_TIMER_MINUTES, 0),
                currentBook = { player?.currentMediaItem?.mediaId },
                pause = { player?.pause() },
            )
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        MediaSessionAccess.sessionFor(this, controllerInfo, mediaSession)

    override fun onDestroy() {
        player?.let {
            playback.release(it)
            savePosition(it)
        }
        serviceScope.cancel()
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun savePosition(player: Player) {
        checkpoints.save(player.currentMediaItem?.mediaId, player.currentPosition, player.playbackState == Player.STATE_ENDED)
    }

    private fun startProgressSaveLoop(player: ExoPlayer) {
        if (progressSaveJob?.isActive == true) return
        progressSaveJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                delay(PROGRESS_SAVE_INTERVAL_MS)
                if (player.isPlaying) savePosition(player)
            }
        }
    }

    companion object {
        const val ACTION_SET_SLEEP_TIMER = "pe.lee.app.audio.SET_SLEEP_TIMER"
        const val EXTRA_SLEEP_TIMER_MINUTES = "pe.lee.app.audio.SLEEP_TIMER_MINUTES"
        private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L
        const val EXTRA_TIMER_BOOK = "pe.lee.app.audio.TIMER_BOOK"
    }
}
