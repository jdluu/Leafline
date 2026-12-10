package com.jdluu.leafline

import com.jdluu.leafline.library.importStage
import com.jdluu.leafline.library.backup.BackupRestoreState
import com.jdluu.leafline.library.importMessage
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import android.content.Context
import android.content.Intent
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.hardcover.HardcoverBookPreference
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.hardcover.HardcoverOAuthException
import com.jdluu.leafline.hardcover.HardcoverTrackingDecision
import com.jdluu.leafline.library.BookArtifactCleanup
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ImportProgress
import com.jdluu.leafline.library.ImportProblemsDialog
import com.jdluu.leafline.library.LibraryFolderStore
import com.jdluu.leafline.library.LibraryFolderViewModel
import com.jdluu.leafline.library.LibraryFolderViewModelFactory
import com.jdluu.leafline.library.LibraryLayoutStore
import com.jdluu.leafline.library.LibraryScreen
import com.jdluu.leafline.library.LibrarySortStore
import com.jdluu.leafline.library.LibraryViewModelFactory
import com.jdluu.leafline.library.SafFolderMetadata
import com.jdluu.leafline.library.cover.BitmapMemoryCache
import com.jdluu.leafline.library.rescan.FolderRescanViewModel
import com.jdluu.leafline.library.rescan.FolderRescanViewModelFactory
import com.jdluu.leafline.library.rescan.createFolderRescanRunner
import com.jdluu.leafline.opds.OpdsDownloadManager
import com.jdluu.leafline.opds.OpdsViewModel
import com.jdluu.leafline.opds.OpdsViewModelFactory
import com.jdluu.leafline.opds.ui.OpdsScreen
import com.jdluu.leafline.settings.hardcoverFailureText
import com.jdluu.leafline.settings.hardcoverSignInProblemText
import com.jdluu.leafline.settings.HardcoverTrackingPrompt
import com.jdluu.leafline.settings.SettingsTab
import com.jdluu.leafline.theme.AppearanceStore
import com.jdluu.leafline.theme.LeaflineTheme
import com.jdluu.leafline.theme.LocalReduceMotion
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

private const val TAG = "MainActivity"

private const val HARDCOVER_REDIRECT_SCHEME = "com.jdluu.leafline"
private const val HARDCOVER_REDIRECT_PATH = "/oauth2/callback"

class MainActivity : ComponentActivity() {
    companion object {
        internal const val EPUB_MIME_TYPE = "application/epub+zip"

        fun newIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java)
        }
    }

    private val snackbarMessages = Channel<String>(Channel.BUFFERED)
    internal val snackbarFlow = snackbarMessages.receiveAsFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent { LeaflineApp(this as MainActivity) }
        // The intent this activity was created with, not the `intent` property: on a
        // warm start getIntent() has not been updated yet at this point.
        handleHardcoverRedirect(getIntent())
        // A recreated activity was already handed this book before it was recreated.
        if (savedInstanceState == null) handleIncomingEpub(getIntent())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleHardcoverRedirect(intent)
        handleIncomingEpub(intent)
    }

    /** Imports a book another app opened or shared with Leafline; the library then opens it. */
    private fun handleIncomingEpub(intent: Intent?) {
        val uri = incomingEpubUri(intent) ?: return
        appContainer.libraryImportRunner.importAndOpen(uri.toString())
    }

    /**
     * Completes a Hardcover sign-in the browser handed back.
     *
     * The scheme is matched in the manifest, but the path is checked here: another app
     * can send an intent with our scheme, and only this one leads anywhere.
     */
    private fun handleHardcoverRedirect(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != HARDCOVER_REDIRECT_SCHEME) return
        if (!data.toString().contains(HARDCOVER_REDIRECT_PATH)) return

        lifecycleScope.launch {
            val coordinator = applicationContext.appContainer.hardcoverOAuth
            try {
                val config = coordinator.completeAuthorization(data.toString())
                showMessage(
                    if (config.userId != null) {
                        getString(R.string.hardcover_connected_as, config.userId.toString())
                    } else {
                        getString(R.string.hardcover_connected)
                    }
                )
            } catch (e: HardcoverOAuthException) {
                showMessage(resources.hardcoverSignInProblemText(e))
            } catch (e: Exception) {
                showMessage(resources.hardcoverFailureText(e, R.string.hardcover_sign_in_try_again))
            } finally {
                // Re-publish disk state into the reactive store so Settings updates without restart.
                HardcoverConfigStore.config = applicationContext.appContainer.hardcoverConfigStore.load()
            }
        }
    }

    fun showMessage(message: String) {
        snackbarMessages.trySend(message)
    }

    fun saveLibraryFolder(uri: Uri, context: Context) {
        try {
            contentResolver.takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w(TAG, "Folder permission could not be persisted", e)
        }
        LibraryFolderStore.fromContext(context).add(uri.toString())
        showMessage(getString(R.string.library_folder_added))
    }
}

