package pe.lee.app.ui.audio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pe.lee.app.R

private const val POSITION_REFRESH_MS = 500L

data class AudioPlayerState(
    val playing: Boolean = false,
    val replaced: Boolean = false,
    val durationMs: Long = 0,
    val positionMs: Long = 0,
    val speed: Float = 1f,
    val error: String? = null,
    val errorMessageRes: Int? = null,
)

class AudioPlayerViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(AudioPlayerState())
    val state: StateFlow<AudioPlayerState> = mutableState.asStateFlow()
    private var controller: MediaController? = null
    private var listener: Player.Listener? = null
    private var expectedBook: String? = null
    private var visible = false
    private val updates = PlaybackUpdates(viewModelScope, POSITION_REFRESH_MS) { refreshPosition() }

    fun attach(controller: MediaController, book: String) {
        detach()
        this.controller = controller
        expectedBook = book
        val playerListener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (this@AudioPlayerViewModel.controller === controller) refreshPosition()
            }
        }
        listener = playerListener
        controller.addListener(playerListener)
        refreshPosition()
    }

    fun setVisible(value: Boolean) {
        visible = value
        refreshPosition()
    }

    private fun activePlayer(): MediaController? = controller?.takeIf { it.currentMediaItem?.mediaId == expectedBook }

    fun showError(message: String?) {
        mutableState.value = mutableState.value.copy(error = message)
    }

    /**
     * Releases the references held to a [MediaController] that the Activity is
     * about to release. Without this, the polling job and the stored listener
     * outlive the controller (rotation) and touch a released object.
     */
    fun detach() {
        updates.setActive(false)
        expectedBook = null
        listener?.let { current -> runCatching { controller?.removeListener(current) } }
        listener = null
        controller = null
        mutableState.value = AudioPlayerState()
    }

    fun playPause() {
        val player = activePlayer() ?: return
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0L)
                player.play()
            }
            player.playbackState == Player.STATE_IDLE -> {
                mutableState.value = mutableState.value.copy(error = null, errorMessageRes = null)
                player.prepare()
                player.play()
            }
            player.playWhenReady -> player.pause()
            else -> player.play()
        }
    }
    fun seekTo(positionMs: Long) {
        activePlayer()?.let { it.seekTo(boundedAudioPosition(positionMs, it.duration)) }
        refreshPosition()
    }
    fun setSpeed(speed: Float) {
        activePlayer()?.setPlaybackSpeed(validAudioSpeed(speed))
    }

    private fun refreshPosition() {
        val player = activePlayer()
        updates.setActive(visible && player?.isPlaying == true)
        if (player == null) {
            if (controller != null) mutableState.value = AudioPlayerState(replaced = true)
            return
        }
        mutableState.value = audioSnapshot(
            player.currentPosition,
            player.duration,
            player.playbackParameters.speed,
            player.isPlaying,
            player.playerError?.let { R.string.audio_playback_failed },
        )
    }

    override fun onCleared() {
        detach()
    }
}
