package com.jdluu.leafline

import com.jdluu.leafline.sync.ReadingPace
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commitNow
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.export.ui.NotesExportSheet
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.data.Annotation
import com.jdluu.leafline.library.data.AnnotationRepository
import com.jdluu.leafline.library.data.BookmarkRepository
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.reader.BookTextSettingsWriter
import com.jdluu.leafline.reader.ReaderPreferencesStore
import com.jdluu.leafline.reader.ReaderSettings
import com.jdluu.leafline.reader.ReaderSettingsController
import com.jdluu.leafline.reader.ReaderViewModel
import com.jdluu.leafline.reader.ReaderViewModelFactory
import com.jdluu.leafline.reader.StyleMode
import com.jdluu.leafline.reader.annotations.AnnotationManager
import com.jdluu.leafline.reader.bookmarks.BookmarkManager
import com.jdluu.leafline.reader.font.CustomFontContainer
import com.jdluu.leafline.reader.font.CustomFontInjector
import com.jdluu.leafline.reader.font.FontStore
import com.jdluu.leafline.reader.footnotes.FootnoteDetector
import com.jdluu.leafline.reader.footnotes.FootnoteResolver
import com.jdluu.leafline.reader.navigation.HardwareKeyNavigator
import com.jdluu.leafline.reader.navigation.NavigationHistoryManager
import com.jdluu.leafline.reader.navigation.PageNavigationDirection
import com.jdluu.leafline.reader.navigation.ActiveTocFragment
import com.jdluu.leafline.reader.navigation.TapZoneHandler
import com.jdluu.leafline.reader.render.RendererGoneGuard
import com.jdluu.leafline.reader.render.RendererRecovery
import com.jdluu.leafline.reader.render.rendererRecovery
import com.jdluu.leafline.reader.search.BookSearcher
import com.jdluu.leafline.reader.search.CappedSearchAlgorithm
import com.jdluu.leafline.reader.search.ReaderSearchController
import com.jdluu.leafline.reader.search.SearchHistoryStore
import com.jdluu.leafline.reader.search.searchSectionTitles
import com.jdluu.leafline.reader.selection.TextSelectionManager
import com.jdluu.leafline.reader.session.ReaderIdleTimer
import com.jdluu.leafline.reader.session.ReadingSessionRecorder
import com.jdluu.leafline.reader.styleModeFor
import com.jdluu.leafline.reader.sync.ReaderSyncManager
import com.jdluu.leafline.reader.sync.RemoteProgressTarget
import com.jdluu.leafline.reader.theme.ReaderTheme
import com.jdluu.leafline.reader.theme.backgroundColor
import com.jdluu.leafline.reader.theme.toReadiumTheme
import com.jdluu.leafline.reader.tts.ReaderTtsPlayback
import com.jdluu.leafline.reader.tts.ReaderTtsController
import com.jdluu.leafline.reader.tts.ReaderTtsState
import com.jdluu.leafline.reader.tts.TtsAudioService
import com.jdluu.leafline.reader.tts.TtsMediaSessionManager
import com.jdluu.leafline.reader.ui.FloatingControlRegions
import com.jdluu.leafline.reader.ui.ReaderWindowController
import com.jdluu.leafline.reader.ui.ReaderLoadingScreen
import com.jdluu.leafline.reader.ui.ReaderPageLoadingIndicator
import com.jdluu.leafline.reader.ui.ReaderOverlay
import com.jdluu.leafline.reader.ui.annotationExcerpt
import com.jdluu.leafline.reader.withStyleMode
import com.jdluu.leafline.theme.AppearanceStore
import com.jdluu.leafline.theme.LeaflineTheme
import com.jdluu.leafline.theme.leaflineTween
import com.jdluu.leafline.theme.rememberReduceMotion
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.readium.r2.navigator.preferences.ReadingProgression
import org.readium.navigator.media.tts.AndroidTtsNavigatorFactory
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.HyperlinkNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import org.readium.r2.shared.publication.services.search.SearchService
import org.readium.r2.shared.publication.services.search.StringSearchService
import org.readium.r2.shared.publication.services.search.searchServiceFactory
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import com.jdluu.leafline.reader.session.ChapterRepairContainer
import com.jdluu.leafline.reader.session.MissingChapterContainer
import com.jdluu.leafline.reader.session.NavigatorTocTitles
import com.jdluu.leafline.reader.session.DeferredClose
import com.jdluu.leafline.reader.session.SavedPlace
import org.readium.r2.streamer.parser.DefaultPublicationParser

@OptIn(ExperimentalReadiumApi::class)
class ReaderActivity : FragmentActivity(), EpubNavigatorFragment.Listener {

