package pe.lee.app.ui.reader

import android.Manifest
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.navigator.media.tts.android.AndroidTtsPreferences
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.EpubPreferencesSerializer
import org.readium.r2.navigator.preferences.ReadingProgression
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression
import pe.lee.app.LeePeApplication
import pe.lee.app.R
import pe.lee.app.data.local.OfflineBookStore
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.ui.reader.EpubReaderViewModel
import pe.lee.app.ui.theme.LeePeTheme
import pe.lee.core.domain.ReaderAnnotation

private const val PAGE_TURN_SKIP_TIMEOUT_MS = 2_000L

@OptIn(ExperimentalReadiumApi::class)
@Composable
internal fun EpubReaderScreen(
    uri: Uri,
    title: String,
    viewModel: EpubReaderViewModel,
    settings: SettingsRepository,
    openPublication: suspend () -> Publication,
    onReadingVisibilityChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val annotations by viewModel.annotationState.collectAsStateWithLifecycle()
    val activity = context as? FragmentActivity ?: return
    val containerId = remember { View.generateViewId() }
    var readerContainer by remember { mutableStateOf<FrameLayout?>(null) }
    val skipNextPageTurn = remember { mutableStateOf(false) }
    var pageTurnStyle by remember(settings) {
        val saved = settings.getString(SettingsRepository.Store.LIBRARY, PAGE_TURN_STYLE_KEY)
        mutableStateOf(savedTurnStyle(saved))
    }
    val pageAnimationsAllowed = rememberPageAnimationsAllowed(context.contentResolver)
    val effectivePageTurnStyle = if (pageAnimationsAllowed) pageTurnStyle else PageTurnStyle.NONE
    val pageTurnController = remember { EpubPageTurnController() }
    val coroutineScope = rememberCoroutineScope()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    val tools = remember(uri) { ReadingTools(settings) }
    val session = remember(uri) { EpubReaderSessionState(uri, settings) }
    // Back hides the reading chrome first; a second back leaves the book.
    BackHandler(enabled = session.chromeVisible.value) {
        session.chromeVisible.value = false
    }
    var publication by session.publication
    var navigator by session.navigator
    var ttsNavigator by session.ttsNavigator
    var ttsServiceBinding by session.ttsServiceBinding
    var ttsIsPlaying by session.ttsIsPlaying
    var ttsSentence by session.ttsSentence
    var ttsError by session.ttsError
    var ttsSpeed by session.ttsSpeed
    var ttsVoices by session.ttsVoices
    var ttsSelectedVoiceId by session.ttsSelectedVoiceId
    var ttsTimerMinutes by session.ttsTimerMinutes
    var progress by session.progress
    var epubPreferences by session.epubPreferences
    var readerBrightness by session.readerBrightness
    var keepScreenOn by session.keepScreenOn
    var chromeVisible by session.chromeVisible
    var loading by session.loading
    var errorMessage by session.errorMessage
    val jumps = remember(navigator) { ReadingJumps<Locator>() }
    var seekJob by remember { mutableStateOf<Job?>(null) }
    var skipPageTurnResetJob by remember { mutableStateOf<Job?>(null) }
    fun suppressPageTurnForJump() {
        pageTurnController.cancel()
        skipNextPageTurn.value = true
        skipPageTurnResetJob?.cancel()
        skipPageTurnResetJob = coroutineScope.launch {
            kotlinx.coroutines.delay(PAGE_TURN_SKIP_TIMEOUT_MS)
            skipNextPageTurn.value = false
        }
    }
    val navigationSettings = navigator?.settings?.collectAsStateWithLifecycle()?.value
    val rightToLeft = navigationSettings?.readingProgression == ReadingProgression.RTL
    val publicationLayout = publication?.metadata?.layout
    val reflowable = publicationLayout != Layout.FIXED && publicationLayout != Layout.SCROLLED
    val left = reflowable && tools.enabled(Tool.LEFT)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val displayPreferences = spreadProfile(epubPreferences, reflowable && tools.enabled(Tool.SPREAD), landscape)
    LaunchedEffect(navigator, displayPreferences, loading) {
        if (!loading) navigator?.submitPreferences(displayPreferences)
    }
    val pageTurnFrame = rememberEpubPageTurnFrame(
        navigator = navigator,
        pageView = readerContainer,
        enabled = reflowable && !loading && errorMessage == null && epubPreferences.scroll != true && !session.selectingText.value,
        preferences = displayPreferences,
        reversePreview = left,
        autoFollowingNarration = session.followNarration.value && ttsIsPlaying,
        skipNextTurn = skipNextPageTurn,
        controller = pageTurnController,
        style = effectivePageTurnStyle,
        rightToLeft = rightToLeft,
    )
    // Large books used to re-flatten the whole table of contents on every
    // recomposition (each page turn and each narrated sentence) (A-30).
    val tableOfContents = remember(publication) {
        publication?.let { flattenContents(it.tableOfContents) }.orEmpty()
    }

    // Reading time must not accumulate while the book is loading or failed.
    LaunchedEffect(loading, errorMessage) {
        onReadingVisibilityChange(!loading && errorMessage == null)
    }

    val sessionActions = EpubReaderSessionEffects(
        context = context,
        activity = activity,
        uri = uri,
        title = title,
        viewModel = viewModel,
        settings = settings,
        containerId = containerId,
        annotations = annotations,
        session = session,
        openPublication = openPublication,
        onRequestNotificationPermission = {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
    )
    val applyReaderPreferences: (EpubPreferences) -> Unit = { updated ->
        epubPreferences = updated
        val serialized = runCatching {
            EpubPreferencesSerializer().serialize(updated)
        }.getOrNull()
        if (serialized != null) {
            settings.apply(SettingsRepository.Store.LIBRARY) {
                putString(ReaderActivity.preferencesPreferenceKey(uri), serialized)
            }
        }
    }

    errorMessage?.let { message ->
        ReaderErrorScreen(stringResource(R.string.epub_open_failed), message, onRetry, onBack)
        return
    }

    if (reflowable && activity is ReaderActivity) {
        ReadingAudio(activity, tools, session)
        ReadingAssist(activity, session, tools, readerContainer) { forward ->
            val reader = navigator
            if (reader == null || pageTurnController.isBusy?.invoke() == true) {
                false
            } else if (forward) {
                reader.goForward(animated = false)
            } else {
                reader.goBackward(animated = false)
            }
        }
    }
    if (tools.open) {
        ReadingPanel(tools, settings, uri.toString(), epubPreferences, applyReaderPreferences) {
            tools.open = false
            chromeVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07111F)),
    ) {
        AndroidView(
            factory = {
                PageCurlViewport(it, pageTurnController).apply {
                    id = containerId
                    readerContainer = this
                }
            },
            update = { viewport ->
                readerContainer = viewport
                viewport.onNavigate = { forward ->
                    sessionActions.pauseTtsForNavigation()
                    val accepted = if ((forward != rightToLeft) != left) {
                        navigator?.goForward(animated = false)
                    } else {
                        navigator?.goBackward(animated = false)
                    }
                    accepted == true
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        pageTurnFrame?.let { frame -> EpubPageTurnOverlay(frame) }

        if (!loading && reflowable) {
            BookSurface(paperIndex(epubPreferences), tools.enabled(Tool.EDGES), progress, rightToLeft)
            if (!chromeVisible) ReadingGuide(tools)
            if (tools.enabled(Tool.ESTIMATE) && activity is ReaderActivity) {
                RemainingTime(activity, session, Modifier.align(Alignment.TopCenter))
            }
        }

        if (loading) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                Text(stringResource(R.string.epub_loading), color = Color.White)
            }
        }

        if (!loading) {
            if (chromeVisible) {
                ReaderChrome(
                    tools = tools,
                    reflowable = reflowable,
                    title = title,
                    ttsIsActive = ttsNavigator != null,
                    ttsIsPlaying = ttsIsPlaying,
                    onToggleTts = { sessionActions.toggleTts() },
                    progress = progress,
                    annotations = annotations,
                    onAddBookmark = {
                        navigator?.currentLocator?.value?.let { locator ->
                            val now = System.currentTimeMillis()
                            coroutineScope.launch {
                                viewModel.saveAnnotation(
                                    ReaderAnnotation(
                                        id = UUID.randomUUID().toString(),
                                        bookUri = uri.toString(),
                                        kind = "BOOKMARK",
                                        locatorJson = locator.toJSON().toString(),
                                        createdAt = now,
                                    ),
                                )
                            }
                        }
                    },
                    onAddNote = { note ->
                        navigator?.currentLocator?.value?.let { locator ->
                            val now = System.currentTimeMillis()
                            coroutineScope.launch {
                                viewModel.saveAnnotation(
                                    ReaderAnnotation(
                                        id = UUID.randomUUID().toString(),
                                        bookUri = uri.toString(),
                                        kind = "NOTE",
                                        locatorJson = locator.toJSON().toString(),
                                        noteText = note,
                                        createdAt = now,
                                    ),
                                )
                            }
                        }
                    },
                    onChangeHighlightColor = { annotation, color ->
                        coroutineScope.launch {
                            viewModel.updateAnnotationColor(annotation.id, color, System.currentTimeMillis())
                        }
                    },
                    onUpdateAnnotation = { annotation, note ->
                        coroutineScope.launch {
                            viewModel.updateAnnotationNote(annotation.id, note, System.currentTimeMillis())
                        }
                    },
                    onSelectAnnotation = { annotation ->
                        runCatching { Locator.fromJSON(JSONObject(annotation.locatorJson)) }
                            .getOrNull()?.let {
                                sessionActions.pauseTtsForNavigation()
                                seekJob?.cancel()
                                suppressPageTurnForJump()
                                jumps.jump(navigator?.currentLocator?.value) { navigator?.go(it, animated = false) == true }
                            }
                    },
                    onDeleteAnnotation = { annotation ->
                        coroutineScope.launch { viewModel.deleteAnnotation(annotation.id) }
                    },
                    preferences = epubPreferences,
                    brightness = readerBrightness,
                    keepScreenOn = keepScreenOn,
                    onKeepScreenOnChange = { enabled ->
                        keepScreenOn = enabled
                        settings.apply(SettingsRepository.Store.LIBRARY) {
                            putBoolean(ReaderActivity.keepScreenOnPreferenceKey(uri), enabled)
                        }
                    },
                    onBrightnessChange = { brightness ->
                        readerBrightness = brightness
                        settings.apply(SettingsRepository.Store.LIBRARY) {
                            putFloat(ReaderActivity.brightnessPreferenceKey(uri), brightness)
                        }
                    },
                    onPreferencesChange = applyReaderPreferences,
                    pageTurnStyle = effectivePageTurnStyle,
                    pageAnimationsAllowed = pageAnimationsAllowed,
                    onPageTurnStyleChange = { style ->
                        pageTurnStyle = style
                        if (style != PageTurnStyle.NONE && epubPreferences.scroll == true) {
                            applyReaderPreferences(epubPreferences.copy(scroll = false))
                        }
                        settings.apply(SettingsRepository.Store.LIBRARY) { putString(PAGE_TURN_STYLE_KEY, style.name) }
                    },
                    onToggleChrome = { chromeVisible = false },
                    onBack = onBack,
                    canReturn = jumps.canReturn,
                    onReturn = {
                        seekJob?.cancel()
                        sessionActions.pauseTtsForNavigation()
                        suppressPageTurnForJump()
                        jumps.goBack { navigator?.go(it, animated = false) == true }
                    },
                    onPrevious = {
                        sessionActions.pauseTtsForNavigation()
                        pageTurnController.turn(isForward = rightToLeft) { navigator?.goBackward(animated = false) == true }
                    },
                    onNext = {
                        sessionActions.pauseTtsForNavigation()
                        pageTurnController.turn(isForward = !rightToLeft) { navigator?.goForward(animated = false) == true }
                    },
                    contents = tableOfContents,
                    searchPublication = publication,
                    onSelectContent = { link ->
                        sessionActions.pauseTtsForNavigation()
                        seekJob?.cancel()
                        suppressPageTurnForJump()
                        jumps.jump(navigator?.currentLocator?.value) { navigator?.go(link, animated = false) == true }
                    },
                    onSelectSearchResult = { locator ->
                        sessionActions.pauseTtsForNavigation()
                        seekJob?.cancel()
                        suppressPageTurnForJump()
                        jumps.jump(navigator?.currentLocator?.value) { navigator?.go(locator, animated = false) == true }
                    },
                    onSeek = { progression ->
                        // Narration would drag the page back to the spoken sentence.
                        sessionActions.pauseTtsForNavigation()
                        seekJob?.cancel()
                        seekJob = coroutineScope.launch {
                            val locator = withContext(Dispatchers.IO) {
                                publication?.locateProgression(progression.toDouble())
                            }
                            if (locator != null) {
                                suppressPageTurnForJump()
                                jumps.jump(navigator?.currentLocator?.value) { navigator?.go(locator, animated = false) == true }
                            }
                        }
                    },
                    onProgressChange = { progress = it },
                )
            }

            if (!chromeVisible && !(reflowable && tools.enabled(Tool.IMMERSIVE))) {
                ReaderQuickThemeButton(
                    preferences = epubPreferences,
                    onPreferencesChange = applyReaderPreferences,
                    modifier = Modifier
                        .align(if (left) Alignment.TopStart else Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 8.dp, start = 8.dp, end = 8.dp),
                )
            }

            if (ttsNavigator != null && chromeVisible) {
                TtsControls(
                    sentence = ttsSentence,
                    isPlaying = ttsIsPlaying,
                    speed = ttsSpeed,
                    voices = ttsVoices,
                    selectedVoiceId = ttsSelectedVoiceId,
                    timerMinutes = ttsTimerMinutes,
                    error = ttsError,
                    onTogglePlayback = { sessionActions.toggleTts() },
                    onSpeedChange = { speed ->
                        ttsSpeed = speed
                        val selectedVoice = ttsVoices.firstOrNull { it.id.value == ttsSelectedVoiceId }
                        ttsNavigator?.submitPreferences(
                            AndroidTtsPreferences(
                                speed = speed.toDouble(),
                                voices = selectedVoice?.let { mapOf(it.language to it.id) }
                                    ?: if (ttsSelectedVoiceId == null) null else emptyMap(),
                            ),
                        )
                        settings.apply(SettingsRepository.Store.LIBRARY) {
                            putFloat(ttsSpeedPreferenceKey(uri), speed)
                        }
                    },
                    onVoiceChange = { voice ->
                        ttsSelectedVoiceId = voice?.id?.value
                        ttsNavigator?.submitPreferences(
                            AndroidTtsPreferences(
                                speed = ttsSpeed.toDouble(),
                                voices = voice?.let { mapOf(it.language to it.id) } ?: emptyMap(),
                            ),
                        )
                        settings.apply(SettingsRepository.Store.LIBRARY) {
                            if (voice == null) {
                                remove(ttsVoicePreferenceKey(uri))
                            } else {
                                putString(ttsVoicePreferenceKey(uri), voice.id.value)
                            }
                        }
                    },
                    onTimerChange = {
                        val nextTimer = when (ttsTimerMinutes) {
                            0 -> 15
                            15 -> 30
                            30 -> 60
                            else -> 0
                        }
                        ttsTimerMinutes = nextTimer
                        ttsServiceBinding?.binder?.setSleepTimer(ttsNavigator, nextTimer)
                    },
                    onStop = { sessionActions.stopTts() },
                    // Real insets instead of guessed offsets: with gesture navigation
                    // or a cutout the panel overlapped the system bars (A-19).
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 96.dp),
                )
            } else if (ttsNavigator != null) {
                TtsMiniControls(
                    isPlaying = ttsIsPlaying,
                    onTogglePlayback = { sessionActions.toggleTts() },
                    onStop = { sessionActions.stopTts() },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
                )
            } else if (ttsError != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 72.dp, start = 16.dp, end = 16.dp),
                    color = Color(0xEE24152A),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(ttsError.orEmpty(), color = Color.White, modifier = Modifier.padding(14.dp))
                }
            }
        }
    }
}
class ReaderActivity : FragmentActivity() {
    internal var lastInteraction = 0L
        private set

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastInteraction = android.os.SystemClock.elapsedRealtime()
    }

    internal var volumeTurn: ((Boolean) -> Boolean)? = null
    private var heldVolumeKey: Int? = null

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val volume = keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP
        val turn = volumeTurn
        return when {
            keyCode == heldVolumeKey -> true
            volume && event.repeatCount == 0 && turn != null -> {
                heldVolumeKey = keyCode
                turn(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != heldVolumeKey) return super.onKeyUp(keyCode, event)
        heldVolumeKey = null
        return true
    }

    private var readingSessionRecorder: ReadingSessionRecorder? = null
    private val visibility = ReadingVisibility { active ->
        if (active) readingSessionRecorder?.onResume() else readingSessionRecorder?.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The Readium navigator owns a Publication held in memory. Restoring the old
        // Fragment after rotation/process death would restore it without that Publication.
        // Recreate a clean navigator instead; its persisted locator and per-book settings
        // are restored from Room / preferences in EpubReaderScreen.
        super.onCreate(null)

        val uri = intent.data
        if (uri == null) {
            finish()
            return
        }

        val container = (application as LeePeApplication).container
        val readerViewModel = ViewModelProvider(this, container.viewModelFactory)
            .get(EpubReaderViewModel::class.java)

        readingSessionRecorder = ReadingSessionRecorder(
            bookUri = uri.toString(),
            repository = container.readingStats,
        )
        val offlineCopyUri = intent.getStringExtra(OfflineBookStore.EXTRA_COPY_URI)?.let(Uri::parse)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Lee.pe"
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            LeePeTheme {
                EpubReaderScreen(
                    uri = uri,
                    title = title,
                    viewModel = readerViewModel,
                    settings = container.settings,
                    openPublication = { openReaderEpub(this@ReaderActivity, uri, offlineCopyUri) },
                    onReadingVisibilityChange = visibility::setReadable,
                    onRetry = { recreate() },
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        visibility.setResumed(true)
    }

    override fun onPause() {
        heldVolumeKey = null
        visibility.setResumed(false)
        super.onPause()
    }

    override fun onDestroy() {
        readingSessionRecorder?.close()
        readingSessionRecorder = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TITLE = "pe.lee.app.reader.TITLE"

        fun locatorPreferenceKey(uri: Uri): String = "locator:$uri"
        fun preferencesPreferenceKey(uri: Uri): String = "epub-preferences:$uri"
        fun brightnessPreferenceKey(uri: Uri): String = "reader-brightness:$uri"
        fun keepScreenOnPreferenceKey(uri: Uri): String = "keep-screen-on:$uri"
    }
}
