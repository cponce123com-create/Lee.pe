package pe.lee.app.ui.audio

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.media.AudioManager
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.readium.navigator.media.common.Media3Adapter
import org.readium.navigator.media.tts.AndroidTtsNavigator
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import pe.lee.app.LeePeApplication
import pe.lee.app.R
import pe.lee.app.ui.reader.ReaderActivity
import pe.lee.app.ui.reader.ReaderCheckpoints

@OptIn(ExperimentalReadiumApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class TtsPlaybackService : MediaSessionService() {
    class Session(
        val navigator: AndroidTtsNavigator,
        val publication: Publication,
        val mediaSession: MediaSession,
        val bookUri: String,
        val title: String,
        val releasePublication: () -> Unit,
        persist: (Locator) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        internal val timer = BookSleepTimer(scope)
        internal val checkpoints = ReaderCheckpoints(scope, persist)
        val sleepTimerMinutes = MutableStateFlow(0)
    }

    inner class ReaderBinder : Binder() {
        private val sessionState = MutableStateFlow<Session?>(null)
        val session: StateFlow<Session?> = sessionState.asStateFlow()
        val currentSession: Session? get() = sessionState.value

        fun openSession(
            navigator: AndroidTtsNavigator,
            publication: Publication,
            bookUri: String,
            title: String,
            releasePublication: () -> Unit,
        ) {
            closeSession()
            val launchIntent = Intent(this@TtsPlaybackService, ReaderActivity::class.java)
                .setData(android.net.Uri.parse(bookUri))
                .putExtra(ReaderActivity.EXTRA_TITLE, title)
            val pendingIntent = PendingIntent.getActivity(
                this@TtsPlaybackService,
                bookUri.hashCode(),
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val session = MediaSession.Builder(
                this@TtsPlaybackService,
                (navigator as Media3Adapter).asMedia3Player(),
            )
                .setSessionActivity(pendingIntent)
                .setId(bookUri.hashCode().toString())
                .build()
            try {
                addSession(session)
            } catch (error: IllegalStateException) {
                session.release()
                throw error
            }
            val activeSession = Session(navigator, publication, session, bookUri, title, releasePublication) { locator ->
                (application as LeePeApplication).persistReaderProgress(
                    uri = bookUri,
                    locator = locator.toJSON().toString(),
                    progress = locator.locations.totalProgression,
                    at = System.currentTimeMillis(),
                )
            }
            sessionState.value = activeSession
            activeBookUri = bookUri
            activeSession.scope.launch {
                navigator.currentLocator.collect { locator ->
                    if (sessionState.value === activeSession) activeSession.checkpoints.offer(locator)
                }
            }
            observePlayback(activeSession)
        }

        private fun observePlayback(activeSession: Session) {
            val navigator = activeSession.navigator
            activeSession.scope.launch {
                while (isActive) {
                    delay(WAKE_LOCK_RENEW_INTERVAL_MS)
                    val playback = navigator.playback.value
                    val playing = playback.playWhenReady &&
                        playback.state !is TtsNavigator.State.Ended &&
                        playback.state !is TtsNavigator.State.Failure
                    if (sessionState.value === activeSession) updateWakeLock(playing)
                }
            }
            activeSession.scope.launch {
                navigator.playback.collect { playback ->
                    if (sessionState.value !== activeSession) return@collect
                    val shouldHoldWakeLock = playback.playWhenReady &&
                        playback.state !is TtsNavigator.State.Ended &&
                        playback.state !is TtsNavigator.State.Failure
                    if (shouldHoldWakeLock) {
                        coordinator.activate(activeSession) { navigator.pause() }
                    } else {
                        coordinator.release(activeSession)
                        flush(activeSession)
                    }
                    updateWakeLock(shouldHoldWakeLock)
                    if (playback.state is TtsNavigator.State.Ended || playback.state is TtsNavigator.State.Failure) {
                        if (sessionState.value === activeSession) closeSession()
                    }
                }
            }
        }

        private fun flush(active: Session) {
            active.checkpoints.offer(active.navigator.currentLocator.value)
            active.checkpoints.flush()
        }

        fun setSleepTimer(expected: AndroidTtsNavigator?, minutes: Int) {
            val active = currentSession?.takeIf { it.navigator === expected } ?: return
            val safeMinutes = minutes.coerceIn(0, MAX_TIMER_MINUTES)
            active.sleepTimerMinutes.value = safeMinutes
            active.timer.schedule(
                book = active.bookUri,
                minutes = safeMinutes,
                currentBook = { currentSession?.takeIf { it === active }?.bookUri },
                pause = {
                    active.navigator.pause()
                    active.sleepTimerMinutes.value = 0
                },
            )
        }

        fun closeSession() {
            val activeSession = sessionState.value ?: return
            coordinator.release(activeSession)
            flush(activeSession)
            sessionState.value = null
            activeBookUri = null
            activeSession.timer.cancel()
            activeSession.sleepTimerMinutes.value = 0
            activeSession.scope.cancel()
            try {
                runCatching { activeSession.mediaSession.release() }
                    .onFailure { android.util.Log.e("LeePeTts", "Media session cleanup failed (" + it.javaClass.simpleName + ")") }
                runCatching { activeSession.navigator.close() }
                    .onFailure { android.util.Log.e("LeePeTts", "Navigator cleanup failed (" + it.javaClass.simpleName + ")") }
                runCatching { activeSession.releasePublication() }
                    .onFailure { android.util.Log.e("LeePeTts", "Publication cleanup failed (" + it.javaClass.simpleName + ")") }
            } finally {
                updateWakeLock(false)
            }
        }

        fun requestStop(expected: AndroidTtsNavigator?) {
            currentSession?.scope?.launch { stop(expected) }
        }

        fun stop(expected: AndroidTtsNavigator?) {
            if (expected == null || currentSession?.navigator !== expected) return
            closeSession()
            ServiceCompat.stopForeground(this@TtsPlaybackService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            this@TtsPlaybackService.stopSelf()
        }
    }

    class ServiceBinding internal constructor(
        val binder: TtsPlaybackService.ReaderBinder,
        private val application: Application,
        private val connection: ServiceConnection,
    ) {
        private var isBound = true

        fun unbind() {
            if (!isBound) return
            isBound = false
            runCatching { application.unbindService(connection) }
        }
    }

    private val coordinator get() = (application as LeePeApplication).playback
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) binder.currentSession?.navigator?.pause()
        }
    }
    private val binder by lazy { ReaderBinder() }
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:epub-tts")
            .apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?): IBinder? = if (intent?.action == SERVICE_INTERFACE) {
        // This action returns a plain local Binder used by Lee.pe's reader.
        // It does not expose an AIDL or Messenger interface to remote callers.
        super.onBind(intent)
        binder
    } else {
        super.onBind(intent)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        MediaSessionAccess.sessionFor(this, controllerInfo, binder.currentSession?.mediaSession)

    override fun onDestroy() {
        unregisterReceiver(noisyReceiver)
        binder.closeSession()
        updateWakeLock(false)
        wakeLock = null
        super.onDestroy()
    }

    private fun updateWakeLock(shouldHold: Boolean) {
        val lock = wakeLock ?: return
        if (shouldHold) {
            lock.acquire(WAKE_LOCK_TIMEOUT_MS)
        } else if (!shouldHold && lock.isHeld) {
            lock.release()
        }
    }

    companion object {
        const val SERVICE_INTERFACE = "pe.lee.app.ui.audio.TtsPlaybackService"

        /**
         * Book currently being narrated, if any. The reader reads it after a
         * rotation to re-attach its TTS panel to a session that kept playing.
         */
        @Volatile
        var activeBookUri: String? = null
            private set

        private const val MAX_TIMER_MINUTES = 60
        private const val CONNECTION_TIMEOUT_MS = 10_000L
        private const val WAKE_LOCK_RENEW_INTERVAL_MS = 10L * 60L * 1000L
        private const val WAKE_LOCK_TIMEOUT_MS = 30L * 60L * 1000L

        private fun serviceIntent(application: Application) =
            Intent(SERVICE_INTERFACE).setClass(application, TtsPlaybackService::class.java)

        /**
         * Binds only. Media3 promotes the service to foreground as soon as the
         * narration session becomes active, which also keeps it alive after the
         * reader unbinds. Calling `startService` from a background context would
         * throw `IllegalStateException` on Android 8+ (A-14), and a plain
         * `startForegroundService` without a ready notification risks the 5 s ANR.
         */
        suspend fun bind(application: Application): ServiceBinding {
            val result = CompletableDeferred<ReaderBinder>()
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder) {
                    result.complete(service as ReaderBinder)
                }

                override fun onServiceDisconnected(name: ComponentName?) = Unit

                override fun onNullBinding(name: ComponentName?) {
                    result.completeExceptionally(IllegalStateException(application.getString(R.string.tts_service_connection_failed)))
                }
            }
            val intent = serviceIntent(application)
            if (!application.bindService(intent, connection, Context.BIND_AUTO_CREATE)) {
                throw IllegalStateException(application.getString(R.string.tts_service_start_failed))
            }
            return try {
                val connected = withTimeoutOrNull(CONNECTION_TIMEOUT_MS) { result.await() }
                    ?: error(application.getString(R.string.tts_service_connection_failed))
                ServiceBinding(connected, application, connection)
            } catch (cancelled: CancellationException) {
                runCatching { application.unbindService(connection) }
                throw cancelled
            } catch (error: Exception) {
                runCatching { application.unbindService(connection) }
                throw error
            }
        }
    }
}