    companion object {
        private const val TAG = "ReaderActivity"
        private const val NAVIGATOR_TAG = "EpubNavigatorFragment"
        private const val STATE_TTS_RESUME = "reader.tts_resume"
        /** How long the loading screen waits for the first page before the reader shows. */
        private const val SLOW_FIRST_PAGE_MILLIS = 3_000L

        /** When the reader last reopened after losing its page renderer, across recreations. */
        private var lastRendererReopenMillis: Long? = null
        private const val EXTRA_FILE_PATH = "extra_file_path"
        private const val ANNOTATION_DECORATION_GROUP = "leafline-annotations"
        private const val ANNOTATION_DECORATION_PREFIX = "annotation-"

        const val EXTRA_SHOW_TOOLBAR = "extra_show_toolbar"
        private const val TOC_FRAGMENT_ATTEMPTS = 15
        private const val TOC_FRAGMENT_ANSWERS = 4
        private const val TOC_FRAGMENT_RETRY_MILLIS = 200L

        /** Where the reader is offered to mark the book finished. */
        private const val FINISH_OFFER_PROGRESSION = 0.98

        /**
         * Opens [filePath] in the task's one reader. A reader already in the task takes the
         * intent through [onNewIntent] rather than a second one stacking on it: a stale reader
         * left underneath would save its older place over the newer one when it resumed.
         */
        fun newIntent(context: Context, filePath: String, showToolbar: Boolean = false): Intent {
            return Intent(context, ReaderActivity::class.java).apply {
                putExtra(EXTRA_FILE_PATH, filePath)
                putExtra(EXTRA_SHOW_TOOLBAR, showToolbar)
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }

        /** Whether an intent for [requested] asks the reader open on [current] for another book. */
        internal fun opensAnotherBook(current: String?, requested: String?): Boolean {
            if (requested.isNullOrEmpty()) return false
            if (current.isNullOrEmpty()) return true
            return File(current).absoluteFile.normalize() != File(requested).absoluteFile.normalize()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The same book (the app shortcut, the library) or none (the read-aloud notification):
        // stay on the page already open.
        if (!opensAnotherBook(getIntent()?.getStringExtra(EXTRA_FILE_PATH), intent.getStringExtra(EXTRA_FILE_PATH))) {
            return
        }
        // Another book: this reader saves its place as it finishes, and a fresh one opens it.
        finish()
        startActivity(Intent(intent).setFlags(0))
    }

    private val viewModel: ReaderViewModel by lazy {
        ViewModelProvider(this, ReaderViewModelFactory())[ReaderViewModel::class.java]
    }
    private var navigator: EpubNavigatorFragment? = null
    private val windowController = ReaderWindowController(this)
    private var publication: Publication? = null
    private val bookStableId: String?
        get() = viewModel.uiState.value.bookStableId
    private lateinit var bookmarkRepository: BookmarkRepository
    private lateinit var annotationRepository: AnnotationRepository
    private lateinit var libraryRepository: LibraryRepository
    private lateinit var readerPreferencesStore: ReaderPreferencesStore
    private lateinit var searchController: ReaderSearchController
    private lateinit var syncManager: ReaderSyncManager
    private lateinit var annotationManager: AnnotationManager
    private lateinit var textSelectionManager: TextSelectionManager
    private val navigationHistory = NavigationHistoryManager()
    private var jumpNoticeDismissJob: Job? = null
    private var ttsPlayback: ReaderTtsPlayback? = null
    private lateinit var ttsController: ReaderTtsController
    private var ttsMediaSessionManager: TtsMediaSessionManager? = null

    /** Href of a TTS-driven follow; jumps to it are not recorded in history. */
    private var suppressedJumpHref: String? = null

    /** Set while Return or Forward moves the page, so that move is not recorded as a new jump. */
    private var historyMoveInFlight = false

    /** Lazily wired once the navigator exists; see onCreate. */
    /**
     * The locator at [progression] (0 to 1) of the whole book, used when a sync
     * peer only reports a percentage. Falls back to the nearest listed position.
     */
    /** [locator] in this copy of the book; see [SavedPlace]. Null when it cannot be placed. */
    private suspend fun placeInBook(locator: Locator): Locator? {
        val pub = publication ?: return locator
        return SavedPlace.resolve(
            saved = locator,
            isInBook = { pub.linkWithHref(it.href) != null },
            progressionOf = { it.locations.totalProgression },
            locate = { progression -> withContext(Dispatchers.IO) { pub.locateProgression(progression) } }
        )
    }

    private suspend fun locatorForProgression(progression: Double): Locator? {
        val pub = publication ?: return null
        return withContext(Dispatchers.IO) {
            pub.locateProgression(progression)
                ?: RemoteProgressTarget.closestToProgression(pub.positions(), progression) {
                    it.locations.totalProgression
                }
        }
    }

    private val goToLocator: (Locator) -> Unit = { locator ->
        viewModel.uiState.value.currentLocation?.let { from ->
            navigationHistory.recordJump(
                from = from,
                to = locator,
                description = viewModel.uiState.value.resolveCurrentChapterTitle()
            )
        }
        navigator?.go(locator, false)
    }

    /**
     * True once this instance has opened the book. The view model outlives a rotation and
     * already reports the book as loaded, so the overlay needs its own signal.
     */
    private var readerReady by mutableStateOf(false)
    // The book is open before its first page is laid out, and one long chapter can take the
    // WebView many seconds. The loading screen waits for the page a little, then the reader
    // shows with a spinner so its controls and contents work in the meantime.
    private var firstPageLoaded by mutableStateOf(false)

    // Read aloud lives with this activity, so turning the phone or changing the theme ends it.
    // Set when the activity was recreated mid-playback, to start it again once the page is in.
    private var resumeTtsOnPageLoad = false
    private var pageLoadIsSlow by mutableStateOf(false)

    /** Every page's WebView reports a lost renderer; only the first report acts. */
    private var rendererGoneHandled = false
    /** A fixed-layout book keeps its publisher's pages, so the settings sheet offers less. */
    private var fixedLayout by mutableStateOf(false)
    private var currentBook: LibraryBook? = null
    private lateinit var settingsController: ReaderSettingsController
    private val snackbarHostState = SnackbarHostState()
    private lateinit var tapZoneHandler: TapZoneHandler
    private val floatingControlRegions = FloatingControlRegions()
    private lateinit var bookmarkManager: BookmarkManager
    private lateinit var sessionRecorder: ReadingSessionRecorder
    private lateinit var idleTimer: ReaderIdleTimer
    private var sessionRestored: Boolean = false
    private var historicalPace: ReadingPace = ReadingPace.NONE
    private lateinit var fontStore: FontStore
    private val bookTextWriter by lazy {
        BookTextSettingsWriter(
            CoroutineScope(appContainer.applicationScope.coroutineContext + Dispatchers.IO),
            appContainer.bookTextSettingsRepository
        )
    }
    private val fontPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importFontFromUri(uri)
        }
    }

