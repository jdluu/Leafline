package com.jdluu.leafline.opds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.opds.model.BreadcrumbItem
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedResult
import com.jdluu.leafline.opds.model.OpdsFeedSource
import com.jdluu.leafline.reader.search.SearchHistoryStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface OpdsUiState {
    /** No catalog is saved. Browsing has not started, and nothing has failed. */
    data object NoCatalogs : OpdsUiState
    data class Loading(val searching: Boolean = false) : OpdsUiState
    data class Success(val feed: OpdsFeedResult) : OpdsUiState
    /** [message] is the catalog's or the network's own explanation, when it gave one. */
    data class Error(val message: String?, val searching: Boolean = false) : OpdsUiState
}

/** Loading the next page failed; [message] is the network's explanation, when it gave one. */
data class LoadMoreError(val message: String?)

class OpdsViewModel(
    private val feedStore: OpdsFeedStore,
    private val opdsClient: OpdsClient,
    private val downloadManager: OpdsDownloadManager,
    private val libraryRepository: LibraryRepository,
    private val searchHistoryStore: SearchHistoryStore? = null
) : ViewModel() {

    private val _feedSources = MutableStateFlow<List<OpdsFeedSource>>(feedStore.loadFeeds())
    val feedSources: StateFlow<List<OpdsFeedSource>> = _feedSources.asStateFlow()

    private val _selectedSource = MutableStateFlow(resolveSelectedSource())
    val selectedSource: StateFlow<OpdsFeedSource?> = _selectedSource.asStateFlow()

    /**
     * Restores the remembered catalog, or the first saved one. A remembered id that no
     * longer resolves (the row was deleted, or it named a catalog this version no longer
     * ships) is dropped rather than carried forever.
     */
    private fun resolveSelectedSource(): OpdsFeedSource? {
        val savedId = feedStore.loadSelectedFeedId() ?: return _feedSources.value.firstOrNull()
        val saved = _feedSources.value.firstOrNull { it.id == savedId }
        if (saved == null) feedStore.clearSelectedFeedId()
        return saved ?: _feedSources.value.firstOrNull()
    }

    private val _breadcrumbs = MutableStateFlow<List<BreadcrumbItem>>(emptyList())
    val breadcrumbs: StateFlow<List<BreadcrumbItem>> = _breadcrumbs.asStateFlow()

    private val _uiState = MutableStateFlow<OpdsUiState>(OpdsUiState.Loading())
    val uiState: StateFlow<OpdsUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchHistory: StateFlow<List<String>> =
        searchHistoryStore?.history ?: MutableStateFlow<List<String>>(emptyList()).asStateFlow()

    private val _isLoadingNextPage = MutableStateFlow(false)
    val isLoadingNextPage: StateFlow<Boolean> = _isLoadingNextPage.asStateFlow()

    private val _paginationError = MutableStateFlow<LoadMoreError?>(null)
    val paginationError: StateFlow<LoadMoreError?> = _paginationError.asStateFlow()

    private val _arrangement = MutableStateFlow(OpdsBookArrangement())
    /** The sort and filters on the shelf on screen. A new shelf starts in catalog order. */
    val arrangement: StateFlow<OpdsBookArrangement> = _arrangement.asStateFlow()

    private val _isLoadingAll = MutableStateFlow(false)
    /** True while [loadAll] pages through the rest of the shelf. */
    val isLoadingAll: StateFlow<Boolean> = _isLoadingAll.asStateFlow()

    private val activeSearchTemplate = MutableStateFlow<String?>(null)

    /**
     * Whether the catalog on screen can be searched. A catalog without a search link has
     * nothing to send a query to, so the search button stays hidden rather than reloading
     * the same page on every keystroke.
     */
    val canSearch: StateFlow<Boolean> = activeSearchTemplate
        .map { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private var feedLoadJob: Job? = null
    private var nextPageJob: Job? = null

    val downloadStatuses: StateFlow<Map<String, DownloadStatus>> = downloadManager.downloadStatuses

    val libraryBooks: StateFlow<List<LibraryBook>> = libraryRepository.getAllBooks()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        val source = _selectedSource.value
        if (source == null) {
            _uiState.value = OpdsUiState.NoCatalogs
        } else {
            loadRootFeed(source)
        }
    }

    fun selectSource(source: OpdsFeedSource) {
        if (_selectedSource.value?.id == source.id && _breadcrumbs.value.size <= 1) return
        _selectedSource.value = source
        feedStore.saveSelectedFeedId(source.id)
        _searchQuery.value = ""
        loadRootFeed(source)
    }

    private fun loadRootFeed(source: OpdsFeedSource) {
        // Another catalog's template would send this catalog's searches to that server.
        activeSearchTemplate.value = null
        _breadcrumbs.value = listOf(BreadcrumbItem(title = source.title, url = source.url))
        loadFeedUrl(source.url)
    }

    fun navigateSubfeed(title: String, url: String) {
        val current = _breadcrumbs.value
        _breadcrumbs.value = current + BreadcrumbItem(title = title, url = url)
        _searchQuery.value = ""
        loadFeedUrl(url)
    }

    fun navigateBack(): Boolean {
        val current = _breadcrumbs.value
        if (current.size <= 1) return false
        val updated = current.dropLast(1)
        _breadcrumbs.value = updated
        _searchQuery.value = ""
        val targetUrl = updated.last().url
        loadFeedUrl(targetUrl)
        return true
    }

    fun navigateToBreadcrumb(index: Int) {
        val current = _breadcrumbs.value
        if (index < 0 || index >= current.size || index == current.lastIndex) return
        val updated = current.take(index + 1)
        _breadcrumbs.value = updated
        _searchQuery.value = ""
        val targetUrl = updated.last().url
        loadFeedUrl(targetUrl)
    }

    /**
     * The selected catalog's credentials for [url], or null when [url] is on another
     * origin. Never attach the raw header to a request; see [OpdsAuthScope].
     */
    fun authHeaderFor(url: String?): String? {
        val source = _selectedSource.value ?: return null
        return OpdsAuthScope.headerFor(url, source.url, source.authHeader())
    }

    fun search(query: String) {
        _searchQuery.value = query
        val template = activeSearchTemplate.value
        if (template == null || query.isBlank()) {
            refresh()
            return
        }

        cancelNextPageLoad()
        _arrangement.value = OpdsBookArrangement()
        feedLoadJob?.cancel()
        feedLoadJob = viewModelScope.launch {
            _uiState.value = OpdsUiState.Loading(searching = true)
            val result = opdsClient.searchFeed(template, query.trim(), authHeaderFor(template))
            result.fold(
                onSuccess = { feed ->
                    _uiState.value = OpdsUiState.Success(feed)
                },
                onFailure = { error ->
                    _uiState.value = OpdsUiState.Error(opdsSearchFailureMessage(error), searching = true)
                }
            )
        }
    }

    /** Records a submitted query in recent search history without triggering duplicate typing entries. */
    fun recordSearchQuery(query: String = _searchQuery.value) {
        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            searchHistoryStore?.recordQuery(trimmed)
        }
    }

    /** Records [query] in recent searches and runs the catalog search. */
    fun submitSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            clearSearch()
            return
        }
        searchHistoryStore?.recordQuery(trimmed)
        search(trimmed)
    }

    fun removeSearchHistory(query: String) {
        searchHistoryStore?.removeQuery(query)
    }

    fun clearSearchHistory() {
        searchHistoryStore?.clear()
    }

    fun clearSearch() {
        if (_searchQuery.value.isNotEmpty()) {
            _searchQuery.value = ""
            refresh()
        }
    }

    fun refresh() {
        // With no catalog there is no address to retry; say that rather than fetch "".
        val currentUrl = _breadcrumbs.value.lastOrNull()?.url ?: _selectedSource.value?.url
        if (currentUrl == null) {
            _uiState.value = OpdsUiState.NoCatalogs
            return
        }
        loadFeedUrl(currentUrl)
    }

    fun setSort(sort: OpdsBookSort) {
        _arrangement.value = _arrangement.value.copy(sort = sort)
    }

    /** Shows only [author]'s books, or every author's when null. */
    fun filterByAuthor(author: String?) {
        _arrangement.value = _arrangement.value.copy(author = author)
    }

    /** Shows only the books in [series], or all when null. */
    fun filterBySeries(series: String?) {
        _arrangement.value = _arrangement.value.copy(series = series)
    }

    fun loadNextPage() {
        if (_isLoadingNextPage.value) return
        if ((_uiState.value as? OpdsUiState.Success)?.feed?.nextPageUrl.isNullOrBlank()) return

        _isLoadingNextPage.value = true
        _paginationError.value = null
        nextPageJob = viewModelScope.launch {
            try {
                fetchNextPage()
            } finally {
                _isLoadingNextPage.value = false
            }
        }
    }

    /**
     * Pages through the rest of the shelf so sorting and filtering cover all of it. Stops at
     * [LOAD_ALL_LIMIT] books, at a page with no new books, on a failure (kept for Retry),
     * or when the shelf changes.
     */
    fun loadAll() {
        if (_isLoadingNextPage.value) return
        if ((_uiState.value as? OpdsUiState.Success)?.feed?.nextPageUrl.isNullOrBlank()) return

        _isLoadingNextPage.value = true
        _isLoadingAll.value = true
        _paginationError.value = null
        nextPageJob = viewModelScope.launch {
            try {
                while (true) {
                    val feed = (_uiState.value as? OpdsUiState.Success)?.feed ?: break
                    if (feed.nextPageUrl.isNullOrBlank() || feed.books.size >= LOAD_ALL_LIMIT) break
                    if (!fetchNextPage()) break
                    // A page that adds no books would otherwise keep this going forever.
                    val after = (_uiState.value as? OpdsUiState.Success)?.feed ?: break
                    if (after.books.size == feed.books.size) break
                }
            } finally {
                _isLoadingNextPage.value = false
                _isLoadingAll.value = false
            }
        }
    }

    /** Appends the next page to the shelf on screen; false when there was none or it failed. */
    private suspend fun fetchNextPage(): Boolean {
        val currentSuccess = _uiState.value as? OpdsUiState.Success ?: return false
        val nextUrl = currentSuccess.feed.nextPageUrl?.takeIf { it.isNotBlank() } ?: return false
        var appended = false
        val result = opdsClient.fetchFeed(nextUrl, authHeaderFor(nextUrl))
        result.fold(
            onSuccess = { nextFeed ->
                val latest = _uiState.value as? OpdsUiState.Success ?: return@fold
                val existingIds = latest.feed.books.map { it.id }.toSet()
                val uniqueNewBooks = nextFeed.books.filter { it.id !in existingIds }
                // Some catalogs page through shelves instead of books (Gutenberg lists
                // each popular title as its own shelf), so later pages add shelves too.
                val existingHrefs = latest.feed.navigationLinks.map { it.href }.toSet()
                val uniqueNewLinks = nextFeed.navigationLinks
                    .filter { it.href !in existingHrefs }
                    .distinctBy { it.href }
                val updatedNextUrl = nextFeed.nextPageUrl
                    ?.takeIf { it.isNotBlank() && it != nextUrl }
                _uiState.value = OpdsUiState.Success(
                    latest.feed.copy(
                        books = latest.feed.books + uniqueNewBooks,
                        navigationLinks = latest.feed.navigationLinks + uniqueNewLinks,
                        nextPageUrl = updatedNextUrl
                    )
                )
                appended = true
            },
            onFailure = { error ->
                _paginationError.value = LoadMoreError(opdsFailureMessage(error))
            }
        )
        return appended
    }

    private fun cancelNextPageLoad() {
        nextPageJob?.cancel()
        nextPageJob = null
        _isLoadingNextPage.value = false
        _isLoadingAll.value = false
        _paginationError.value = null
    }

    private fun loadFeedUrl(url: String) {
        cancelNextPageLoad()
        _arrangement.value = OpdsBookArrangement()
        feedLoadJob?.cancel()
        feedLoadJob = viewModelScope.launch {
            _uiState.value = OpdsUiState.Loading()
            val result = opdsClient.fetchFeed(url, authHeaderFor(url))
            result.fold(
                onSuccess = { feed ->
                    if (!feed.searchTemplateUrl.isNullOrBlank()) {
                        activeSearchTemplate.value = feed.searchTemplateUrl
                    }
                    _uiState.value = OpdsUiState.Success(feed)
                },
                onFailure = { error ->
                    _uiState.value = OpdsUiState.Error(opdsFailureMessage(error))
                }
            )
        }
    }

    fun downloadBook(
        book: OpdsBook,
        onSuccess: (LibraryBook) -> Unit = {},
        onError: (DownloadStatus.Error) -> Unit = {}
    ) {
        downloadManager.downloadAndImport(
            book = book,
            authHeader = authHeaderFor(book.downloadUrl),
            coverAuthHeader = authHeaderFor(book.coverUrl),
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun addCustomFeed(
        title: String,
        url: String,
        username: String? = null,
        password: String? = null,
        authToken: String? = null
    ) {
        val newSource = feedStore.addCustomFeed(title, url, username, password, authToken)
        _feedSources.value = feedStore.loadFeeds()
        selectSource(newSource)
    }

    /** Saves changes to catalog [id]; the open catalog reloads from its new address. */
    fun updateCustomFeed(
        id: String,
        title: String,
        url: String,
        username: String? = null,
        password: String? = null,
        authToken: String? = null
    ) {
        feedStore.updateCustomFeed(id, title, url, username, password, authToken) ?: return
        _feedSources.value = feedStore.loadFeeds()
        val refreshed = _feedSources.value.firstOrNull { it.id == id } ?: return
        if (_selectedSource.value?.id != id) return
        // Back to the catalog's root: the old pages and search belong to the old address.
        cancelNextPageLoad()
        _selectedSource.value = refreshed
        _searchQuery.value = ""
        loadRootFeed(refreshed)
    }

    fun clearCredentials(id: String) {
        if (!feedStore.clearCredentials(id)) return
        _feedSources.value = feedStore.loadFeeds()
        val refreshed = _feedSources.value.firstOrNull { it.id == id } ?: return
        if (_selectedSource.value?.id == id) {
            _selectedSource.value = refreshed
            refresh()
        }
    }

    fun deleteCustomFeed(id: String) {
        val wasSelected = _selectedSource.value?.id == id
        feedStore.removeCustomFeed(id)
        _feedSources.value = feedStore.loadFeeds()
        if (!wasSelected) return

        val next = _feedSources.value.firstOrNull()
        if (next != null) {
            selectSource(next)
            return
        }
        // The last catalog is gone, so the screen goes back to the empty state instead of
        // holding a source that no longer exists.
        cancelNextPageLoad()
        _selectedSource.value = null
        _breadcrumbs.value = emptyList()
        _searchQuery.value = ""
        feedStore.clearSelectedFeedId()
        _uiState.value = OpdsUiState.NoCatalogs
    }

    fun isBookInLibrary(book: OpdsBook): Boolean = OpdsLibraryMatch.isInLibrary(book, libraryBooks.value)

    /** The library book "Open in reader" opens: the same one [isBookInLibrary] found. */
    fun libraryCopyOf(book: OpdsBook): LibraryBook? = OpdsLibraryMatch.find(book, libraryBooks.value)

    fun reloadFeeds() {
        _feedSources.value = feedStore.loadFeeds()
        if (_selectedSource.value == null) {
            val first = _feedSources.value.firstOrNull()
            if (first != null) {
                selectSource(first)
            }
        }
    }
}

/** The most books "Load all" gathers from one shelf: 40 pages of a typical 50. */
internal const val LOAD_ALL_LIMIT = 2000

class OpdsViewModelFactory(
    private val feedStore: OpdsFeedStore,
    private val opdsClient: OpdsClient,
    private val downloadManager: OpdsDownloadManager,
    private val libraryRepository: LibraryRepository,
    private val searchHistoryStore: SearchHistoryStore? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadManager = downloadManager,
            libraryRepository = libraryRepository,
            searchHistoryStore = searchHistoryStore
        ) as T
    }
}
