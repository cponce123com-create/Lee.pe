package pe.lee.app.ui.reader

import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pe.lee.app.LeePeApplication
import pe.lee.app.R
import pe.lee.app.data.local.OfflineBookStore
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.app.ui.reader.PdfReaderViewModel

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun PdfReaderScreen(
    uri: Uri,
    documentUri: Uri,
    takeLocator: () -> String?,
    title: String,
    viewModel: PdfReaderViewModel,
    settings: SettingsRepository,
    onReadingVisibilityChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val annotations by viewModel.annotationState.collectAsStateWithLifecycle()
    val jumps = remember(uri) { ReadingJumps<Int>() }
    val dialogState = remember(uri) { PdfReaderDialogsState() }
    var showPageDialog by dialogState.showPageDialog
    var showPdfSearch by dialogState.showPdfSearch
    var pdfSearchQuery by dialogState.pdfSearchQuery
    var pdfSearchResults by dialogState.pdfSearchResults
    var pdfSearchMessage by dialogState.pdfSearchMessage
    var searchingPdf by dialogState.searchingPdf
    var pdfSearchJob by dialogState.pdfSearchJob
    var showAnnotations by dialogState.showAnnotations
    var showNoteEditor by dialogState.showNoteEditor
    var selectedPdfText by dialogState.selectedPdfText
    var selectedPdfPage by dialogState.selectedPdfPage
    var selectedPdfRects by dialogState.selectedPdfRects
    var showSelectionDialog by dialogState.showSelectionDialog
    var quoteForNote by dialogState.quoteForNote
    var editingNote by dialogState.editingNote
    var noteDraft by dialogState.noteDraft
    var requestedPage by dialogState.requestedPage
    val screenState = remember(uri) { PdfReaderScreenState(uri, settings) }
    var handle by screenState.handle
    var pageCount by screenState.pageCount
    var continuousScroll by screenState.continuousScroll
    var pageIndex by screenState.pageIndex
    var sliderPage by screenState.sliderPage
    var bitmap by screenState.bitmap
    var zoomScale by screenState.zoomScale
    var rotationDegrees by screenState.rotationDegrees
    var panOffset by screenState.panOffset
    var loading by screenState.loading
    var rendering by screenState.rendering
    var errorMessageRes by screenState.errorMessageRes
    var readerControlsVisible by screenState.readerControlsVisible
    var selectionMode by screenState.selectionMode
    val history = remember(uri) { PreviousPage<android.graphics.Bitmap>() }
    val renderMutex = remember { Mutex() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pdfSearchEmptyQueryMessage = stringResource(R.string.pdf_search_empty_query)
    val pdfSearchRequiresAndroid15Message = stringResource(R.string.pdf_search_requires_android15)
    val pdfSearchInProgressMessage = stringResource(R.string.pdf_search_in_progress_document)
    val pdfSearchCancelledMessage = stringResource(R.string.pdf_search_cancelled)
    val pdfSearchFailedMessage = stringResource(R.string.pdf_search_failed)

    LaunchedEffect(viewModel, uri) { viewModel.openBook(uri.toString()) }

    // Do not count reading time on the error screen or while the PDF is loading (A-28).
    LaunchedEffect(loading, errorMessageRes, pageCount) {
        onReadingVisibilityChange(!loading && errorMessageRes == null && pageCount > 0)
    }

    LaunchedEffect(pageIndex) { panOffset = Offset.Zero }

    // Persist the view state per book: zoom and rotation used to reset on every
    // rotation of the device (A-04).
    LaunchedEffect(zoomScale, rotationDegrees) {
        settings.apply(SettingsRepository.Store.LIBRARY) {
            putFloat("pdf-zoom:$uri", zoomScale)
            putInt("pdf-rotation:$uri", rotationDegrees)
        }
    }

    LaunchedEffect(uri) {
        try {
            // Resolve the saved position before publishing a handle to the renderer.
            (context.applicationContext as LeePeApplication).readerProgress.awaitPending(uri.toString())
            val savedBook = viewModel.findBook(uri.toString())
            val legacyPage = settings.getInt(SettingsRepository.Store.LIBRARY, "pdf-page:$uri", 0)
            val opened = openReaderPdf(context, uri, documentUri)
            handle = opened
            pageCount = opened.renderer.pageCount
            val restoredPage = notebookPdfPage(takeLocator(), pageCount)
                ?: restoredPdfPage(savedBook, legacyPage, pageCount)
            pageIndex = restoredPage
            sliderPage = restoredPage.toFloat()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IOException) {
            errorMessageRes = pdfOpenFailureMessage(failure)
        } catch (denied: SecurityException) {
            errorMessageRes = pdfOpenFailureMessage(denied)
        } catch (_: Exception) {
            errorMessageRes = R.string.pdf_open_failed
        }
        loading = false
    }

    // Bitmaps are released by the garbage collector once the new page replaces them.
    // Recycling them here would race with the frame Compose may still be drawing
    // ("Canvas: trying to use a recycled bitmap").
    DisposableEffect(screenState, renderMutex) {
        onDispose {
            screenState.handle.value?.let { resource ->
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    renderMutex.withLock {
                        resource.close()
                    }
                }
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val checkpoints = remember(uri, coroutineScope) {
        ReaderCheckpoints<Int>(coroutineScope) { page ->
            (context.applicationContext as LeePeApplication).persistPdfProgress(
                uri.toString(),
                page,
                pdfProgress(page, pageCount),
                System.currentTimeMillis(),
            )
        }
    }
    DisposableEffect(lifecycle, checkpoints) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) checkpoints.flush()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            checkpoints.flush()
        }
    }

    LaunchedEffect(handle, pageIndex, pageCount, continuousScroll) {
        val current = handle ?: return@LaunchedEffect
        if (continuousScroll) {
            history.clear()
            bitmap = null
            rendering = false
            return@LaunchedEffect
        }
        if (pageCount == 0) return@LaunchedEffect
        rendering = true
        try {
            val requestedIndex = pageIndex
            val rendered = history.take(requestedIndex) ?: renderMutex.withLock {
                withContext(Dispatchers.IO) {
                    val page = current.renderer.openPage(requestedIndex)
                    try {
                        val maxWidthPx = with(density) { 900.dp.roundToPx() }
                        renderPdfBitmap(page, maxWidthPx, pdfPixelBudget(context.applicationContext))
                    } finally {
                        page.close()
                    }
                }
            }
            if (requestedIndex == pageIndex) {
                bitmap?.let { previous ->
                    val budget = pdfPixelBudget(context.applicationContext)
                    history.save(screenState.renderedIndex.intValue, previous, previous.byteCount.toLong(), budget)
                }
                screenState.renderedIndex.intValue = requestedIndex
                bitmap = rendered
                checkpoints.offer(requestedIndex)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            errorMessageRes = R.string.pdf_render_failed
        } finally {
            rendering = false
        }
    }

    LaunchedEffect(continuousScroll, loading, pageCount) {
        if (!continuousScroll || loading || pageCount == 0) return@LaunchedEffect
        listState.scrollToItem(pageIndex.coerceIn(0, pageCount - 1))
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { visiblePage ->
                val currentPage = visiblePage.coerceIn(0, pageCount - 1)
                pageIndex = currentPage
                sliderPage = currentPage.toFloat()
                checkpoints.offer(currentPage)
            }
    }

    fun moveToPage(index: Int) {
        val targetPage = index.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        pageIndex = targetPage
        sliderPage = targetPage.toFloat()
        if (continuousScroll && pageCount > 0) {
            coroutineScope.launch { listState.animateScrollToItem(targetPage) }
        }
    }

    fun searchPdf(query: String) {
        val term = query.trim()
        if (term.isEmpty()) {
            pdfSearchResults = emptyList()
            pdfSearchMessage = pdfSearchEmptyQueryMessage
            return
        }
        if (Build.VERSION.SDK_INT < 35) {
            pdfSearchResults = emptyList()
            pdfSearchMessage = pdfSearchRequiresAndroid15Message
            return
        }
        val current = handle ?: return
        pdfSearchResults = emptyList()
        pdfSearchMessage = pdfSearchInProgressMessage
        pdfSearchJob = coroutineScope.launch {
            searchingPdf = true
            try {
                val outcome = searchPdfDocument(
                    current.renderer,
                    pageCount,
                    term,
                    renderMutex,
                    context.resources,
                )
                pdfSearchResults = outcome.results
                pdfSearchMessage = outcome.message
            } catch (cancelled: CancellationException) {
                pdfSearchMessage = pdfSearchCancelledMessage
                throw cancelled
            } catch (_: Exception) {
                pdfSearchMessage = pdfSearchFailedMessage
            } finally {
                searchingPdf = false
                pdfSearchJob = null
            }
        }
    }

    errorMessageRes?.let { messageRes ->
        ReaderErrorScreen(stringResource(R.string.pdf_open_failed_title), stringResource(messageRes), onRetry, onBack)
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07111F))
            .readerSafeDrawingInsets(),
    ) {
        val availableWidth = with(density) { maxWidth.roundToPx() - 32.dp.roundToPx() }

        Column(modifier = Modifier.fillMaxSize()) {
            PdfReaderTopBar(
                visible = readerControlsVisible,
                title = title,
                loading = loading,
                pageCount = pageCount,
                onBack = onBack,
                canReturn = jumps.canReturn,
                onReturn = {
                    jumps.goBack { page ->
                        moveToPage(page)
                        true
                    }
                },
                onSearch = { showPdfSearch = true },
                onAnnotations = { showAnnotations = true },
                onHideControls = { readerControlsVisible = false },
            )

            PdfPageViewport(
                state = screenState,
                dialogs = dialogState,
                listState = listState,
                renderMutex = renderMutex,
                coroutineScope = coroutineScope,
                context = context,
                annotations = annotations,
                availableWidth = availableWidth,
            )

            PdfReaderBottomControls(
                visible = readerControlsVisible,
                pageCount = pageCount,
                pageIndex = pageIndex,
                continuousScroll = continuousScroll,
                selectionMode = selectionMode,
                sliderPage = sliderPage,
                zoomScale = zoomScale,
                onSelectionModeToggle = {
                    selectionMode = !selectionMode
                    selectedPdfText = null
                    if (!selectionMode) showSelectionDialog = false
                    zoomScale = 1f
                    rotationDegrees = 0
                    panOffset = Offset.Zero
                },
                onContinuousScrollChange = { enabled ->
                    continuousScroll = enabled
                    if (enabled) selectionMode = false
                    settings.apply(SettingsRepository.Store.LIBRARY) {
                        putBoolean("pdf-continuous:$uri", enabled)
                    }
                },
                onSliderChange = { sliderPage = it },
                onSliderFinished = { moveToPage(sliderPage.roundToInt()) },
                onZoomChange = {
                    zoomScale = it.coerceIn(1f, 3f)
                    panOffset = Offset.Zero
                },
                onZoomOut = {
                    zoomScale = (zoomScale - 0.25f).coerceAtLeast(1f)
                    panOffset = Offset.Zero
                },
                onZoomReset = {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                },
                onZoomIn = {
                    zoomScale = (zoomScale + 0.25f).coerceAtMost(3f)
                    panOffset = Offset.Zero
                },
                onRotate = {
                    rotationDegrees = (rotationDegrees + 90) % 360
                    panOffset = Offset.Zero
                },
                onPrevious = { moveToPage(pageIndex - 1) },
                onRequestPage = {
                    requestedPage = (pageIndex + 1).toString()
                    showPageDialog = true
                },
                onNext = { moveToPage(pageIndex + 1) },
            )
        }

        PdfReaderRestoreControls(
            visible = readerControlsVisible,
            onShowControls = { readerControlsVisible = true },
            modifier = Modifier.align(Alignment.TopEnd),
        )

        PdfReaderDialogs(
            state = dialogState,
            context = context,
            uri = uri,
            bookTitle = title,
            pageIndex = pageIndex,
            pageCount = pageCount,
            annotations = annotations,
            viewModel = viewModel,
            coroutineScope = coroutineScope,
            moveToPage = { destination ->
                if (destination != pageIndex && destination in 0 until pageCount) {
                    jumps.jump(pageIndex) {
                        moveToPage(destination)
                        true
                    }
                }
            },
            searchPdf = ::searchPdf,
            readScan = { page ->
                readScannedPage(checkNotNull(handle).renderer, renderMutex, page, pdfPixelBudget(context.applicationContext))
            },
        )
    }
}