    /**
     * The process drawing the pages crashed or Android reclaimed it. Reopening rebuilds the
     * pages at the saved place; a page that crashes it again straight away closes the reader.
     */
    private fun onPageRendererGone(crashed: Boolean) {
        if (rendererGoneHandled) return
        rendererGoneHandled = true
        val now = SystemClock.elapsedRealtime()
        when (rendererRecovery(crashed, now, lastRendererReopenMillis)) {
            RendererRecovery.Reopen -> {
                Log.w(TAG, "Page renderer gone (crashed=$crashed); reopening the reader")
                lastRendererReopenMillis = now
                recreate()
            }
            RendererRecovery.Close -> {
                Log.w(TAG, "Page renderer crashed again; closing the reader")
                lastRendererReopenMillis = null
                Toast.makeText(this, R.string.reader_page_crashed, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    @OptIn(ExperimentalReadiumApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        // The fragment manager restores EpubNavigatorFragment before the publication is
        // reopened, and the fragment has no no-arg constructor. Readium's dummy factory
        // stands in until the real factory replaces the fragment below.
        supportFragmentManager.fragmentFactory = EpubNavigatorFragment.createDummyFactory()
        super.onCreate(savedInstanceState)
        // The placeholder refuses to resume, and the real navigator is only attached once the
        // publication has reopened, so drop the restored placeholder straight away.
        supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG)?.let { restored ->
            supportFragmentManager.commitNow { remove(restored) }
        }
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            RendererGoneGuard(::onPageRendererGone),
            true
        )
        bookmarkRepository = appContainer.bookmarkRepository
        annotationRepository = appContainer.annotationRepository
        libraryRepository = appContainer.libraryRepository
        fontStore = FontStore(this)
        viewModel.setCustomFonts(fontStore.getCustomFonts())
        readerPreferencesStore = ReaderPreferencesStore.fromContext(this)

        sessionRecorder = ReadingSessionRecorder(
            repository = appContainer.readingSessionRepository,
            scope = lifecycleScope
        )
        lifecycle.addObserver(sessionRecorder)
        sessionRestored = sessionRecorder.restoreState(savedInstanceState)
        resumeTtsOnPageLoad = savedInstanceState?.getBoolean(STATE_TTS_RESUME) == true
        idleTimer = ReaderIdleTimer(
            scope = lifecycleScope,
            onIdle = { lastActivityAt ->
                windowController.applyKeepScreenOn(false)
                sessionRecorder.pause(atMillis = lastActivityAt)
            },
            onActive = {
                if (this::settingsController.isInitialized) {
                    windowController.applyKeepScreenOn(settingsController.settings.value.keepScreenOn)
                }
                sessionRecorder.resume()
            }
        )

        if (savedInstanceState == null) {
            viewModel.applyLaunchExtras(
                showToolbar = intent?.getBooleanExtra(EXTRA_SHOW_TOOLBAR, false) == true
            )
        }
        val importedPath = intent?.getStringExtra(EXTRA_FILE_PATH)
        var epubFile: File? = null

        if (!importedPath.isNullOrEmpty()) {
            val file = File(importedPath)
            try {
                val canonicalPath = file.canonicalPath
                val allowedPath = filesDir.canonicalPath
                if (canonicalPath.startsWith(allowedPath + File.separator)) {
                    epubFile = file
                }
            } catch (e: IOException) {
                Log.w(TAG, "Cannot resolve imported file canonical path", e)
            }
        }

        if (epubFile == null || !epubFile.exists()) {
            Log.e(TAG, "EPUB file does not exist: ${epubFile?.absolutePath}")
            Toast.makeText(this, getString(R.string.reader_epub_not_found), Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val httpClient = DefaultHttpClient()
        val assetRetriever = AssetRetriever(
            contentResolver = contentResolver,
            httpClient = httpClient
        )
        val publicationOpener = PublicationOpener(
            publicationParser = DefaultPublicationParser(
                this,
                httpClient = httpClient,
                assetRetriever = assetRetriever,
                pdfFactory = null
            ),
            onCreatePublication = {
                servicesBuilder.searchServiceFactory = StringSearchService.createDefaultFactory(
                    searchAlgorithm = CappedSearchAlgorithm(StringSearchService.IcuAlgorithm())
                )
            }
        )

        val savedSettings = readerPreferencesStore.load()
        settingsController = ReaderSettingsController(
            initialSettings = savedSettings,
            submitToNavigator = { navigator?.submitPreferences(it.toNavigatorPreferences()) },
            applyWindowBrightness = windowController::applyBrightnessToWindow,
            applyKeepScreenOn = windowController::applyKeepScreenOn,
            applyOrientation = windowController::applyOrientation,
            applyThemeBackground = { windowController.applyThemeBackground(it, animate = true) },
            save = readerPreferencesStore::save,
            saveBookText = { text -> bookStableId?.let { bookTextWriter.write(it, text) } },
            isCustomFont = { name -> fontStore.findByName(name) != null }
        )
        windowController.applyBrightnessToWindow(savedSettings.brightness)
        windowController.applyKeepScreenOn(savedSettings.keepScreenOn)
        if (savedSettings.fullScreen) windowController.applyFullScreenLayout(true)
        windowController.applyOrientation(savedSettings.orientation)
        windowController.applyThemeBackground(savedSettings.theme, animate = false)

        annotationManager = AnnotationManager(
            scope = lifecycleScope,
            repository = annotationRepository,
            navigatorProvider = { navigator },
            placeInBook = ::placeInBook,
            bookStableIdProvider = { bookStableId },
            annotationsProvider = { viewModel.uiState.value.annotations },
            onPendingHighlightChanged = { viewModel.pendingHighlightLocator = it },
            onShowHighlightTintSheet = { viewModel.setHighlightTintSheetVisible(true) },
            onSnackbar = { msg -> lifecycleScope.launch { snackbarHostState.showSnackbar(getString(msg)) } },
            onAnnotationNavigated = { viewModel.onAnnotationNavigated() }
        )
        textSelectionManager = TextSelectionManager(
            context = this,
            scope = lifecycleScope,
            navigatorProvider = { navigator },
            onHighlight = { annotationManager.saveSelectionAsHighlight() },
            onSnackbar = { msg -> lifecycleScope.launch { snackbarHostState.showSnackbar(msg) } },
            onSnackbarWithAction = { msg, actionLabel, onAction ->
                lifecycleScope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = actionLabel,
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        onAction()
                    }
                }
            },
            bookTitleProvider = { currentBook?.title ?: publication?.metadata?.title }
        )
        bookmarkManager = BookmarkManager(
            scope = lifecycleScope,
            repository = bookmarkRepository,
            navigatorLocator = { navigator?.currentLocator?.value?.toJSON()?.toString() },
            navigatorProvider = { navigator },
            placeInBook = ::placeInBook,
            onBookmarkToggled = { msg -> lifecycleScope.launch { snackbarHostState.showSnackbar(getString(msg)) } },
            onSheetClosed = { viewModel.onBookmarkSheetClosed() }
        )
        syncManager = ReaderSyncManager(
            context = this,
            scope = lifecycleScope,
            libraryRepository = libraryRepository,
            syncApi = appContainer.koreaderSyncApi,
            currentBookProvider = { currentBook },
            currentLocatorProvider = { viewModel.uiState.value.currentLocation },
            goToLocator = goToLocator,
            locatorForProgression = { progression -> locatorForProgression(progression) },
            onConflictState = { viewModel.setSyncConflict(it) },
            onSnackbar = { msg -> lifecycleScope.launch { snackbarHostState.showSnackbar(msg) } },
            onOpenNextBook = { nextBook ->
                startActivity(newIntent(this@ReaderActivity, nextBook.filePath))
                finish()
            }
        )
        syncManager.initialize()

        setContentView(R.layout.activity_reader)
        windowController.keepInsetsFromPages()
        addReaderOverlay()

        val targetFile = epubFile!!
        lifecycleScope.launch {
            try {
                val (loadedBook, pub) = withContext(Dispatchers.IO) {
                    val lookupPath = targetFile.canonicalPath
                    val book = libraryRepository.getBookByFilePath(lookupPath)
                        ?: libraryRepository.getBookByFilePath(targetFile.absolutePath)
                    val asset = assetRetriever.retrieve(targetFile).getOrElse {
                        throw RuntimeException("Failed to retrieve asset: $it")
                    }
                    val missingChapterMessage = getString(R.string.reader_missing_chapter)
                    val openedPub = publicationOpener.open(
                        asset,
                        allowUserInteraction = true,
                        onCreatePublication = {
                            container = CustomFontContainer(
                                inner = ChapterRepairContainer(
                                    inner = MissingChapterContainer(
                                        inner = container,
                                        readingOrder = manifest.readingOrder.map { it.url() },
                                        message = missingChapterMessage
                                    ),
                                    htmlReadingOrder = manifest.readingOrder
                                        .filter { it.mediaType?.isHtml == true }
                                        .map { it.url() },
                                    unreadableMessage = missingChapterMessage
                                ),
                                fontsDir = fontStore.fontsDir
                            )
                        }
                    ).getOrElse {
                        // A refused asset stays ours to close; only a publication takes it over.
                        asset.close()
                        throw RuntimeException("Failed to open publication: $it")
                    }
                    // Imports refuse DRM books now, but older libraries can hold one. Stop here,
                    // before the book is marked as being read, instead of failing in the navigator.
                    if (openedPub.isRestricted) {
                        runCatching { openedPub.close() }
                        throw DrmProtectedEpubException()
                    }
                    // A book whose spine lists no pages has nothing to show, and the
                    // navigator throws on it; older imports did not refuse one.
                    if (openedPub.readingOrder.isEmpty()) {
                        runCatching { openedPub.close() }
                        throw IllegalStateException("Publication has an empty reading order")
                    }
                    book to openedPub
                }
                // Hold it before the next suspension, so a reader destroyed while the book is
                // still loading closes it in onDestroy rather than leaking its open zip.
                this@ReaderActivity.publication = pub
                loadedBook?.let { book ->
                    settingsController.useBookText(
                        withContext(Dispatchers.IO) { appContainer.bookTextSettingsRepository.get(book.stableId) }
                    )
                }

                // Hardcover and the finish offer read the status from here, so it has to match
                // what is written to the library below.
                currentBook = loadedBook?.let { it.copy(readingStatus = it.readingStatus.whenOpened) }
                val stableId = loadedBook?.stableId
                viewModel.setBookStableId(stableId)
                val savedLocatorJson = loadedBook?.lastLocatorJson
                loadedBook?.let { book ->
                    val openedStatus = book.readingStatus.whenOpened
                    if (openedStatus != book.readingStatus) {
                        launch { libraryRepository.setReadingStatus(book.stableId, openedStatus) }
                    }
                    launch {
                        val sessions = appContainer.readingSessionRepository.getSessionsForBook(book.stableId)
                        historicalPace = ReadingPace.fromSessions(sessions)
                    }
                }

                // On recreation the retained view model holds the live position, which can be
                // newer than the row saved asynchronously in onPause.
                val retainedLocator = if (savedInstanceState != null) {
                    viewModel.uiState.value.currentLocation
                } else {
                    null
                }
                val initialLocator: Locator? = retainedLocator ?: savedLocatorJson?.let { json ->
                    try {
                        Locator.Companion.fromJSON(org.json.JSONObject(json))
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not parse saved locator, starting at beginning", e)
                        null
                    }
                }

                // The library's copy comes first: the reader may have corrected it there.
                val loadedTitle = loadedBook?.title?.ifBlank { null } ?: pub.metadata.title ?: getString(R.string.reader_fallback_title)
                val loadedAuthor = loadedBook?.authors?.firstOrNull() ?: pub.metadata.authors.firstOrNull()?.name
                val ttsFactory = runCatching {
                    AndroidTtsNavigatorFactory(application, pub)
                }.getOrNull()
                ttsPlayback = ttsFactory?.let { factory ->
                    ReaderTtsPlayback(
                        activity = this@ReaderActivity,
                        scope = lifecycleScope,
                        factory = factory,
                        navigatorProvider = { navigator },
                        controller = { ttsController },
                        onUtterance = ::onTtsUtterance,
                        // Following the voice is not a jump the reader made: mark the target so
                        // onJumpToLocator neither records history nor shows a banner.
                        onFollow = { suppressedJumpHref = it.href.toString() }
                    )
                }
                ttsController = ReaderTtsController(
                    initialState = if (ttsFactory != null) ReaderTtsState.IDLE else ReaderTtsState.UNAVAILABLE,
                    scope = lifecycleScope,
                    onPlay = { ttsPlayback?.play() ?: false },
                    onPause = { ttsPlayback?.pause() },
                    onStop = { ttsPlayback?.stop() },
                    onSetRate = { rate -> ttsPlayback?.setRate(rate) },
                    onSkipPrevious = { ttsPlayback?.skipPrevious() },
                    onSkipNext = { ttsPlayback?.skipNext() },
                    onError = { message ->
                        if (message != null) {
                            lifecycleScope.launch { snackbarHostState.showSnackbar(message) }
                        }
                    },
                    startFailedMessage = getString(R.string.reader_tts_start_failed)
                )
                ttsController.setRate(settingsController.settings.value.ttsRate)
                launch { ttsController.rate.collect(settingsController::submitTtsRate) }
                if (ttsFactory != null) {
                    val sessionMgr = TtsMediaSessionManager.create(
                        context = this@ReaderActivity,
                        onPlay = { ttsController.play() },
                        onPause = { ttsController.pause() },
                        onSkipNext = { ttsController.skipNext() },
                        onSkipPrevious = { ttsController.skipPrevious() },
                        onStop = { ttsController.stop() }
                    )
                    sessionMgr.updateMetadata(
                        bookTitle = loadedTitle,
                        author = loadedAuthor
                    )
                    ttsMediaSessionManager = sessionMgr

                    TtsAudioService.serviceListener = object : TtsAudioService.Listener {
                        override fun onPlay() { ttsController.play() }
                        override fun onPause() { ttsController.pause() }
                        override fun onSkipNext() { ttsController.skipNext() }
                        override fun onSkipPrevious() { ttsController.skipPrevious() }
                        override fun onStop() { ttsController.stop() }
                    }

                    launch {
                        combine(ttsController.state, ttsController.rate) { state, rate ->
                            state to rate
                        }.collect { (state, rate) ->
                            ttsMediaSessionManager?.updatePlaybackState(state, rate)
                            val stateSnapshot = viewModel.uiState.value
                            when (state) {
                                ReaderTtsState.PLAYING -> {
                                    TtsAudioService.startOrUpdate(
                                        context = this@ReaderActivity,
                                        bookTitle = stateSnapshot.bookTitle.ifEmpty { loadedTitle },
                                        author = stateSnapshot.bookAuthor ?: loadedAuthor,
                                        chapterTitle = stateSnapshot.currentChapterTitle,
                                        isPlaying = true,
                                        sessionToken = ttsMediaSessionManager?.sessionToken
                                    )
                                }
                                ReaderTtsState.PAUSED -> {
                                    TtsAudioService.startOrUpdate(
                                        context = this@ReaderActivity,
                                        bookTitle = stateSnapshot.bookTitle.ifEmpty { loadedTitle },
                                        author = stateSnapshot.bookAuthor ?: loadedAuthor,
                                        chapterTitle = stateSnapshot.currentChapterTitle,
                                        isPlaying = false,
                                        sessionToken = ttsMediaSessionManager?.sessionToken
                                    )
                                }
                                ReaderTtsState.IDLE,
                                ReaderTtsState.ERROR,
                                ReaderTtsState.UNAVAILABLE -> {
                                    TtsAudioService.stop(this@ReaderActivity)
                                }
                            }
                        }
                    }
                }
                searchController = ReaderSearchController(
                    scope = lifecycleScope,
                    searcher = BookSearcher(
                        scope = lifecycleScope,
                        searchFactory = { query, options ->
                            this@ReaderActivity.publication?.search(
                                query = query,
                                options = SearchService.Options(
                                    caseSensitive = options.caseSensitive,
                                    wholeWord = options.wholeWord
                                )
                            )
                        },
                        sectionTitle = pub.searchSectionTitles()
                    ),
                    history = SearchHistoryStore.create(this@ReaderActivity),
                    navigatorProvider = { navigator },
                    onJump = { to ->
                        viewModel.uiState.value.currentLocation?.let { from ->
                            navigationHistory.recordJump(
                                from = from,
                                to = to,
                                description = viewModel.uiState.value.resolveCurrentChapterTitle()
                            )
                        }
                    },
                    onResultHandled = { opened ->
                        viewModel.onSearchResultNavigated()
                        if (!opened) {
                            lifecycleScope.launch { snackbarHostState.showSnackbar(getString(R.string.reader_result_open_failed)) }
                        }
                    }
                )

                val fontDeclarations = viewModel.uiState.value.customFonts
                // The navigator computes positions and chapter titles on the main thread as it is
                // created. Readium keeps the positions once computed, so work both out here,
                // where a book with thousands of chapters cannot freeze the reader.
                val tocTitles = withContext(Dispatchers.Default) {
                    pub.positionsByReadingOrder()
                    NavigatorTocTitles.titlesByHref(pub.tableOfContents)
                }
                val startLocator = initialLocator?.let { placeInBook(it) }
                val navigatorFactory = EpubNavigatorFactory(pub)
                val fragmentFactory = navigatorFactory.createFragmentFactory(
                    initialLocator = startLocator,
                    initialPreferences = settingsController.settings.value.toNavigatorPreferences(),
                    listener = this@ReaderActivity,
                    paginationListener = object : EpubNavigatorFragment.PaginationListener {
                        override fun onPageLoaded() {
                            firstPageLoaded = true
                            if (resumeTtsOnPageLoad) {
                                resumeTtsOnPageLoad = false
                                ttsController.play()
                            }
                        }
                    },
                    configuration = EpubNavigatorFragment.Configuration(
                        selectionActionModeCallback = textSelectionManager.selectionActionMode()
                    ).apply {
                        // Readium adds these to every page it serves. A family needs a face,
                        // or Readium refuses the whole configuration and no book opens.
                        for (font in fontDeclarations) {
                            addFontFamilyDeclaration(FontFamily(font.name)) {
                                addFontFace { addSource(CustomFontInjector.servedUrl(font)) }
                            }
                        }
                    }
                )

                supportFragmentManager.fragmentFactory = fragmentFactory

                // The phone may have been locked or Home pressed while the book was opening.
                // Fragments cannot be attached then, so wait until the reader is back.
                lifecycle.withStarted {
                    supportFragmentManager.commitNow {
                        replace(R.id.navigator_container, EpubNavigatorFragment::class.java, null, NAVIGATOR_TAG)
                    }
                }
                navigator = supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) as EpubNavigatorFragment
                navigator?.let { NavigatorTocTitles.prime(it, tocTitles) }
                CustomFontInjector.inject(navigator, fontDeclarations)
                tapZoneHandler = TapZoneHandler(
                    context = this@ReaderActivity,
                    scope = lifecycleScope,
                    navigatorProvider = { navigator },
                    settingsProvider = { settingsController.settings.value },
                    onToggleMenu = { viewModel.toggleToolbar() },
                    onAnnouncement = { announcement -> viewModel.setPageAnnouncement(announcement) }
                )
                navigator?.addInputListener(tapZoneHandler.inputListener)
                navigator?.let { activeNavigator ->
                    // The reading direction is known only once the navigator has laid
                    // the book out, and can change with the reader's settings.
                    lifecycleScope.launch {
                        activeNavigator.overflow.collect { overflow ->
                            viewModel.setBookIsRightToLeft(overflow.readingProgression == ReadingProgression.RTL)
                        }
                    }
                }
                if (stableId != null && !sessionRestored) {
                    val initialProg = initialLocator?.locations?.totalProgression
                        ?: initialLocator?.locations?.progression
                    sessionRecorder.startSession(
                        bookId = stableId,
                        initialLocatorJson = savedLocatorJson,
                        initialProgression = initialProg
                    )
                }
                navigator?.let { activeNavigator ->
                    launch {
                        // Opening the controls asks again: the chapter buttons go by the answer,
                        // and a new font or text size can move a heading without moving the place.
                        // Picking a chapter that starts on the same page asks again too.
                        viewModel.uiState
                            .map { listOf(it.currentLocation, it.tocLinks, it.toolbarVisible, it.chosenTocHref) }
                            .distinctUntilChanged()
                            .collectLatest { _ ->
                                val state = viewModel.uiState.value
                                state.currentLocation?.let {
                                    findActiveTocFragment(activeNavigator, it.href.toString(), state.tocLinks, state.chosenTocHref)
                                }
                            }
                    }
                    var lastFontInjectedHref: String? = null
                    var saveLocatorJob: Job? = null
                    launch {
                        activeNavigator.currentLocator.collect { locator ->
                            val href = locator.href.toString()
                            if (href != lastFontInjectedHref) {
                                lastFontInjectedHref = href
                                CustomFontInjector.inject(activeNavigator, viewModel.uiState.value.customFonts)
                            }
                            tapZoneHandler.onReadingPositionChanged(locator)
                            // Read aloud turns pages on its own; that is reading too.
                            idleTimer.onActivity()
                            val locatorJson = locator.toJSON().toString()
                            viewModel.updateLocation(locator, locatorJson)
                            maybeOfferFinish(locator)
                            if (stableId != null) {
                                val progression = locator.locations.totalProgression
                                    ?: locator.locations.progression
                                sessionRecorder.updateLocation(locatorJson, progression)
                                saveLocatorJob?.cancel()
                                saveLocatorJob = launch {
                                    delay(500L)
                                    try {
                                        libraryRepository.saveLastLocator(
                                            stableId,
                                            locatorJson,
                                            System.currentTimeMillis()
                                        )
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Could not save reading position", e)
                                    }
                                }
                            }
                        }
                    }
                }
                launch {
                    navigationHistory.jumpNotice.collect { notice ->
                        jumpNoticeDismissJob?.cancel()
                        if (notice != null) {
                            jumpNoticeDismissJob = launch {
                                delay(12_000L)
                                navigationHistory.dismissJumpNotice()
                            }
                        }
                    }
                }

                stableId?.let { id ->
                    launch {
                        syncManager.pullRemoteProgress()
                    }
                    launch {
                        try {
                            bookmarkRepository.observeBookmarks(id).collect { stored ->
                                viewModel.setBookmarks(stored)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not observe bookmarks", e)
                        }
                    }
                    launch {
                        try {
                            annotationRepository.observeAnnotations(id).collect { stored ->
                                viewModel.setAnnotations(stored)
                                annotationManager.applyDecorations()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not observe annotations", e)
                        }
                    }
                }

                navigator?.addDecorationListener(
                    ANNOTATION_DECORATION_GROUP,
                    object : DecorableNavigator.Listener {
                        override fun onDecorationActivated(
                            event: DecorableNavigator.OnActivatedEvent
                        ): Boolean {
                            val annotationId = event.decoration.id
                                .removePrefix(ANNOTATION_DECORATION_PREFIX)
                                .toLongOrNull() ?: return false
                            val target = viewModel.uiState.value.annotations.firstOrNull { it.id == annotationId }
                                ?: return false
                            val message = target.note ?: annotationExcerpt(target)
                            lifecycleScope.launch { snackbarHostState.showSnackbar(message) }
                            return true
                        }
                    }
                )

                launch { searchController.decorateCompletedSearches() }

                viewModel.onPublicationLoaded(
                    bookStableId = stableId,
                    bookTitle = loadedTitle,
                    bookAuthor = loadedAuthor,
                    tableOfContents = pub.tableOfContents,
                    readingOrder = pub.readingOrder
                )
                fixedLayout = pub.metadata.layout == Layout.FIXED
                readerReady = true
                launch {
                    delay(SLOW_FIRST_PAGE_MILLIS)
                    pageLoadIsSlow = true
                }
            } catch (e: CancellationException) {
                // Rotation or leaving the screen, not a broken book.
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open publication", e)
                val message = if (e is DrmProtectedEpubException) {
                    getString(R.string.reader_drm_protected)
                } else {
                    // The cause is a Readium error chain, with class names; it goes to the log,
                    // and the reader gets a sentence they can act on.
                    getString(R.string.reader_epub_open_failed)
                }
                Toast.makeText(this@ReaderActivity, message, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    /**
     * Asks the page which contents anchor it has reached. Waits for the page to load, then asks
     * a few more times, because the first answer can come before the text is laid out.
     */
    private suspend fun findActiveTocFragment(
        activeNavigator: EpubNavigatorFragment,
        href: String,
        tocLinks: List<Pair<Link, Int>>,
        chosenTocHref: String?
    ) {
        val fragments = ActiveTocFragment.candidates(tocLinks.map { (link, _) -> link.href.toString() }, href)
        if (fragments.isEmpty()) return
        val chosen = chosenTocHref
            ?.takeIf { it.substringBefore('#') == href.substringBefore('#') }
            ?.substringAfter('#', "")
        val script = ActiveTocFragment.script(fragments, chosen)
        var answers = 0
        repeat(TOC_FRAGMENT_ATTEMPTS) {
            ActiveTocFragment.parse(activeNavigator.evaluateJavascript(script))?.let { fragment ->
                viewModel.setActiveTocFragment(href, fragment)
                if (++answers == TOC_FRAGMENT_ANSWERS) return
            }
            delay(TOC_FRAGMENT_RETRY_MILLIS)
        }
    }

    private fun navigateToTocLink(link: Link) {
        viewModel.uiState.value.currentLocation?.let { from ->
            navigationHistory.recordJump(
                from = from,
                description = viewModel.uiState.value.resolveCurrentChapterTitle()
            )
        }
        viewModel.chooseTocEntry(link.href.toString())
        navigator?.go(link, false)
        viewModel.setToolbarVisible(false)
    }

    /**
     * Builds the preferences handed to the Readium navigator, mapping the pure
     * Kotlin [com.jdluu.leafline.reader.theme.ReaderTheme] onto the Readium
     * theme at this Android boundary.
     */
    private fun ReaderSettings.toNavigatorPreferences(): EpubPreferences {
        val pageTheme = windowController.pageThemeFor(theme)
        val baseTheme = pageTheme.toReadiumTheme()
        return if (pageTheme == ReaderTheme.EINK) {
            epub.copy(
                theme = baseTheme,
                backgroundColor = org.readium.r2.navigator.preferences.Color(0xFFFFFFFF.toInt()),
                textColor = org.readium.r2.navigator.preferences.Color(0xFF000000.toInt())
            )
        } else {
            epub.copy(theme = baseTheme)
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (this::idleTimer.isInitialized) idleTimer.onActivity()
    }

    override fun onResume() {
        super.onResume()
        if (this::idleTimer.isInitialized) idleTimer.onActivity()
    }

    override fun onPause() {
        super.onPause()
        if (this::idleTimer.isInitialized) idleTimer.stop()
        val state = viewModel.uiState.value
        val stableId = state.bookStableId
        val locJson = state.currentLocatorJson ?: state.currentLocation?.toJSON()?.toString()
        if (stableId != null && locJson != null) {
            // Pausing can precede destruction; the save must outlive this scope.
            lifecycleScope.launch(Dispatchers.IO + NonCancellable) {
                try {
                    libraryRepository.saveLastLocator(
                        stableId,
                        locJson,
                        System.currentTimeMillis()
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Could not flush reading position on pause", e)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (this::sessionRecorder.isInitialized) {
            sessionRecorder.saveState(outState)
        }
        if (this::ttsController.isInitialized) {
            outState.putBoolean(STATE_TTS_RESUME, ttsController.resumesAfterRecreation(isChangingConfigurations))
        }
    }

    override fun onDestroy() {
        bookTextWriter.close()
        if (this::tapZoneHandler.isInitialized) {
            navigator?.removeInputListener(tapZoneHandler.inputListener)
        }
        if (this::sessionRecorder.isInitialized && isFinishing) {
            sessionRecorder.stopSession()
        }
        if (this::ttsController.isInitialized) {
            ttsController.stop()
        }
        ttsPlayback?.release()
        ttsPlayback = null
        ttsMediaSessionManager?.release()
        ttsMediaSessionManager = null
        TtsAudioService.serviceListener = null
        TtsAudioService.stop(this)
        navigationHistory.clear()
        jumpNoticeDismissJob?.cancel()
        val closingPublication = publication
        publication = null
        windowController.release()
        // Tears down the navigator and its WebViews before the book they read from closes.
        super.onDestroy()
        // Close it on every destroy, rotation and theme changes included: the recreated
        // reader opens its own copy, so one left open here leaks a zip file descriptor.
        if (closingPublication != null) {
            DeferredClose.schedule(
                scope = appContainer.applicationScope,
                close = { closingPublication.close() },
                onError = { e -> Log.w(TAG, "Could not close publication", e) }
            )
        }
    }

    private fun exportAnnotations(selected: List<Annotation>, title: String) {
        viewModel.showExportSheet(
            selectedAnnotations = selected,
            currentBook = currentBook,
            fallbackAuthorNames = publication?.metadata?.authors?.mapNotNull { it.name } ?: emptyList(),
            title = title
        )
    }

    /**
     * Passes touches through to the page unless the overlay is interactive or a gesture
     * starts on a floating control (the Return capsule, a snackbar action). Such a
     * gesture stays with the overlay until it ends, so the button receives its up event.
     */
    private class ReaderOverlayTouchContainer(
        context: Context,
        private val floatingControls: FloatingControlRegions,
        private val isInteractive: () -> Boolean
    ) : android.widget.FrameLayout(context) {

        private var floatingGesture = false
        private val windowOffset = IntArray(2)

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                getLocationInWindow(windowOffset)
                floatingGesture = !isInteractive() &&
                    floatingControls.contains(ev.x + windowOffset[0], ev.y + windowOffset[1])
            }
            if (!isInteractive() && !floatingGesture) {
                return false
            }
            val handled = super.dispatchTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                floatingGesture = false
            }
            return handled
        }
    }

    private fun importFontFromUri(androidUri: Uri) = lifecycleScope.launch {
        // A CJK font is tens of megabytes; copying it on the main thread froze the reader.
        val imported = withContext(Dispatchers.IO) {
            val fileName = contentResolver.query(androidUri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) cursor.getString(nameIndex) else null
                } else null
            }
            fontStore.importFont(androidUri, fileName).map { it to fontStore.getCustomFonts() }
        }
        imported.onFailure { e ->
            Log.w(TAG, "Could not import font", e)
            // A toast, not a snackbar: the picker is opened from the settings sheet, whose own
            // window would cover a snackbar in the reader's.
            Toast.makeText(this@ReaderActivity, R.string.reader_settings_font_import_failed, Toast.LENGTH_LONG).show()
        }
        imported.onSuccess { (customFont, updatedFonts) ->
            viewModel.setCustomFonts(updatedFonts)
            CustomFontInjector.inject(navigator, updatedFonts)
            val current = settingsController.settings.value
            val base = if (styleModeFor(current.epub.publisherStyles) == StyleMode.PUBLISHER) {
                current.epub.withStyleMode(StyleMode.CUSTOM)
            } else {
                current.epub
            }
            settingsController.submit(current.copy(epub = base.copy(fontFamily = FontFamily(customFont.name))))
        }
    }

    private fun addReaderOverlay() {
        val touchContainer = ReaderOverlayTouchContainer(this, floatingControlRegions) {
            viewModel.uiState.value.isOverlayInteractive
        }
        val composeView = ComposeView(this).apply {
            // Reader chrome (drawer, sheets, dialogs) has to use the same Leafline scheme as
            // the rest of the app. Without this wrapper the overlays fell back to Material's
            // baseline palette: lilac drawer surfaces and purple tab and row accents.
            setContent {
                val appearanceMode = remember {
                    AppearanceStore.fromContext(this@ReaderActivity).load()
                }
                LeaflineTheme(
                    mode = appearanceMode,
                    darkSystem = isSystemInDarkTheme()
                ) {
                    val reduceMotion = rememberReduceMotion()
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    Crossfade(
                        targetState = !uiState.isLoadingPublication && readerReady &&
                            (firstPageLoaded || pageLoadIsSlow),
                        animationSpec = leaflineTween(300, reduceMotion),
                        label = "reader_loading_crossfade"
                    ) { isReady ->
                        if (!isReady) {
                            ReaderLoadingScreen(
                                title = uiState.resolveLoadingTitle(currentBook?.title),
                                onBack = {
                                    finish()
                                    overridePendingTransition(
                                        0,
                                        if (reduceMotion) 0 else android.R.anim.fade_out
                                    )
                                }
                            )
                        } else {
                            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                            LaunchedEffect(drawerState.isOpen) {
                                viewModel.setDrawerOpen(drawerState.isOpen)
                            }
                            val scope = rememberCoroutineScope()
                            val searchState by searchController.searcher.state.collectAsState()
                            val searchHistory by searchController.history.history.collectAsState()
                            val currentChapterHref = uiState.currentChapterHref
                            val resolvedChapterTitle = uiState.resolveCurrentChapterTitle()
                            val currentSettings by settingsController.settings.collectAsState()
                            val bookTextActive by settingsController.bookTextActive.collectAsState()
                            // The minimal footer is drawn over the page, so reserve its height in the
                            // navigator; otherwise the last line of every page runs under the label.
                            LaunchedEffect(currentSettings.showMinimalHud) {
                                windowController.applyReadingFooterInset(currentSettings.showMinimalHud)
                            }
                            LaunchedEffect(currentSettings.fullScreen) {
                                windowController.applyFullScreenLayout(currentSettings.fullScreen)
                            }
                            val barsHidden = uiState.hidesSystemBars(currentSettings.fullScreen)
                            LaunchedEffect(barsHidden) { windowController.applySystemBars(barsHidden) }
                            val ttsState by ttsController.state.collectAsState()
                            val ttsSleepState by ttsController.sleepState.collectAsStateWithLifecycle()
                            val canNavigateHistoryBack by navigationHistory.canGoBack.collectAsState()
                            val canNavigateHistoryForward by navigationHistory.canGoForward.collectAsState()
                            val jumpNotice by navigationHistory.jumpNotice.collectAsState()
                            val chapterNav = remember(
                                uiState.tocLinks,
                                uiState.readingOrder,
                                uiState.currentLocation,
                                uiState.activeTocFragment
                            ) {
                                uiState.resolveChapterNavigation()
                            }
                            ReaderOverlay(
                                canNavigateHistoryBack = canNavigateHistoryBack,
                                canNavigateHistoryForward = canNavigateHistoryForward,
                                jumpNotice = jumpNotice,
                                floatingControlRegions = floatingControlRegions,
                                onNavigateHistoryBack = { navigateHistoryBack() },
                                onNavigateHistoryForward = { navigateHistoryForward() },
                                onDismissJumpNotice = { navigationHistory.dismissJumpNotice() },
                                title = uiState.bookTitle,
                                toolbarVisible = uiState.toolbarVisible,
                                onDismissToolbar = { viewModel.setToolbarVisible(false) },
                                tocLinks = uiState.tocLinks,
                                currentSettings = currentSettings,
                                pageTheme = windowController.pageThemeFor(currentSettings.theme),
                                drawerState = drawerState,
                                settingsSheetVisible = uiState.settingsSheetVisible,
                                bookmarks = uiState.bookmarks,
                                bookmarkActionsEnabled = uiState.bookStableId != null,
                                currentLocatorJson = uiState.currentLocatorJson,
                                annotations = uiState.annotations,
                                searchSheetVisible = uiState.searchSheetVisible,
                                searchState = searchState,
                                pageAnnouncement = uiState.pageAnnouncement,
                                snackbarHostState = snackbarHostState,
                                syncConflict = uiState.syncConflict,
                                onJumpToRemote = {
                                    uiState.syncConflict?.onJump?.invoke()
                                    viewModel.setSyncConflict(null)
                                },
                                onDismissSyncConflict = { viewModel.setSyncConflict(null) },
                                onBack = {
                                    finish()
                                    overridePendingTransition(
                                        0,
                                        if (reduceMotion) 0 else android.R.anim.fade_out
                                    )
                                },
                                onOpenToc = { scope.launch { drawerState.open() } },
                                onOpenSettings = { viewModel.setSettingsSheetVisible(true) },
                                onDismissSettings = { viewModel.setSettingsSheetVisible(false) },
                                customFonts = uiState.customFonts,
                                onImportFont = {
                                    fontPickerLauncher.launchOrElse(arrayOf("font/*", "application/*")) {
                                        // A toast: the settings sheet covers the reader's snackbar.
                                        Toast.makeText(this@ReaderActivity, R.string.no_files_app, Toast.LENGTH_LONG).show()
                                    }
                                },
                                onDeleteFont = { font ->
                                    fontStore.deleteFont(font)
                                    val updatedFonts = fontStore.getCustomFonts()
                                    viewModel.setCustomFonts(updatedFonts)
                                    CustomFontInjector.inject(navigator, updatedFonts)
                                    val current = settingsController.settings.value
                                    if (current.epub.fontFamily?.name == font.name) {
                                        settingsController.submit(current.copy(epub = current.epub.copy(fontFamily = null)))
                                    }
                                },
                                onToggleBookmark = { bookmarkManager.toggle(uiState.bookStableId, resolvedChapterTitle) },
                                onBookmarkClick = { bookmarkManager.navigateTo(it) },
                                onDeleteBookmark = { bookmarkManager.delete(it) },
                                onAnnotationClick = { annotationManager.navigateTo(it) },
                                onDeleteAnnotation = { annotationManager.delete(it) },
                                onRestoreAnnotation = { annotationManager.restore(it) },
                                onEditAnnotation = { annotation, note ->
                                    annotationManager.updateNote(annotation, note)
                                },
                                onChangeColor = { annotation, tint ->
                                    annotationManager.updateColor(annotation, tint.hex)
                                },
                                onExportAnnotations = { selected ->
                                    exportAnnotations(selected, uiState.bookTitle)
                                },
                                onTocClick = { link ->
                                    navigateToTocLink(link)
                                    scope.launch { drawerState.close() }
                                },
                                onSettingsChange = { settings -> settingsController.submit(settings) },
                                onBrightnessChange = { value -> settingsController.submitBrightness(value) },
                                onBrightnessReset = { settingsController.submitBrightness(null) },
                                bookTextActive = bookTextActive,
                                onBookTextActiveChange = if (uiState.bookStableId != null) settingsController::setBookTextActive else null,
                                fixedLayout = fixedLayout,
                                onOpenSearch = { viewModel.setSearchSheetVisible(true) },
                                onDismissSearch = { viewModel.setSearchSheetVisible(false) },
                                currentChapterTitle = resolvedChapterTitle,
                                currentChapterHref = currentChapterHref,
                                recentSearches = searchHistory,
                                onSubmitSearch = { query, options -> searchController.submit(query, options) },
                                onRemoveRecentSearch = { searchController.history.removeQuery(it) },
                                onClearRecentSearches = { searchController.history.clear() },
                                onClearSearch = { searchController.clear() },
                                onSearchResultClick = { result -> searchController.open(result) },
                                highlightTintSheetVisible = uiState.highlightTintSheetVisible,
                                onHighlightTintSelected = { tint ->
                                    viewModel.setHighlightTintSheetVisible(false)
                                    annotationManager.saveHighlightWithTint(tint, viewModel.pendingHighlightLocator)
                                },
                                ttsState = ttsState,
                                ttsRate = ttsController.rate.collectAsStateWithLifecycle().value,
                                ttsSleepState = ttsSleepState,
                                onTtsPlay = { ttsController.play() },
                                onTtsPause = { ttsController.pause() },
                                onTtsStop = { ttsController.stop() },
                                onTtsSkipPrevious = { ttsController.skipPrevious() },
                                onTtsSkipNext = { ttsController.skipNext() },
                                onTtsRateChange = { rate -> ttsController.setRate(rate) },
                                onSetTtsSleepTimer = { option ->
                                    ttsController.setSleepTimer(
                                        option = option,
                                        currentChapterHref = navigator?.currentLocator?.value?.href?.toString()
                                    )
                                },
                                bookReadingPace = historicalPace + (if (::sessionRecorder.isInitialized) sessionRecorder.currentPace() else ReadingPace.NONE),
                                activeFootnote = uiState.activeFootnote,
                                onDismissFootnote = { viewModel.setActiveFootnote(null) },
                                bookIsRightToLeft = uiState.bookIsRightToLeft,
                                canSkipPreviousChapter = chapterNav.canSkipPrevious,
                                canSkipNextChapter = chapterNav.canSkipNext,
                                onPreviousChapter = {
                                    chapterNav.previousChapterIndex?.let {
                                        navigateToTocLink(chapterNav.chapterItems[it])
                                    }
                                },
                                onNextChapter = {
                                    chapterNav.nextChapterIndex?.let {
                                        navigateToTocLink(chapterNav.chapterItems[it])
                                    }
                                },
                                onSeekToPercentage = { percent ->
                                    lifecycleScope.launch {
                                        locatorForProgression(percent / 100.0)?.let { target ->
                                            goToLocator(target)
                                            viewModel.setToolbarVisible(false)
                                        }
                                    }
                                },
                                onCycleMinimalHudMode = { settingsController.cycleMinimalHudMode() },
                                onJumpToFootnote = { locatorJson ->
                                    try {
                                        val locator = Locator.fromJSON(org.json.JSONObject(locatorJson))
                                        if (locator != null) {
                                            onJumpToLocator(locator)
                                            navigator?.go(locator, animated = false)
                                        }
                                    } catch (_: Exception) {}
                                }
                            )
                            if (!firstPageLoaded) {
                                ReaderPageLoadingIndicator()
                            }
                            val exportData = uiState.exportSheetData
                            if (uiState.exportSheetVisible && exportData != null) {
                                NotesExportSheet(
                                    notesExporter = appContainer.notesExporter,
                                    singleBookData = exportData,
                                    onDismiss = { viewModel.dismissExportSheet() }
                                )
                            }
                        }
                    }
                }
            }
        }
        val layoutParams = android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        )
        touchContainer.addView(composeView, layoutParams)
        addContentView(touchContainer, layoutParams)
    }

    // Activity.dispatchKeyEvent is public; androidx core marks its own override restricted,
    // which lint reports on every subclass that overrides it.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The focused page view takes media buttons before the window's fallback passes
        // them to the media session, so a headset's pause did nothing while the reader
        // was open. Send them to the session directly.
        if (com.jdluu.leafline.reader.navigation.HardwareKeyNavigator.isMediaButton(event.keyCode)) {
            getSystemService(AudioManager::class.java)?.dispatchMediaKeyEvent(event)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (this::settingsController.isInitialized &&
            this::tapZoneHandler.isInitialized &&
            settingsController.settings.value.epub.scroll != true
        ) {
            val settings = settingsController.settings.value
            val isTtsSpeaking = this::ttsController.isInitialized &&
                ttsController.state.value == ReaderTtsState.PLAYING

            val direction = com.jdluu.leafline.reader.navigation.HardwareKeyNavigator.resolveDirection(
                keyCode = keyCode,
                volumeKeyNavigation = settings.volumeKeyNavigation,
                invertVolumeKeys = settings.invertVolumeKeys,
                isTtsSpeaking = isTtsSpeaking,
                rightToLeft = tapZoneHandler.isRightToLeft()
            )

            if (direction != null) {
                val animated = tapZoneHandler.pageTurnAnimated(settings)
                val handled = when (direction) {
                    com.jdluu.leafline.reader.navigation.PageNavigationDirection.FORWARD -> {
                        navigator?.goForward(animated) ?: false
                    }
                    com.jdluu.leafline.reader.navigation.PageNavigationDirection.BACKWARD -> {
                        navigator?.goBackward(animated) ?: false
                    }
                }
                if (handled && settings.hapticFeedback) {
                    tapZoneHandler.performHapticFeedback()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onExternalLinkActivated(url: AbsoluteUrl) {
        if (!url.isHttp) return
        val uri = Uri.parse(url.toString())
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            lifecycleScope.launch { snackbarHostState.showSnackbar(getString(R.string.reader_no_app_for_link)) }
        }
    }

    override fun onJumpToLocator(locator: Locator) {
        // TTS sentence following shares the current href: never treat it as a jump.
        if (suppressedJumpHref == locator.href.toString()) {
            suppressedJumpHref = null
            return
        }
        if (historyMoveInFlight) {
            historyMoveInFlight = false
            return
        }
        val current = viewModel.uiState.value.currentLocation ?: return
        navigationHistory.recordJump(
            from = current,
            to = locator,
            description = viewModel.uiState.value.resolveCurrentChapterTitle()
        )
    }

    override fun shouldFollowInternalLink(
        link: Link,
        context: HyperlinkNavigator.LinkContext?
    ): Boolean {
        if (!settingsController.settings.value.previewFootnotes) {
            return true
        }

        val targetUrl = link.url()
        val fragment = targetUrl.fragment
        if (!FootnoteDetector.isLikelyFootnoteLink(
                urlPath = targetUrl.path,
                fragment = fragment,
                rels = link.rels
            )
        ) {
            return true
        }

        val pub = publication ?: return true
        val targetLocator = pub.locatorFromLink(link)
        val targetLocatorJson = targetLocator?.toJSON()?.toString()

        lifecycleScope.launch {
            val footnote = FootnoteResolver(pub).resolve(link, targetLocatorJson)
            if (footnote != null && footnote.text.isNotBlank()) {
                viewModel.setActiveFootnote(footnote)
            } else {
                if (targetLocator != null) {
                    onJumpToLocator(targetLocator)
                    navigator?.go(targetLocator, animated = false)
                }
            }
        }

        return false
    }

    private fun navigateHistoryBack() {
        val current = viewModel.uiState.value.currentLocation ?: return
        val target = navigationHistory.goBack(current) ?: return
        historyMoveInFlight = true
        navigator?.go(target, false)
        viewModel.setPageAnnouncement(getString(R.string.reader_returned_back))
    }

    private fun navigateHistoryForward() {
        val current = viewModel.uiState.value.currentLocation ?: return
        val target = navigationHistory.goForward(current) ?: return
        historyMoveInFlight = true
        navigator?.go(target, false)
        viewModel.setPageAnnouncement(getString(R.string.reader_navigated_forward))
    }

    /** Keeps the chapter shown in the notification and media session on the sentence read. */
    private fun onTtsUtterance(utteranceLocator: Locator) {
        ttsController.onLocatorChanged(utteranceLocator.href.toString())
        val chapterTitle = viewModel.updateTtsChapterForUtterance(
            utteranceHref = utteranceLocator.href.toString(),
            fallbackBookTitle = publication?.metadata?.title
        )
        val stateSnapshot = viewModel.uiState.value
        ttsMediaSessionManager?.updateMetadata(
            bookTitle = stateSnapshot.bookTitle,
            author = stateSnapshot.bookAuthor,
            chapterTitle = chapterTitle
        )
        if (ttsController.state.value == ReaderTtsState.PLAYING || ttsController.state.value == ReaderTtsState.PAUSED) {
            TtsAudioService.startOrUpdate(
                context = this@ReaderActivity,
                bookTitle = stateSnapshot.bookTitle,
                author = stateSnapshot.bookAuthor,
                chapterTitle = chapterTitle,
                isPlaying = (ttsController.state.value == ReaderTtsState.PLAYING),
                sessionToken = ttsMediaSessionManager?.sessionToken
            )
        }
    }

    /** True once this reader has offered to mark the book finished. */
    private var finishOffered = false

    /**
     * Offers, once per visit and while the reader is on the page, to mark the book
     * finished near its end. This used to be a dialog raised from onStop, which popped
     * up whenever the app was backgrounded near the end and could leak a window.
     */
    private fun maybeOfferFinish(locator: Locator) {
        if (finishOffered) return
        val book = currentBook ?: return
        if (book.readingStatus != ReadingStatus.READING) return
        val progression = locator.locations.totalProgression ?: return
        if (progression < FINISH_OFFER_PROGRESSION) return
        finishOffered = true
        lifecycleScope.launch {
            val next = syncManager.nextInSeries(book)
            val result = snackbarHostState.showSnackbar(
                message = if (next != null) getString(R.string.reader_near_end_next, next.title) else getString(R.string.reader_near_end),
                actionLabel = if (next != null) getString(R.string.reader_finish_read_next) else getString(R.string.reader_mark_finished),
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                syncManager.markFinished(book, next)
                currentBook = book.copy(readingStatus = ReadingStatus.FINISHED)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (this::sessionRecorder.isInitialized && isFinishing) {
            sessionRecorder.stopSession()
        }
        if (this::ttsController.isInitialized && isFinishing) {
            ttsController.stop()
        }
        if (this::syncManager.isInitialized) {
            syncManager.pushProgressOnExit()
        }
    }
}
