package com.jdluu.leafline.opds

import androidx.test.core.app.ApplicationProvider
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.data.Collection
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedResult
import com.jdluu.leafline.opds.model.OpdsFeedSource
import com.jdluu.leafline.opds.model.OpdsNavigationLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class OpdsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeLibraryRepository : LibraryRepository {
        private val booksFlow = MutableStateFlow<List<LibraryBook>>(emptyList())
        override fun getAllBooks(): Flow<List<LibraryBook>> = booksFlow.asStateFlow()
        fun setBooks(books: List<LibraryBook>) { booksFlow.value = books }

        override fun searchBooks(query: String): Flow<List<LibraryBook>> = booksFlow.asStateFlow()
        override fun getAllCollections(): Flow<List<Collection>> = flowOf(emptyList())
        override fun getRecentlyReadBooks(limit: Int): Flow<List<LibraryBook>> = flowOf(emptyList())
        override fun getCollectionsForBook(bookStableId: String): Flow<List<Collection>> = flowOf(emptyList())

        override suspend fun getBookByStableId(stableId: String): LibraryBook? = booksFlow.value.firstOrNull { it.stableId == stableId }
        override suspend fun getBookByFileHash(fileHash: String): LibraryBook? = booksFlow.value.firstOrNull { it.fileHash == fileHash }
        override suspend fun getBookByFilePath(filePath: String): LibraryBook? = booksFlow.value.firstOrNull { it.filePath == filePath }
        override suspend fun saveLastLocator(stableId: String, locatorJson: String?, readAtEpochMillis: Long?) {}
        override suspend fun setKoreaderHash(stableId: String, koreaderHash: String?) {}
        override suspend fun setCoverPath(stableId: String, coverPath: String?) {}
        override suspend fun addBook(book: LibraryBook): Long = 1L
        override suspend fun updateBook(book: LibraryBook) {}
        override suspend fun deleteBook(stableId: String) {}
        override suspend fun createCollection(name: String): Long = 1L
        override suspend fun deleteCollection(id: Long) {}
        override suspend fun renameCollection(id: Long, name: String) {}
        override suspend fun addBookToCollection(collectionId: Long, bookStableId: String) {}
        override suspend fun removeBookFromCollection(collectionId: Long, bookStableId: String) {}
        override suspend fun getBookIdsForCollection(collectionId: Long): List<String> = emptyList()
        override suspend fun setReadingStatus(stableId: String, status: ReadingStatus) {}
        override suspend fun setRating(stableId: String, rating: Int?) {}
    }

    private class FakeOpdsClient : OpdsClient() {
        var lastFetchedUrl: String? = null
        var lastSearchTemplate: String? = null
        var lastSearchQuery: String? = null
        var lastAuthHeader: String? = null
        var feedSearchTemplate: String? = "https://example.com/search?q={searchTerms}"

        override suspend fun fetchFeed(url: String, authHeader: String?): Result<OpdsFeedResult> {
            lastFetchedUrl = url
            lastAuthHeader = authHeader
            return Result.success(
                OpdsFeedResult(
                    title = "Feed for $url",
                    feedUrl = url,
                    books = listOf(
                        OpdsBook(
                            id = "book-1",
                            title = "Moby Dick",
                            author = "Herman Melville",
                            summary = "Call me Ishmael.",
                            downloadUrl = "https://example.com/moby.epub"
                        )
                    ),
                    navigationLinks = listOf(
                        OpdsNavigationLink(
                            title = "Adventure",
                            href = "https://example.com/adventure"
                        )
                    ),
                    searchTemplateUrl = feedSearchTemplate
                )
            )
        }

        override suspend fun searchFeed(searchTemplateUrl: String, query: String, authHeader: String?): Result<OpdsFeedResult> {
            lastSearchTemplate = searchTemplateUrl
            lastSearchQuery = query
            lastAuthHeader = authHeader
            return Result.success(
                OpdsFeedResult(
                    title = "Search Results for $query",
                    feedUrl = "https://example.com/search?q=$query",
                    books = listOf(
                        OpdsBook(
                            id = "search-result-1",
                            title = "Result: $query",
                            author = "Author",
                            downloadUrl = "https://example.com/result.epub"
                        )
                    )
                )
            )
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("leafline_opds_feeds", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_loadsRootFeedAndInitializesBreadcrumbs() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val saved = feedStore.addCustomFeed("Home Calibre", "https://calibre.test/opds")
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )

        testScheduler.advanceUntilIdle()

        assertEquals(saved.id, viewModel.selectedSource.value?.id)
        assertEquals(1, viewModel.breadcrumbs.value.size)
        assertEquals("Home Calibre", viewModel.breadcrumbs.value[0].title)

        val state = viewModel.uiState.value
        assertTrue("UI state should be success", state is OpdsUiState.Success)
        val successState = state as OpdsUiState.Success
        assertEquals(1, successState.feed.books.size)
        assertEquals("Moby Dick", successState.feed.books[0].title)
    }

    @Test
    fun navigateSubfeedAndBack_managesBreadcrumbsCorrectly() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Home Calibre", "https://calibre.test/opds")
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        // Navigate to subfeed
        viewModel.navigateSubfeed("Adventure", "https://example.com/adventure")
        testScheduler.advanceUntilIdle()

        assertEquals(2, viewModel.breadcrumbs.value.size)
        assertEquals("Adventure", viewModel.breadcrumbs.value.last().title)
        assertEquals("https://example.com/adventure", opdsClient.lastFetchedUrl)

        // Navigate back
        val handled = viewModel.navigateBack()
        testScheduler.advanceUntilIdle()

        assertTrue(handled)
        assertEquals(1, viewModel.breadcrumbs.value.size)
        assertEquals("Home Calibre", viewModel.breadcrumbs.value.last().title)
    }

    @Test
    fun search_usesDiscoveredSearchTemplate() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Home Calibre", "https://calibre.test/opds")
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        viewModel.search("whale")
        testScheduler.advanceUntilIdle()

        assertEquals("whale", opdsClient.lastSearchQuery)
        val state = viewModel.uiState.value as OpdsUiState.Success
        assertEquals("Result: whale", state.feed.books[0].title)
    }

    @Test
    fun search_afterSwitchingCatalogNeverGoesToThePreviousOne() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("First", "https://first.test/opds")
        val second = feedStore.addCustomFeed("Second", "https://second.test/opds")
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = OpdsDownloadManager(
                context = context,
                opdsClient = opdsClient,
                importer = com.jdluu.leafline.ReadiumEpubImporter(context),
                importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
                scope = this
            ),
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()
        assertTrue(viewModel.canSearch.value)

        // The second catalog offers no search, so its search button is hidden.
        opdsClient.feedSearchTemplate = null
        viewModel.selectSource(second)
        testScheduler.advanceUntilIdle()
        assertFalse(viewModel.canSearch.value)
        viewModel.search("whale")
        testScheduler.advanceUntilIdle()

        assertEquals(null, opdsClient.lastSearchQuery)
        assertEquals("https://second.test/opds", opdsClient.lastFetchedUrl)
    }

    @Test
    fun isBookInLibrary_detectsExistingBookTitle() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        repo.setBooks(
            listOf(
                LibraryBook(
                    stableId = "book-moby-10",
                    title = "Moby Dick",
                    authors = listOf("Herman Melville"),
                    filePath = "/path/moby.epub",
                    fileHash = "abc",
                    language = "en",
                    description = null,
                    publisher = null,
                    publishedAtEpochMillis = null,
                    addedAtEpochMillis = 1L,
                    pageCount = 400
                )
            )
        )

        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        val matchingBook = OpdsBook(id = "1", title = "Moby Dick")
        val otherBook = OpdsBook(id = "2", title = "War and Peace")

        assertTrue(viewModel.isBookInLibrary(matchingBook))
        assertFalse(viewModel.isBookInLibrary(otherBook))
    }

    @Test
    fun authenticatedFeed_propagatesAuthHeaderToFetchAndSearch() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        // Built-in feeds have no auth header
        assertEquals(null, opdsClient.lastAuthHeader)

        // Add custom feed with Basic Auth
        viewModel.addCustomFeed(
            title = "Secured Calibre",
            url = "https://calibre.local/opds",
            username = "myuser",
            password = "mypassword"
        )
        testScheduler.advanceUntilIdle()

        val expectedHeader = "Basic " + java.util.Base64.getEncoder().encodeToString("myuser:mypassword".toByteArray(Charsets.UTF_8))
        assertEquals(expectedHeader, viewModel.authHeaderFor("https://calibre.local/opds/covers/1.jpg"))
        assertEquals(null, viewModel.authHeaderFor("https://cdn.example.com/covers/1.jpg"))
        assertEquals(expectedHeader, opdsClient.lastAuthHeader)
        assertEquals("https://calibre.local/opds", opdsClient.lastFetchedUrl)

        // Search within authenticated feed
        viewModel.search("Isaac Asimov")
        testScheduler.advanceUntilIdle()

        assertEquals("Isaac Asimov", opdsClient.lastSearchQuery)
        // The fake's search template lives on example.com, another origin than the
        // catalog, so the catalog's credentials must not travel with the search.
        assertEquals(null, opdsClient.lastAuthHeader)
    }

    @Test
    fun addCustomFeed_withNoCatalogSelected_selectsTheSavedFeed() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        viewModel.addCustomFeed(
            title = "Standard Ebooks",
            url = "https://standardebooks.org/feeds/opds",
            username = "patron",
            password = "hunter2"
        )
        testScheduler.advanceUntilIdle()

        assertEquals("https://standardebooks.org/feeds/opds", viewModel.selectedSource.value?.url)
        assertEquals(1, viewModel.feedSources.value.count { !it.isBuiltIn })
        assertEquals("https://standardebooks.org/feeds/opds", opdsClient.lastFetchedUrl)
    }

    @Test
    fun addFormSubmit_leavesStoredCredentialsInPlace() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )
        val seeded = feedStore.addCustomFeed(
            title = "Calibre",
            url = "https://calibre.test/opds",
            username = "patron",
            password = "hunter2"
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        // The add form re-submits the same URL with blank credential fields, which is how
        // #260's carry-forward is reached in practice. Nothing on that path may clear the
        // stored account; removal is the explicit action only.
        viewModel.addCustomFeed("Calibre", "https://calibre.test/opds", null, null)
        testScheduler.advanceUntilIdle()

        val stored = OpdsFeedStore.fromContext(context, TestSecretCipher())
            .loadFeeds().single { it.id == seeded.id }
        assertTrue("add path must not strip the stored account", stored.hasAuth)
        assertEquals("patron", stored.username)
        assertEquals("hunter2", stored.password)
    }

    @Test
    fun clearCredentialsAction_removesTheAccountAndKeepsTheRow() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )
        val seeded = feedStore.addCustomFeed(
            title = "Calibre",
            url = "https://calibre.test/opds",
            username = "patron",
            password = "hunter2"
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        viewModel.clearCredentials(seeded.id)
        testScheduler.advanceUntilIdle()

        val reloaded = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val stored = reloaded.loadFeeds().single { it.id == seeded.id }
        assertFalse(stored.hasAuth)
        assertEquals(null, stored.username)
        assertEquals(null, stored.password)
        assertEquals(1, reloaded.loadFeeds().count { !it.isBuiltIn })
    }

    @Test
    fun noSavedCatalogs_showsTheEmptyStateAndFetchesNothing() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        assertEquals(null, viewModel.selectedSource.value)
        assertEquals(OpdsUiState.NoCatalogs, viewModel.uiState.value)
        assertTrue("no catalog means no request", viewModel.breadcrumbs.value.isEmpty())
        assertEquals(null, opdsClient.lastFetchedUrl)
    }

    @Test
    fun aSelectedIdFromARemovedCatalog_landsOnTheEmptyStateAndDropsTheKey() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        // Exactly the state an install from the previous version carries: a remembered
        // catalog id with no catalog behind it.
        feedStore.saveSelectedFeedId("project_gutenberg")
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        assertEquals(null, viewModel.selectedSource.value)
        assertEquals(OpdsUiState.NoCatalogs, viewModel.uiState.value)
        assertEquals(null, opdsClient.lastFetchedUrl)
        assertEquals("the dead id must not be remembered", null, feedStore.loadSelectedFeedId())
    }

    @Test
    fun deletingTheLastCatalog_returnsToTheEmptyState() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val saved = feedStore.addCustomFeed("Calibre", "https://calibre.test/opds")
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )

        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()
        assertEquals(saved.id, viewModel.selectedSource.value?.id)

        viewModel.deleteCustomFeed(saved.id)
        testScheduler.advanceUntilIdle()

        assertEquals(null, viewModel.selectedSource.value)
        assertEquals(OpdsUiState.NoCatalogs, viewModel.uiState.value)
        assertTrue(viewModel.feedSources.value.isEmpty())
        assertEquals(null, feedStore.loadSelectedFeedId())
    }

    @Test
    fun rapidNavigation_cancelsPreviousInFlightFeedRequest() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Home Calibre", "https://calibre.test/opds")
        val cancelledUrls = mutableListOf<String>()
        val slowClient = object : OpdsClient() {
            override suspend fun fetchFeed(url: String, authHeader: String?): Result<OpdsFeedResult> {
                return try {
                    if (url.endsWith("/first")) {
                        kotlinx.coroutines.delay(1_000L)
                    } else {
                        kotlinx.coroutines.delay(50L)
                    }
                    Result.success(
                        OpdsFeedResult(
                            title = "Feed $url",
                            feedUrl = url,
                            books = emptyList(),
                            navigationLinks = emptyList()
                        )
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    cancelledUrls += url
                    throw e
                }
            }
        }
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = slowClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )
        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = slowClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        viewModel.navigateSubfeed("Slow First", "https://calibre.test/first")
        testScheduler.advanceTimeBy(20L)
        viewModel.navigateSubfeed("Fast Second", "https://calibre.test/second")
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("https://calibre.test/first"), cancelledUrls)
        val success = viewModel.uiState.value as OpdsUiState.Success
        assertEquals("Feed https://calibre.test/second", success.feed.title)
    }

    @Test
    fun loadNextPage_appendsDeduplicatedBooks_andGuardsConcurrentRequests() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Paged Calibre", "https://calibre.test/page1")
        var page2FetchCount = 0
        val pagedClient = object : OpdsClient() {
            override suspend fun fetchFeed(url: String, authHeader: String?): Result<OpdsFeedResult> {
                return when (url) {
                    "https://calibre.test/page1" -> Result.success(
                        OpdsFeedResult(
                            title = "Page 1",
                            feedUrl = url,
                            books = listOf(
                                OpdsBook(id = "b1", title = "Book One"),
                                OpdsBook(id = "b2", title = "Book Two")
                            ),
                            nextPageUrl = "https://calibre.test/page2"
                        )
                    )
                    "https://calibre.test/page2" -> {
                        page2FetchCount++
                        kotlinx.coroutines.delay(100L)
                        Result.success(
                            OpdsFeedResult(
                                title = "Page 2",
                                feedUrl = url,
                                books = listOf(
                                    OpdsBook(id = "b2", title = "Book Two Duplicate"),
                                    OpdsBook(id = "b3", title = "Book Three")
                                ),
                                nextPageUrl = null
                            )
                        )
                    }
                    else -> Result.failure(IllegalArgumentException("Unexpected url $url"))
                }
            }
        }
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = pagedClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )
        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = pagedClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        // Trigger two rapid loadNextPage calls; only the first should execute
        viewModel.loadNextPage()
        assertTrue(viewModel.isLoadingNextPage.value)
        viewModel.loadNextPage()
        testScheduler.advanceUntilIdle()

        assertFalse(viewModel.isLoadingNextPage.value)
        assertEquals(1, page2FetchCount)
        val success = viewModel.uiState.value as OpdsUiState.Success
        assertEquals(listOf("b1", "b2", "b3"), success.feed.books.map { it.id })
        assertEquals(null, success.feed.nextPageUrl)
    }

    @Test
    fun loadNextPage_appendsShelvesFromCatalogsThatPageThroughShelves() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Shelf catalog", "https://shelves.test/page1")
        val start = OpdsNavigationLink(title = "Start Page", href = "https://shelves.test/start")
        val pagedClient = object : OpdsClient() {
            override suspend fun fetchFeed(url: String, authHeader: String?): Result<OpdsFeedResult> {
                return when (url) {
                    "https://shelves.test/page1" -> Result.success(
                        OpdsFeedResult(
                            title = "Popular",
                            feedUrl = url,
                            navigationLinks = listOf(
                                OpdsNavigationLink(title = "Pride and Prejudice", href = "https://shelves.test/1342"),
                                start
                            ),
                            nextPageUrl = "https://shelves.test/page2"
                        )
                    )
                    "https://shelves.test/page2" -> Result.success(
                        OpdsFeedResult(
                            title = "Popular",
                            feedUrl = url,
                            navigationLinks = listOf(
                                OpdsNavigationLink(title = "Moby Dick", href = "https://shelves.test/2701"),
                                start
                            ),
                            nextPageUrl = null
                        )
                    )
                    else -> Result.failure(IllegalArgumentException("Unexpected url $url"))
                }
            }
        }
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = pagedClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )
        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = pagedClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        viewModel.loadNextPage()
        testScheduler.advanceUntilIdle()

        val success = viewModel.uiState.value as OpdsUiState.Success
        assertEquals(
            listOf("Pride and Prejudice", "Start Page", "Moby Dick"),
            success.feed.navigationLinks.map { it.title }
        )
        assertEquals(null, success.feed.nextPageUrl)
    }

    @Test
    fun loadNextPage_failurePreservesLoadedBooks_andRetrySucceeds() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Paged Calibre", "https://calibre.test/page1")
        var failNext = true
        val flakyClient = object : OpdsClient() {
            override suspend fun fetchFeed(url: String, authHeader: String?): Result<OpdsFeedResult> {
                return when (url) {
                    "https://calibre.test/page1" -> Result.success(
                        OpdsFeedResult(
                            title = "Page 1",
                            feedUrl = url,
                            books = listOf(OpdsBook(id = "b1", title = "Book One")),
                            nextPageUrl = "https://calibre.test/page2"
                        )
                    )
                    "https://calibre.test/page2" -> if (failNext) {
                        Result.failure(RuntimeException("Timeout"))
                    } else {
                        Result.success(
                            OpdsFeedResult(
                                title = "Page 2",
                                feedUrl = url,
                                books = listOf(OpdsBook(id = "b2", title = "Book Two")),
                                nextPageUrl = null
                            )
                        )
                    }
                    else -> Result.failure(IllegalArgumentException("Unexpected url $url"))
                }
            }
        }
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = flakyClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )
        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = flakyClient,
            downloadManager = downloadManager,
            libraryRepository = repo
        )
        testScheduler.advanceUntilIdle()

        viewModel.loadNextPage()
        testScheduler.advanceUntilIdle()

        // A library's own text is never shown; the screen falls back to its sentence.
        assertEquals(LoadMoreError(null), viewModel.paginationError.value)
        assertEquals(1, (viewModel.uiState.value as OpdsUiState.Success).feed.books.size)

        failNext = false
        viewModel.loadNextPage()
        testScheduler.advanceUntilIdle()

        assertEquals(null, viewModel.paginationError.value)
        assertEquals(listOf("b1", "b2"), (viewModel.uiState.value as OpdsUiState.Success).feed.books.map { it.id })
    }

    @Test
    fun searchHistory_recordsSubmittedQueriesAndSupportsRemoveAndClear() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val historyPrefs = context.getSharedPreferences("opds_history_vm_test", android.content.Context.MODE_PRIVATE)
        historyPrefs.edit().clear().commit()
        val historyStore = com.jdluu.leafline.reader.search.SearchHistoryStore(historyPrefs)

        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Home Calibre", "https://calibre.test/opds")
        val opdsClient = FakeOpdsClient()
        val repo = FakeLibraryRepository()
        val downloadManager = OpdsDownloadManager(
            context = context,
            opdsClient = opdsClient,
            importer = com.jdluu.leafline.ReadiumEpubImporter(context),
            importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
            scope = this
        )
        val viewModel = OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = repo,
            searchHistoryStore = historyStore
        )
        testScheduler.advanceUntilIdle()

        // Typing partial query should not pollute search history until submitted
        viewModel.search("wh")
        testScheduler.advanceUntilIdle()
        assertTrue(viewModel.searchHistory.value.isEmpty())

        viewModel.search("whale")
        viewModel.recordSearchQuery()
        assertEquals(listOf("whale"), viewModel.searchHistory.value)

        viewModel.submitSearch("dickens")
        testScheduler.advanceUntilIdle()
        assertEquals("dickens", opdsClient.lastSearchQuery)
        assertEquals(listOf("dickens", "whale"), viewModel.searchHistory.value)

        viewModel.removeSearchHistory("whale")
        assertEquals(listOf("dickens"), viewModel.searchHistory.value)

        viewModel.clearSearchHistory()
        assertTrue(viewModel.searchHistory.value.isEmpty())
    }

    private fun pagedViewModel(scope: kotlinx.coroutines.CoroutineScope, pages: Map<String, OpdsFeedResult>, fetched: MutableList<String>): OpdsViewModel {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val feedStore = OpdsFeedStore.fromContext(context, TestSecretCipher())
        feedStore.addCustomFeed("Grimmory", "https://grim.test/page1")
        val client = object : OpdsClient() {
            override suspend fun fetchFeed(url: String, authHeader: String?): Result<OpdsFeedResult> {
                fetched += url
                return pages[url]?.let { Result.success(it) } ?: Result.failure(IllegalArgumentException("Unexpected url $url"))
            }
        }
        val repo = FakeLibraryRepository()
        return OpdsViewModel(
            feedStore = feedStore,
            opdsClient = client,
            downloadManager = OpdsDownloadManager(
                context = context,
                opdsClient = client,
                importer = com.jdluu.leafline.ReadiumEpubImporter(context),
                importReconciler = com.jdluu.leafline.library.LibraryImportReconciler(repo) {},
                scope = scope
            ),
            libraryRepository = repo
        )
    }

    private fun page(n: Int, ids: List<String>, next: String?) = OpdsFeedResult(
        title = "Page $n",
        feedUrl = "https://grim.test/page$n",
        books = ids.map { OpdsBook(id = it, title = "Book $it") },
        nextPageUrl = next,
        totalBooks = 5
    )

    @Test
    fun loadAll_pagesThroughTheWholeShelf() = runTest(testDispatcher) {
        val fetched = mutableListOf<String>()
        val viewModel = pagedViewModel(
            this,
            mapOf(
                "https://grim.test/page1" to page(1, listOf("a", "b"), "https://grim.test/page2"),
                "https://grim.test/page2" to page(2, listOf("c", "d"), "https://grim.test/page3"),
                "https://grim.test/page3" to page(3, listOf("e"), null)
            ),
            fetched
        )
        testScheduler.advanceUntilIdle()

        viewModel.loadAll()
        assertTrue(viewModel.isLoadingAll.value)
        testScheduler.advanceUntilIdle()

        val feed = (viewModel.uiState.value as OpdsUiState.Success).feed
        assertEquals(listOf("a", "b", "c", "d", "e"), feed.books.map { it.id })
        assertEquals(null, feed.nextPageUrl)
        assertEquals(null, feed.unshownTotal)
        assertFalse(viewModel.isLoadingAll.value)
        assertFalse(viewModel.isLoadingNextPage.value)
    }

    @Test
    fun loadAll_stopsAtAPageThatAddsNoBooks() = runTest(testDispatcher) {
        val fetched = mutableListOf<String>()
        val pages = mutableMapOf("https://grim.test/page1" to page(1, listOf("a"), "https://grim.test/page2"))
        // Every later page repeats "a" and points somewhere new, forever.
        (2..50).forEach { n -> pages["https://grim.test/page$n"] = page(n, listOf("a"), "https://grim.test/page${n + 1}") }
        val viewModel = pagedViewModel(this, pages, fetched)
        testScheduler.advanceUntilIdle()

        viewModel.loadAll()
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("https://grim.test/page1", "https://grim.test/page2"), fetched)
        assertFalse(viewModel.isLoadingAll.value)
    }

    @Test
    fun aNewShelfStartsInCatalogOrderWithNoFilters() = runTest(testDispatcher) {
        val fetched = mutableListOf<String>()
        val viewModel = pagedViewModel(
            this,
            mapOf(
                "https://grim.test/page1" to page(1, listOf("a", "b"), null),
                "https://grim.test/series" to page(9, listOf("c"), null)
            ),
            fetched
        )
        testScheduler.advanceUntilIdle()

        viewModel.setSort(OpdsBookSort.SERIES)
        viewModel.filterByAuthor("Someone")
        viewModel.filterBySeries("Something")
        assertEquals(OpdsBookArrangement(OpdsBookSort.SERIES, "Someone", "Something"), viewModel.arrangement.value)

        viewModel.navigateSubfeed("Series", "https://grim.test/series")
        testScheduler.advanceUntilIdle()

        assertEquals(OpdsBookArrangement(), viewModel.arrangement.value)
    }
}
