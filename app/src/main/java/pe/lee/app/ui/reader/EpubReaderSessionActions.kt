package pe.lee.app.ui.reader

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.readium.navigator.media.tts.AndroidTtsNavigator
import org.readium.navigator.media.tts.AndroidTtsNavigatorFactory
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.navigator.media.tts.android.AndroidTtsPreferences
import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.util.getOrElse
import pe.lee.app.R
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.ui.audio.TtsPlaybackService

internal data class EpubReaderSessionActions(
    val stopTts: () -> Unit,
    val toggleTts: () -> Unit,
    /**
     * Stops narration before an explicit jump. Otherwise the TTS location
     * collector moves the page back to where it was speaking (A-32).
     */
    val pauseTtsForNavigation: () -> Unit,
)

@OptIn(ExperimentalReadiumApi::class)
internal fun buildEpubReaderSessionActions(
    scope: CoroutineScope,
    context: Context,
    uri: Uri,
    title: String,
    settings: SettingsRepository,
    session: EpubReaderSessionState,
    onRequestNotificationPermission: () -> Unit,
): EpubReaderSessionActions = createEpubReaderSessionActions(
    scope,
    context,
    uri,
    title,
    settings,
    session,
    onRequestNotificationPermission,
)

@OptIn(ExperimentalReadiumApi::class)
private fun createEpubReaderSessionActions(
    coroutineScope: CoroutineScope,
    context: Context,
    uri: Uri,
    title: String,
    settings: SettingsRepository,
    session: EpubReaderSessionState,
    onRequestNotificationPermission: () -> Unit,
): EpubReaderSessionActions {
    fun stopTts() {
        session.preparingTts?.cancel()
        session.preparingTts = null
        val binding = session.ttsServiceBinding.value
        if (binding != null) {
            binding.binder.stop(session.ttsNavigator.value)
            binding.unbind()
        } else {
            session.ttsNavigator.value?.close()
        }
        session.ttsServiceBinding.value = null
        session.ttsNavigator.value = null
        session.ttsIsPlaying.value = false
        session.ttsSentence.value = ""
        session.ttsTimerMinutes.value = 0
        coroutineScope.launch {
            session.navigator.value?.applyDecorations(emptyList(), TTS_DECORATION_GROUP)
        }
    }

    fun startOrToggleTts() {
        val current = session.ttsNavigator.value
        if (current != null) {
            if (session.ttsIsPlaying.value) {
                session.followNarration.value = false
                current.pause()
            } else {
                session.followNarration.value = true
                current.play()
            }
            return
        }
        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            onRequestNotificationPermission()
        }
        session.followNarration.value = true
        val touchExplorationEnabled = context
            .getSystemService(AccessibilityManager::class.java)
            ?.isTouchExplorationEnabled == true
        if (shouldHideReaderChromeAfterTtsStart(isFirstPlay = true, touchExplorationEnabled = touchExplorationEnabled)) {
            session.chromeVisible.value = false
        }
        if (session.preparingTts?.isActive == true) return
        session.preparingTts = coroutineScope.launch {
            val app = context.applicationContext as Application
            val binding = session.ttsServiceBinding.value ?: try {
                TtsPlaybackService.bind(app).also { session.ttsServiceBinding.value = it }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                session.ttsError.value = context.getString(R.string.tts_background_start_failed)
                return@launch
            }
            session.ttsError.value = null
            val binder = binding.binder
            val existing = binder.currentSession
            if (existing?.bookUri == uri.toString()) {
                session.ttsNavigator.value = existing.navigator
                val localVoices = sortedLocalSpanishVoices(existing.navigator.voices)
                session.ttsVoices.value = localVoices
                val selectedVoice = session.ttsSelectedVoiceId.value?.let { id ->
                    localVoices.firstOrNull { it.id.value == id }
                } ?: defaultSpanishUsVoice(localVoices)
                if (selectedVoice != null) {
                    session.ttsSelectedVoiceId.value = selectedVoice.id.value
                    existing.navigator.submitPreferences(
                        AndroidTtsPreferences(
                            speed = session.ttsSpeed.value.toDouble(),
                            voices = mapOf(selectedVoice.language to selectedVoice.id),
                        ),
                    )
                    settings.apply(SettingsRepository.Store.LIBRARY) {
                        putString(ttsVoicePreferenceKey(uri), selectedVoice.id.value)
                    }
                }
                if (!existing.navigator.playback.value.playWhenReady) existing.navigator.play()
                return@launch
            }
            val activePublication = session.publication.value
            if (activePublication == null) {
                session.ttsError.value = context.getString(R.string.epub_preparing)
                return@launch
            }
            val factory = AndroidTtsNavigatorFactory(
                context.applicationContext as Application,
                activePublication,
            )
            if (factory == null) {
                session.ttsError.value = context.getString(R.string.tts_not_supported)
                return@launch
            }
            var requestedNavigator: AndroidTtsNavigator? = null
            val speech = factory.createNavigator(
                listener = object : TtsNavigator.Listener {
                    override fun onStopRequested() {
                        binder.requestStop(requestedNavigator)
                    }
                },
                initialLocator = (session.navigator.value as? VisualNavigator)?.firstVisibleElementLocator()
                    ?: session.navigator.value?.currentLocator?.value,
                initialPreferences = AndroidTtsPreferences(speed = session.ttsSpeed.value.toDouble()),
            ).getOrElse { failure ->
                session.ttsError.value = context.getString(R.string.tts_prepare_failed)
                return@launch
            }
            requestedNavigator = speech
            val localVoices = sortedLocalSpanishVoices(speech.voices)
            session.ttsVoices.value = localVoices
            val savedVoice = session.ttsSelectedVoiceId.value?.let { id ->
                localVoices.firstOrNull { it.id.value == id }
            }
            val selectedVoice = savedVoice ?: defaultSpanishUsVoice(localVoices)
            if (selectedVoice != null) {
                session.ttsSelectedVoiceId.value = selectedVoice.id.value
                speech.submitPreferences(
                    AndroidTtsPreferences(
                        speed = session.ttsSpeed.value.toDouble(),
                        voices = mapOf(selectedVoice.language to selectedVoice.id),
                    ),
                )
                settings.apply(SettingsRepository.Store.LIBRARY) {
                    putString(ttsVoicePreferenceKey(uri), selectedVoice.id.value)
                }
            }
            val publication = session.publication.value ?: run {
                speech.close()
                session.ttsError.value = context.getString(R.string.tts_publication_unavailable)
                return@launch
            }
            val owner = session.publicationOwner.value ?: run {
                speech.close()
                return@launch
            }
            val voiceOwner = owner.retain()
            try {
                binder.openSession(speech, publication, uri.toString(), title) { voiceOwner.close() }
            } catch (error: Exception) {
                runCatching { voiceOwner.close() }
                runCatching { speech.close() }
                if (error is CancellationException) throw error
                session.ttsError.value = context.getString(R.string.tts_background_start_failed)
                return@launch
            }
            if (binder.currentSession?.navigator !== speech) {
                session.ttsError.value = context.getString(R.string.tts_voice_unavailable)
                return@launch
            }
            session.ttsError.value = null
            session.ttsNavigator.value = speech
            speech.play()
        }
    }

    fun pauseTtsForNavigation() {
        session.followNarration.value = false
        val current = session.ttsNavigator.value ?: return
        if (session.ttsIsPlaying.value) current.pause()
    }

    return EpubReaderSessionActions(::stopTts, ::startOrToggleTts, ::pauseTtsForNavigation)
}
