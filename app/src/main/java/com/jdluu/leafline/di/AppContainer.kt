package com.jdluu.leafline.di

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.LeaflineApplication
import com.jdluu.leafline.ReadiumEpubImporter
import com.jdluu.leafline.export.NotesExporter
import com.jdluu.leafline.hardcover.HardcoverApi
import com.jdluu.leafline.hardcover.HardcoverClient
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.BuildConfig
import com.jdluu.leafline.hardcover.HardcoverConfigPersistence
import com.jdluu.leafline.hardcover.HardcoverOAuthClient
import com.jdluu.leafline.hardcover.HardcoverOAuthCoordinator
import com.jdluu.leafline.hardcover.HardcoverTokenProvider
import com.jdluu.leafline.hardcover.HardcoverTrackingResolver
import com.jdluu.leafline.hardcover.HardcoverTrackingStorage
import com.jdluu.leafline.hardcover.HardcoverConfigStorage
import com.jdluu.leafline.hardcover.HardcoverSyncer
import com.jdluu.leafline.library.LibraryLayoutStore
import com.jdluu.leafline.library.LibrarySortStore
import com.jdluu.leafline.library.data.AnnotationRepository
import com.jdluu.leafline.library.data.AnnotationRepositoryImpl
import com.jdluu.leafline.library.data.BookmarkRepository
import com.jdluu.leafline.library.data.BookmarkRepositoryImpl
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.library.data.LibraryRepositoryImpl
import com.jdluu.leafline.library.data.ReadingSessionRepository
import com.jdluu.leafline.library.data.ReadingSessionRepositoryImpl
import com.jdluu.leafline.library.backup.BackupRestoreRunner
import com.jdluu.leafline.library.backup.LibraryBackupManager
import com.jdluu.leafline.library.data.local.LeaflineDatabase
import com.jdluu.leafline.library.data.BookTextSettingsRepository
import com.jdluu.leafline.library.data.local.RoomBookDataSource
import com.jdluu.leafline.library.data.local.RoomBookTextSettingsRepository
import com.jdluu.leafline.library.cover.CoverLoader
import com.jdluu.leafline.library.cover.EpubCoverLoader
import com.jdluu.leafline.opds.OpdsClient
import com.jdluu.leafline.opds.OpdsCoverLoader
import com.jdluu.leafline.opds.OpdsFeedStore
import com.jdluu.leafline.reader.ReaderPreferencesStore
import com.jdluu.leafline.storage.KoreaderSyncConfigStorage
import com.jdluu.leafline.sync.KoreaderSyncApi
import com.jdluu.leafline.sync.KoreaderSyncClient
import com.jdluu.leafline.sync.KoreaderSyncConfigPersistence
import com.jdluu.leafline.sync.KoreaderSyncConfigStore
import com.jdluu.leafline.sync.SyncPushWatermarks
import com.jdluu.leafline.theme.AppearanceStore
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.library.LibraryImportRunner
import com.jdluu.leafline.library.LocalEpubDocumentScanner
import com.jdluu.leafline.library.SafEpubStager
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient

/**
 * Application-wide dependency graph, built eagerly at construction. Room
 * defers opening the database until the first query, so this stays cheap on
 * the main thread; dependencies are exposed as constructor-injected values
 * rather than fetched from a singleton service locator.
 */
class AppContainer(private val context: Context) {

    val database: LeaflineDatabase = LeaflineDatabase.build(context)

    val libraryRepository: LibraryRepository =
        LibraryRepositoryImpl(RoomBookDataSource(database), database.collectionDao())

    /**
     * Outlives every Activity and ViewModel. Work the reader expects to finish after
     * leaving a screen (imports, downloads) runs here, so a rotation or a closed tab
     * cannot cancel it halfway and leave a file without a library entry.
     */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val libraryImportReconciler: LibraryImportReconciler by lazy {
        LibraryImportReconciler(libraryRepository) { path -> deleteOrphanedBookFile(path) }
    }

