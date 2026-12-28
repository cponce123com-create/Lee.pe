package pe.lee.feature.audiobook

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface Recording {
    data object Idle : Recording

    data class Running(val projectId: String, val chapter: String, val fraction: Float) : Recording

    data class Paused(val projectId: String, val failed: Boolean) : Recording

    data class Finished(val projectId: String) : Recording
}

/** Keeps narrating with the screen off. Android can end it at any time; the project resumes where it stopped. */
class AudiobookService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var notifications: AudiobookNotifications

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifications = AudiobookNotifications(this)
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:audiobook")
            .apply { setReferenceCounted(false) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(EXTRA_PROJECT)
        when {
            intent?.action == ACTION_STOP || id == null -> stop(failed = false)
            job?.isActive != true -> start(id)
        }
        return START_NOT_STICKY
    }

    private fun start(id: String) {
        val project = AudiobookProject.withId(this, id)
        val title = project.book()?.title ?: getString(R.string.audiobook_title)
        showInForeground(notifications.progress(title, 0, id))
        state.value = Recording.Running(id, "", 0f)
        job = scope.launch {
            val outcome = runCatching {
                files.withLock {
                    wakeLock?.acquire(WAKE_LOCK_MS)
                    VoiceEngine(this@AudiobookService).use { engine ->
                        AudiobookMaker(project, getString(R.string.audiobook_voice_note), engine::speak, {
                            isActive
                        }) { chapter, fraction ->
                            if (isActive) publish(id, title, chapter, fraction)
                        }.run()
                    }
                }
            }
            // A pause was already published by stop().
            if (!isActive) return@launch
            outcome.exceptionOrNull()?.let { android.util.Log.e(TAG, "Narration failed (${it.javaClass.simpleName}: ${it.message})") }
            finish(if (outcome.isSuccess) Recording.Finished(id) else Recording.Paused(id, failed = true), title)
        }
    }

    private fun publish(id: String, title: String, chapter: String, fraction: Float) {
        wakeLock?.acquire(WAKE_LOCK_MS)
        state.value = Recording.Running(id, chapter, fraction)
        notifications.update(title, fraction, id)
    }

    private fun finish(result: Recording, title: String) {
        state.value = result
        release()
        if (result is Recording.Finished) notifications.showReady(title, result.projectId)
    }

    private fun stop(failed: Boolean) {
        val running = state.value as? Recording.Running
        job?.cancel()
        if (running != null) state.value = Recording.Paused(running.projectId, failed)
        release()
    }

    private fun release() {
        wakeLock?.takeIf { it.isHeld }?.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android 15 limits this work to six hours a day. The reader can continue later. */
    override fun onTimeout(startId: Int, fgsType: Int) = stop(failed = false)

    override fun onDestroy() {
        stop(failed = false)
        scope.cancel()
        super.onDestroy()
    }

    /** ServiceCompat discards the media processing type, and Android 15 then closes the app. */
    private fun showInForeground(notification: Notification) = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
            startForeground(AudiobookNotifications.PROGRESS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            startForeground(AudiobookNotifications.PROGRESS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else -> startForeground(AudiobookNotifications.PROGRESS, notification)
    }

    companion object {
        private const val TAG = "LeePeAudiobook"
        private const val EXTRA_PROJECT = "pe.lee.audiobook.PROJECT"
        private const val ACTION_STOP = "pe.lee.audiobook.STOP"
        private const val WAKE_LOCK_MS = 10L * 60 * 1000
        private val state = MutableStateFlow<Recording>(Recording.Idle)

        /** A paused narration still finishes its current line. Nobody else may touch the project files until then. */
        internal val files = Mutex()

        internal val recording: StateFlow<Recording> = state.asStateFlow()

        internal fun start(context: Context, projectId: String) = ContextCompat.startForegroundService(
            context,
            Intent(context, AudiobookService::class.java).putExtra(EXTRA_PROJECT, projectId),
        )

        internal fun pause(context: Context) {
            context.stopService(Intent(context, AudiobookService::class.java))
        }

        internal fun stopIntent(context: Context) = Intent(context, AudiobookService::class.java).setAction(ACTION_STOP)
    }
}
