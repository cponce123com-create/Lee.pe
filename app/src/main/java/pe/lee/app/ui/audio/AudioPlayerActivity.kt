package pe.lee.app.ui.audio

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import pe.lee.app.LeePeApplication
import pe.lee.app.R
import pe.lee.app.data.local.OfflineBookStore
import pe.lee.app.data.repository.AudioProgressStore
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.ui.formatPlaybackSpeed
import pe.lee.app.ui.reader.readerSafeDrawingInsets
import pe.lee.app.ui.theme.LeePeTheme

class AudioPlayerActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var audioViewModel: AudioPlayerViewModel? = null
    private val controllerState = mutableStateOf<MediaController?>(null)
    private val connectionError = mutableStateOf<String?>(null)
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri = intent.data
        if (uri == null) {
            finish()
            return
        }
        val container = (application as LeePeApplication).container
        val audioViewModel = ViewModelProvider(this, container.viewModelFactory)
            .get(AudioPlayerViewModel::class.java)
        this.audioViewModel = audioViewModel
        val playbackUri = intent.getStringExtra(OfflineBookStore.EXTRA_COPY_URI)?.let(Uri::parse) ?: uri
        val title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.audio_default_title)
        setContent {
            LeePeTheme {
                AudioPlayerScreen(
                    title = title,
                    bookId = uri.toString(),
                    controller = controllerState.value,
                    viewModel = audioViewModel,
                    error = connectionError.value,
                    onClose = { finish() },
                )
            }
        }
        requestNotificationPermissionIfNeeded()

        val token = SessionToken(this, ComponentName(this, AudioPlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (controllerFuture !== future || isFinishing || isDestroyed) return@addListener
            try {
                val controller = future.get()
                val mediaId = uri.toString()
                if (controller.currentMediaItem?.mediaId != mediaId) {
                    val item = MediaItem.Builder()
                        .setMediaId(mediaId)
                        .setUri(playbackUri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(title)
                                .build(),
                        )
                        .build()
                    controller.setMediaItem(item, AudioProgressStore.get(this, mediaId))
                    val speed = container.settings.getFloat(SettingsRepository.Store.LIBRARY, "audio-speed:$mediaId", 1f)
                    controller.setPlaybackSpeed(validAudioSpeed(speed))
                    controller.prepare()
                    controller.play()
                }
                audioViewModel.attach(controller, mediaId)
                controllerState.value = controller
            } catch (_: Exception) {
                connectionError.value = getString(R.string.audio_connection_failed)
                audioViewModel.showError(connectionError.value)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onStart() {
        super.onStart()
        audioViewModel?.setVisible(true)
    }

    override fun onStop() {
        audioViewModel?.setVisible(false)
        super.onStop()
    }

    override fun onDestroy() {
        // Detach before releasing: the ViewModel survives rotation and must not
        // keep polling a controller that is about to be released.
        audioViewModel?.detach()
        audioViewModel = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controllerState.value = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TITLE = "pe.lee.app.audio.TITLE"
    }
}

private const val SLEEP_TIMER_15_MINUTES = 15
private const val SLEEP_TIMER_30_MINUTES = 30
private const val SLEEP_TIMER_45_MINUTES = 45
private const val SLEEP_TIMER_60_MINUTES = 60
private val SLEEP_TIMER_OPTIONS_MINUTES = listOf(
    SLEEP_TIMER_15_MINUTES,
    SLEEP_TIMER_30_MINUTES,
    SLEEP_TIMER_45_MINUTES,
    SLEEP_TIMER_60_MINUTES,
)

@Composable
@Suppress("CyclomaticComplexMethod")
private fun AudioPlayerScreen(
    title: String,
    bookId: String,
    controller: MediaController?,
    viewModel: AudioPlayerViewModel,
    error: String?,
    onClose: () -> Unit,
) {
    val playerState by viewModel.state.collectAsStateWithLifecycle()
    var sliderPosition by remember(controller) { mutableFloatStateOf(0f) }
    var scrubbing by remember(controller) { mutableStateOf(false) }
    val speeds = audioSpeeds
    val context = LocalContext.current
    var sleepTimerMenuExpanded by remember(controller) { mutableStateOf(false) }

    LaunchedEffect(playerState.replaced) {
        if (playerState.replaced) onClose()
    }

    LaunchedEffect(playerState.positionMs, scrubbing) {
        if (!scrubbing) sliderPosition = playerState.positionMs.toFloat()
    }

    Surface(Modifier.fillMaxSize().readerSafeDrawingInsets(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.audio_back))
                }
                Text(stringResource(R.string.audio_player_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }

            Column(
                Modifier.fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(224.dp).clip(RoundedCornerShape(34.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF702EFF), Color(0xFF087FAF)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Headphones, contentDescription = null, tint = Color.White, modifier = Modifier.size(100.dp))
                }
                Spacer(Modifier.height(28.dp))
                Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(
                    stringResource(R.string.audio_local_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (controller == null && error == null) {
                    Text(
                        stringResource(R.string.audio_connecting),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                (playerState.error ?: playerState.errorMessageRes?.let { stringResource(it) } ?: error)?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Slider(
                    value = sliderPosition.coerceAtMost(playerState.durationMs.toFloat()),
                    onValueChange = {
                        scrubbing = true
                        sliderPosition = it
                    },
                    onValueChangeFinished = {
                        viewModel.seekTo(sliderPosition.toLong().coerceIn(0L, playerState.durationMs.coerceAtLeast(0L)))
                        scrubbing = false
                    },
                    valueRange = 0f..playerState.durationMs.coerceAtLeast(1L).toFloat(),
                    enabled = controller != null && playerState.durationMs > 0L,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatTime(if (scrubbing) sliderPosition.toLong() else playerState.positionMs),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    val position = if (scrubbing) sliderPosition.toLong() else playerState.positionMs
                    val remaining = listeningTimeLeft(playerState.durationMs, position, playerState.speed)
                    Text(
                        stringResource(R.string.audio_remaining_speed, formatTime(remaining)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = controller != null, onClick = {
                        viewModel.seekTo(skipAudio(playerState.positionMs, playerState.durationMs, forward = false))
                    }) {
                        Icon(
                            Icons.Default.Replay10,
                            contentDescription = stringResource(R.string.audio_rewind_10),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(
                        enabled = controller != null,
                        onClick = { viewModel.playPause() },
                        modifier = Modifier.padding(horizontal = 22.dp).size(76.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(
                            if (playerState.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playerState.playing) {
                                stringResource(
                                    R.string.audio_pause,
                                )
                            } else {
                                stringResource(R.string.audio_play)
                            },
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    IconButton(enabled = controller != null, onClick = {
                        viewModel.seekTo(skipAudio(playerState.positionMs, playerState.durationMs, forward = true))
                    }) {
                        Icon(
                            Icons.Default.Forward10,
                            contentDescription = stringResource(R.string.audio_forward_10),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.audio_speed), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(enabled = controller != null, onClick = {
                        val index = speeds.indexOf(playerState.speed).coerceAtLeast(0)
                        val next = speeds[(index + 1) % speeds.size]
                        if (controller?.currentMediaItem?.mediaId == bookId) {
                            viewModel.setSpeed(next)
                            SettingsRepository(context).apply(SettingsRepository.Store.LIBRARY) { putFloat("audio-speed:$bookId", next) }
                        }
                    }) {
                        Text("${formatPlaybackSpeed(playerState.speed)}×", fontWeight = FontWeight.Bold)
                    }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(
                        enabled = controller != null,
                        onClick = { sleepTimerMenuExpanded = true },
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null)
                        Text(
                            stringResource(R.string.audio_sleep_timer),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = sleepTimerMenuExpanded,
                        onDismissRequest = { sleepTimerMenuExpanded = false },
                    ) {
                        SLEEP_TIMER_OPTIONS_MINUTES.forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.audio_sleep_timer_minutes, minutes)) },
                                onClick = {
                                    context.startService(
                                        Intent(context, AudioPlaybackService::class.java)
                                            .setAction(AudioPlaybackService.ACTION_SET_SLEEP_TIMER)
                                            .putExtra(AudioPlaybackService.EXTRA_TIMER_BOOK, bookId)
                                            .putExtra(AudioPlaybackService.EXTRA_SLEEP_TIMER_MINUTES, minutes),
                                    )
                                    sleepTimerMenuExpanded = false
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.audio_sleep_timer_cancel)) },
                            onClick = {
                                context.startService(
                                    Intent(context, AudioPlaybackService::class.java)
                                        .setAction(AudioPlaybackService.ACTION_SET_SLEEP_TIMER)
                                        .putExtra(AudioPlaybackService.EXTRA_TIMER_BOOK, bookId)
                                        .putExtra(AudioPlaybackService.EXTRA_SLEEP_TIMER_MINUTES, 0),
                                )
                                sleepTimerMenuExpanded = false
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0L) / 1_000L
    val hours = seconds / 3_600L
    val minutes = (seconds % 3_600L) / 60L
    val remainder = seconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, remainder)
    } else {
        "%d:%02d".format(minutes, remainder)
    }
}