private enum class LeaflineTab(@StringRes val label: Int) {
    Library(R.string.tab_library),
    Explore(R.string.tab_explore),
    Settings(R.string.settings_settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaflineApp(activity: MainActivity) {
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModelFactory(
            repository = activity.appContainer.libraryRepository,
            coverLoader = activity.appContainer.coverLoader,
            sortStore = LibrarySortStore.fromContext(activity),
            readingSessionRepository = activity.appContainer.readingSessionRepository,
            layoutStore = LibraryLayoutStore.fromContext(activity),
            importReconciler = activity.appContainer.libraryImportReconciler,
            importScope = activity.appContainer.applicationScope,
            onBooksDeleted = { deleted, remaining ->
                BookArtifactCleanup.cleanUp(
                    filesDir = activity.applicationContext.filesDir,
                    deletedBooks = deleted,
                    remainingBooks = remaining,
                    evictMemoryCache = BitmapMemoryCache::evict
                )
            },
            onMarkedFinished = activity.appContainer::noteFinishedInLibrary
        )
    )

    val libraryFolderViewModel: LibraryFolderViewModel = viewModel(
        factory = LibraryFolderViewModelFactory(
            store = LibraryFolderStore.fromContext(activity),
            metadata = SafFolderMetadata(activity.contentResolver)
        )
    )

    val folderRescanViewModel: FolderRescanViewModel = viewModel(
        factory = FolderRescanViewModelFactory(
            runner = createFolderRescanRunner(
                context = activity,
                importer = activity.appContainer.epubImporter,
                repository = activity.appContainer.libraryRepository,
                deleteOrphanedFile = activity.appContainer::deleteOrphanedBookFile
            )
        )
    )

    val opdsViewModel: OpdsViewModel = viewModel(
        factory = OpdsViewModelFactory(
            feedStore = activity.appContainer.opdsFeedStore,
            opdsClient = activity.appContainer.opdsClient,
            downloadManager = remember {
                OpdsDownloadManager(
                    context = activity.applicationContext,
                    opdsClient = activity.appContainer.opdsClient,
                    importer = activity.appContainer.epubImporter,
                    importReconciler = activity.appContainer.libraryImportReconciler,
                    scope = activity.appContainer.applicationScope
                )
            },
            libraryRepository = activity.appContainer.libraryRepository,
            searchHistoryStore = remember {
                com.jdluu.leafline.reader.search.SearchHistoryStore.createOpds(activity)
            }
        )
    )

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val libraryBooks by libraryViewModel.books.collectAsStateWithLifecycle()
    // Library is the start destination: Back from Explore or Settings returns to it
    // instead of closing the app. Handlers inside each tab are registered later and
    // still take Back first.
    BackHandler(enabled = selectedTab != LeaflineTab.Library.ordinal) {
        selectedTab = LeaflineTab.Library.ordinal
    }
    val libraryListState = rememberLazyListState()
    val libraryGridState = rememberLazyGridState()
    var librarySearchActive by rememberSaveable { mutableStateOf(false) }
    val opdsGridState = rememberLazyGridState()
    var opdsSearchActive by rememberSaveable { mutableStateOf(false) }
    val settingsScrollState = rememberScrollState()
    val context = LocalContext.current
    val appearanceStore = remember { AppearanceStore.fromContext(context) }
    var appearance by remember { mutableStateOf(appearanceStore.load()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val importRunner = activity.appContainer.libraryImportRunner
    val importProgress by importRunner.progress.collectAsStateWithLifecycle()
    val importProblems by importRunner.problems.collectAsStateWithLifecycle()
    val backupState by activity.appContainer.backupRunner.state.collectAsStateWithLifecycle()

    // A restore can finish after its sheet has closed, so the reload watches the runner,
    // not the sheet. Each restore is a new Restored, so a second identical one reloads too.
    LaunchedEffect(backupState as? BackupRestoreState.Restored) {
        if (backupState is BackupRestoreState.Restored) {
            appearance = appearanceStore.load()
            libraryViewModel.reloadPreferences()
            opdsViewModel.reloadFeeds()
        }
    }

    LaunchedEffect(activity) {
        importRunner.messages.collect { activity.showMessage(activity.resources.importMessage(it)) }
    }

    LaunchedEffect(activity) {
        activity.snackbarFlow.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val importEpubLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri>? ->
        val uriList = uris?.takeIf { it.isNotEmpty() } ?: return@rememberLauncherForActivityResult
        importRunner.importFiles(uriList.map(Uri::toString))
    }

    var pendingReplaceFolderUri by rememberSaveable { mutableStateOf<String?>(null) }

    // A book the reader has not yet decided about, held by id while the prompt is open so
    // a rotation keeps the question on screen.
    var pendingTrackingBookId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingTrackingBook = libraryBooks.firstOrNull { it.stableId == pendingTrackingBookId }

    val addLibraryFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        val replaceUri = pendingReplaceFolderUri
        pendingReplaceFolderUri = null
        uri?.let { selectedUri ->
            if (replaceUri != null) {
                // Reselect: drop the stale stored entry (releasing any held grant) before adding
                // the replacement so the new grant is the only one held for this location.
                libraryFolderViewModel.remove(replaceUri)
            }
            activity.saveLibraryFolder(selectedUri, context)
            importRunner.importFolder(selectedUri.toString())
        }
        // Reflect add, reselect, or a cancelled picker in the open folder sheet.
        libraryFolderViewModel.refresh()
    }

    LeaflineTheme(
            mode = appearance,
            darkSystem = isSystemInDarkTheme()
        ) {
        val reduceMotion = LocalReduceMotion.current
        val launchReader: (LibraryBook) -> Unit = { book ->
            activity.startActivity(ReaderActivity.newIntent(activity, book.filePath))
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(if (reduceMotion) 0 else android.R.anim.fade_in, 0)
        }

        /**
         * Opens a book, asking first when Hardcover is on and the reader has chosen to be
         * asked about this one. Any failure to read the setting opens the book rather than
         * blocking reading behind a question about a background feature.
         */
        val openReaderOrAsk: (LibraryBook) -> Unit = { book ->
            val shouldAsk = runCatching {
                // The in-memory config restored at startup, not load(): load() reads
                // preferences and decrypts through the Keystore on the main thread on
                // every tap. Before the restore finishes this reads as off, which opens
                // the book, the same outcome as any other failure here.
                HardcoverConfigStore.config?.enabled == true &&
                    activity.appContainer.hardcoverTracking.decide(
                        book.stableId,
                        BookIdentity.publicationOf(book.stableId)
                    ) == HardcoverTrackingDecision.Ask
            }.getOrDefault(false)

            if (shouldAsk) {
                pendingTrackingBookId = book.stableId
            } else {
                launchReader(book)
            }
        }

        // A book another app handed over opens once it is in the library, the same way a
        // tap on its cover would, including the Hardcover question when that applies.
        LaunchedEffect(activity) {
            importRunner.toOpen.collect { fileHash ->
                activity.appContainer.libraryRepository.getBookByFileHash(fileHash)?.let(openReaderOrAsk)
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            // The library's import button lives here rather than inside the tab, so the
            // Scaffold lifts it above a snackbar instead of letting the snackbar cover it.
            // Hidden on an empty library: the empty state already offers the same action.
            floatingActionButton = {
                if (selectedTab == LeaflineTab.Library.ordinal && libraryBooks.isNotEmpty()) {
                    FloatingActionButton(
                        onClick = { importEpubLauncher.launch(arrayOf(MainActivity.EPUB_MIME_TYPE)) }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.library_import_epub))
                    }
                }
            },
            // Each tab's top app bar applies the status-bar inset itself. Letting the
            // Scaffold pad the top as well put an empty band above every tab's title.
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            bottomBar = {
                NavigationBar {
                    LeaflineTab.entries.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = {
                                Icon(
                                    when (tab) {
                                        LeaflineTab.Library -> Icons.AutoMirrored.Filled.LibraryBooks
                                        LeaflineTab.Explore -> Icons.Default.Explore
                                        LeaflineTab.Settings -> Icons.Default.Settings
                                    },
                                    contentDescription = stringResource(tab.label)
                                )
                            },
                            label = { Text(stringResource(tab.label)) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                val showingImportBanner = importProgress != null
                importProgress?.let { progress ->
                    ImportProgressBanner(progress = progress, modifier = Modifier.statusBarsPadding())
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // The banner already sits below the status bar; stop the tab's
                        // top bar from adding the inset a second time beneath it.
                        .consumeWindowInsets(if (showingImportBanner) WindowInsets.statusBars else WindowInsets(0))
                ) {
                    when (LeaflineTab.entries.getOrNull(selectedTab)) {
                        LeaflineTab.Library -> LibraryScreen(
                            viewModel = libraryViewModel,
                            foldersViewModel = libraryFolderViewModel,
                            folderRescanViewModel = folderRescanViewModel,
                            notesExporter = activity.appContainer.notesExporter,
                            listState = libraryListState,
                            gridState = libraryGridState,
                            searchActive = librarySearchActive,
                            onSearchActiveChange = { librarySearchActive = it },
                            onImportEpub = { importEpubLauncher.launch(arrayOf(MainActivity.EPUB_MIME_TYPE)) },
                            onAddLibraryFolder = { addLibraryFolderLauncher.launch(null) },
                            onReselectFolder = { uri ->
                                pendingReplaceFolderUri = uri
                                addLibraryFolderLauncher.launch(null)
                            },
                            onOpenBook = openReaderOrAsk
                        )
                        LeaflineTab.Explore -> OpdsScreen(
                            viewModel = opdsViewModel,
                            gridState = opdsGridState,
                            searchActive = opdsSearchActive,
                            onSearchActiveChange = { opdsSearchActive = it },
                            onOpenBook = openReaderOrAsk
                        )
                        LeaflineTab.Settings -> SettingsTab(
                            appearance = appearance,
                            onAppearanceChange = { selected ->
                                appearance = selected
                                appearanceStore.save(selected)
                            },
                            notesExporter = activity.appContainer.notesExporter,
                            backupRunner = activity.appContainer.backupRunner,
                            scrollState = settingsScrollState
                        )
                        null -> {}
                    }

                    importProblems.firstOrNull()?.let { report ->
                        ImportProblemsDialog(report = report, onDismiss = importRunner::dismissProblem)
                    }

                    pendingTrackingBook?.let { book ->
                        HardcoverTrackingPrompt(
                            onAnswer = { tracked ->
                                activity.appContainer.hardcoverTracking.remember(
                                    book.stableId,
                                    if (tracked) {
                                        HardcoverBookPreference.TRACK
                                    } else {
                                        HardcoverBookPreference.IGNORE
                                    }
                                )
                                pendingTrackingBookId = null
                                launchReader(book)
                            },
                            onDismiss = {
                                // Dismissing is not an answer: nothing is remembered and
                                // the book opens, so the question can be asked again.
                                pendingTrackingBookId = null
                                launchReader(book)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportProgressBanner(progress: ImportProgress, modifier: Modifier = Modifier) {
    val stageLabel = LocalResources.current.importStage(progress.stage)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Padding.screen, vertical = Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (progress.total != null && progress.total > 0) {
                        stringResource(R.string.import_progress, stageLabel, progress.processed, progress.total)
                    } else {
                        stageLabel
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(Spacing.xs))
            val total = progress.total
            if (total != null && total > 0) {
                LinearProgressIndicator(
                    progress = { (progress.processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
