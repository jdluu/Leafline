package com.jdluu.leafline.di

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.LeaflineApplication
import com.jdluu.leafline.ReadiumEpubImporter
import com.jdluu.leafline.export.NotesExporter
import com.jdluu.leafline.export.ReadingListExporter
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
import com.jdluu.leafline.library.backup.LastBackupStore
import com.jdluu.leafline.library.backup.LibraryBackupManager
import com.jdluu.leafline.library.data.local.LeaflineDatabase
import com.jdluu.leafline.library.data.BookTextSettingsRepository
import com.jdluu.leafline.library.data.local.RoomBookDataSource
import com.jdluu.leafline.library.data.local.RoomBookTextSettingsRepository
import com.jdluu.leafline.library.cover.CoverLoader
import com.jdluu.leafline.library.cover.EpubCoverLoader
import com.jdluu.leafline.opds.CatalogDownloadWorker
import com.jdluu.leafline.opds.DownloadSettings
import com.jdluu.leafline.opds.OpdsBookDownloader
import com.jdluu.leafline.opds.OpdsClient
import com.jdluu.leafline.opds.OpdsCoverLoader
import com.jdluu.leafline.opds.OpdsDownloadQueue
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

class AppContainer(private val context: Context) {

    val database: LeaflineDatabase = LeaflineDatabase.build(context)

    val libraryRepository: LibraryRepository =
        LibraryRepositoryImpl(RoomBookDataSource(database), database.collectionDao())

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

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
            .also { OpdsCoverLoader.configureHttpClient(it) }
    }

    val epubImporter: EpubImporter by lazy { ReadiumEpubImporter(context) }

    val koreaderSyncApi: KoreaderSyncApi by lazy {
        KoreaderSyncClient(
            httpClient = httpClient.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
        )
    }

    val koreaderSyncConfigStore: KoreaderSyncConfigPersistence by lazy {
        KoreaderSyncConfigStorage(context).also { storage ->
            runCatching { KoreaderSyncConfigStore.config = storage.load() }
        }
    }

    fun restoreSyncConfig() {
        koreaderSyncConfigStore
        hardcoverConfigStore
    }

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

    val backupRunner: BackupRestoreRunner by lazy {
        val lastBackupStore = LastBackupStore.fromContext(context)
        BackupRestoreRunner(
            scope = CoroutineScope(applicationScope.coroutineContext + Dispatchers.IO),
            export = backupManager::exportBackup,
            restore = backupManager::importBackup,
            lastBackupAt = lastBackupStore.load(),
            saveLastBackupAt = lastBackupStore::save
        )
    }

    val opdsFeedStore: OpdsFeedStore by lazy { OpdsFeedStore.fromContext(context) }

    val opdsClient: OpdsClient by lazy {
        val opdsHttpClient = httpClient.newBuilder()
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
        OpdsClient(
            okHttpClient = opdsHttpClient,
            userAgent = "Leafline/${appVersionName()} (Android; OPDS Client)"
        )
    }

    val downloadSettings: DownloadSettings by lazy { DownloadSettings.fromContext(context) }

    val downloadQueue: OpdsDownloadQueue by lazy {
        OpdsDownloadQueue(
            dao = database.catalogDownloadDao(),
            downloader = OpdsBookDownloader(
                context = context,
                opdsClient = opdsClient,
                importer = epubImporter,
                importReconciler = libraryImportReconciler
            ),
            scope = applicationScope,
            catalog = { id -> opdsFeedStore.loadFeeds().firstOrNull { it.id == id } },
            isOnline = ::isOnline,
            startWork = { CatalogDownloadWorker.start(context, downloadSettings.wifiOnly.value) }
        )
    }

    private fun isOnline(): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        return connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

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

    val hardcoverClientId: String
        get() = BuildConfig.HARDCOVER_CLIENT_ID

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
        hardcoverConfigStore
        HardcoverSyncer(
            api = hardcoverApi,
            config = { HardcoverConfigStore.config },
            accessToken = { hardcoverTokenProvider.accessToken() }
        )
    }

    val readingListExporter: ReadingListExporter by lazy {
        ReadingListExporter(
            libraryRepository = libraryRepository,
            sessionRepository = readingSessionRepository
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