    val libraryImportRunner: LibraryImportRunner by lazy {
        LibraryImportRunner(
            scope = CoroutineScope(applicationScope.coroutineContext + Dispatchers.IO),
            seedOccupied = {
                libraryRepository.getAllBooks().first()
                    .associate { it.filePath to it.fileHash }
                    .toMutableMap()
            },
            scanFolder = { folder ->
                LocalEpubDocumentScanner.scanTree(context.contentResolver, Uri.parse(folder)).map(Uri::toString)
            },
            stage = { document, occupied ->
                val uri = Uri.parse(document)
                SafEpubStager.stageAndImport(
                    filesDir = context.filesDir,
                    displayName = displayNameOf(uri) ?: "imported.epub",
                    openStream = { context.contentResolver.openInputStream(uri) },
                    importer = epubImporter,
                    occupied = occupied
                )
            },
            addToLibrary = { book ->
                val isNew = libraryRepository.getBookByFileHash(book.fileHash) == null
                libraryImportReconciler.addOrReconcile(book)
                isNew
            }
        )
    }

    private fun displayNameOf(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    /** Deletes a no-longer-referenced EPUB, but only from the app's own files directory. */
    fun deleteOrphanedBookFile(path: String) {
        val root = context.filesDir.canonicalFile.toPath()
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return
        if (file.toPath().startsWith(root) && file.toPath() != root && file.isFile) {
            runCatching { file.delete() }
        }
    }

    val bookmarkRepository: BookmarkRepository =
        BookmarkRepositoryImpl(database.bookmarkDao())

    val annotationRepository: AnnotationRepository =
        AnnotationRepositoryImpl(database.annotationDao())

    val readingSessionRepository: ReadingSessionRepository =
        ReadingSessionRepositoryImpl(database.readingSessionDao())

    val bookTextSettingsRepository: BookTextSettingsRepository =
        RoomBookTextSettingsRepository(database.bookTextSettingsDao())

    val coverLoader: CoverLoader by lazy { EpubCoverLoader(context) }

    /**
     * Shared OkHttp client so all network integrations reuse one connection pool
     * and dispatcher. Call sites needing custom timeouts derive via `.newBuilder()`.
     */
    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
            .also { OpdsCoverLoader.configureHttpClient(it) }
    }

    /**
     * Lazy like-for-like with the previous call-site construction: the OkHttp
     * client and cover directory are only created once sync or import is
     * actually used.
     */
    val epubImporter: EpubImporter by lazy { ReadiumEpubImporter(context) }

    val koreaderSyncApi: KoreaderSyncApi by lazy {
        KoreaderSyncClient(
            httpClient = httpClient.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
        )
    }

    /**
     * Restores saved KOReader sync settings into [KoreaderSyncConfigStore] when the
     * container is built, so sync and background sync work after a restart instead of
     * needing the server and password re-entered every launch.
     */
    val koreaderSyncConfigStore: KoreaderSyncConfigPersistence by lazy {
        KoreaderSyncConfigStorage(context).also { storage ->
            runCatching { KoreaderSyncConfigStore.config = storage.load() }
        }
    }

    /**
     * Loads saved KOReader and Hardcover settings into their in-memory stores. Both
     * stores are filled as a side effect of building their persistence, which used to
     * happen only when the Settings screen opened, so a cold start left background and
     * in-reader sync switched off. Safe to call repeatedly and from any thread; it reads
     * preferences and the Keystore, so keep it off the main thread.
     */
    fun restoreSyncConfig() {
        koreaderSyncConfigStore
        hardcoverConfigStore
    }

    /** Lets the background job tell Hardcover about a book finished without being opened. */
    fun noteFinishedInLibrary(stableId: String) {
        if (HardcoverConfigStore.config?.enabled != true) return
        SyncPushWatermarks.fromContext(context).markFinishedInLibrary(stableId, System.currentTimeMillis())
    }

    val backupManager: LibraryBackupManager by lazy {
        LibraryBackupManager(
            bookDao = database.bookDao(),
            collectionDao = database.collectionDao(),
            bookmarkDao = database.bookmarkDao(),
            annotationDao = database.annotationDao(),
            readingSessionDao = database.readingSessionDao(),
            inTransaction = { block -> database.withTransaction { block() } },
            appVersion = appVersionName(),
            hardcoverTracking = hardcoverTracking,
            appearanceStore = AppearanceStore.fromContext(context),
            libraryLayoutStore = LibraryLayoutStore.fromContext(context),
            librarySortStore = LibrarySortStore.fromContext(context),
            readerPreferencesStore = ReaderPreferencesStore.fromContext(context),
            opdsFeedStore = opdsFeedStore,
            bookTextSettingsDao = database.bookTextSettingsDao()
        )
    }