class PdfReaderActivity : ComponentActivity() {
    private var readingSessionRecorder: ReadingSessionRecorder? = null
    private val visibility = ReadingVisibility { active ->
        if (active) readingSessionRecorder?.onResume() else readingSessionRecorder?.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF07111F.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF07111F.toInt()),
        )
        val uri = intent.data
        if (uri == null) {
            finish()
            return
        }

        val container = (application as LeePeApplication).container
        val readerViewModel = ViewModelProvider(this, container.viewModelFactory)
            .get(PdfReaderViewModel::class.java)
        readingSessionRecorder = ReadingSessionRecorder(
            bookUri = uri.toString(),
            repository = container.readingStats,
        )
        val documentUri = intent.getStringExtra(OfflineBookStore.EXTRA_COPY_URI)?.let(Uri::parse) ?: uri
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Documento PDF"
        setContent {
            pe.lee.app.ui.theme.LeePeTheme {
                PortraitPage {
                    PdfReaderScreen(
                        uri = uri,
                        documentUri = documentUri,
                        takeLocator = { intent.getStringExtra(NOTEBOOK_LOCATOR).also { intent.removeExtra(NOTEBOOK_LOCATOR) } },
                        title = title,
                        viewModel = readerViewModel,
                        settings = container.settings,
                        onReadingVisibilityChange = visibility::setReadable,
                        onRetry = { recreate() },
                        onBack = { finish() },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        visibility.setResumed(true)
    }

    override fun onPause() {
        visibility.setResumed(false)
        super.onPause()
    }

    override fun onDestroy() {
        readingSessionRecorder?.close()
        readingSessionRecorder = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TITLE = "pe.lee.app.pdf.TITLE"
    }
}