    /** Backup exports and restores, run past rotation and the settings screen. */
    val backupRunner: BackupRestoreRunner by lazy {
        BackupRestoreRunner(
            scope = CoroutineScope(applicationScope.coroutineContext + Dispatchers.IO),
            export = backupManager::exportBackup,
            restore = backupManager::importBackup
        )
    }

    val opdsFeedStore: OpdsFeedStore by lazy { OpdsFeedStore.fromContext(context) }

    val opdsClient: OpdsClient by lazy {
        // Report the real installed version so servers and support can tell builds apart.
        val opdsHttpClient = httpClient.newBuilder()
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
        OpdsClient(
            okHttpClient = opdsHttpClient,
            userAgent = "Leafline/${appVersionName()} (Android; OPDS Client)"
        )
    }

    /**
     * Hardcover sync. [hardcoverConfigStore] restores the saved token when the
     * container is built, so the integration keeps working across restarts without
     * the reader re-entering it. It stays inactive until they enable it.
     */
    val hardcoverApi: HardcoverApi by lazy {
        HardcoverClient(
            userAgent = "Leafline/${appVersionName()}",
            okHttpClient = httpClient
        )
    }

    private fun appVersionName(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "unknown"

    val hardcoverConfigStore: HardcoverConfigPersistence by lazy {
        HardcoverConfigStorage(context).also { storage ->
            runCatching {
                HardcoverConfigStore.config = storage.load()?.let { loaded ->
                    // Only a connected reader can have a leftover tracking mode, so
                    // nobody else opens that preference file.
                    val tracking = HardcoverTrackingStorage(context)
                    val migrated = if (tracking.legacyModeWasOff() && loaded.enabled) {
                        loaded.copy(enabled = false).also(storage::save)
                    } else {
                        loaded
                    }
                    tracking.clearLegacyMode()
                    migrated
                }
            }
        }
    }

    /** Blank when this build has no Hardcover OAuth app registered. */
    val hardcoverClientId: String
        get() = BuildConfig.HARDCOVER_CLIENT_ID

    /** Null when there is no client id: nothing can be authorized, so nothing is built. */
    val hardcoverOAuthClient: HardcoverOAuthClient? by lazy {
        val clientId = hardcoverClientId
        if (clientId.isBlank()) {
            null
        } else {
            HardcoverOAuthClient(
                clientId = clientId,
                userAgent = "Leafline/${appVersionName()}",
                okHttpClient = httpClient
            )
        }
    }

    val hardcoverTokenProvider: HardcoverTokenProvider by lazy {
        HardcoverTokenProvider(store = hardcoverConfigStore, oauth = hardcoverOAuthClient)
    }

    /**
     * Which books may be sent: the reader's per-book answers. Kept
     * separate from the connection so declining one book never disturbs the account.
     */
    val hardcoverTracking: HardcoverTrackingResolver by lazy {
        HardcoverTrackingResolver(HardcoverTrackingStorage(context))
    }

    val hardcoverOAuth: HardcoverOAuthCoordinator by lazy {
        HardcoverOAuthCoordinator(
            store = hardcoverConfigStore,
            oauth = hardcoverOAuthClient,
            api = hardcoverApi,
            clientId = hardcoverClientId
        )
    }

    val hardcoverSyncer: HardcoverSyncer by lazy {
        // Touch the storage first so a fresh process has the token before a push.
        hardcoverConfigStore
        HardcoverSyncer(
            api = hardcoverApi,
            config = { HardcoverConfigStore.config },
            accessToken = { hardcoverTokenProvider.accessToken() }
        )
    }

    val notesExporter: NotesExporter by lazy {
        NotesExporter(
            libraryRepository = libraryRepository,
            annotationRepository = annotationRepository
        )
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as LeaflineApplication).appContainer
