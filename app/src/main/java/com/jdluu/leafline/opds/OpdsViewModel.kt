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
import com.jdluu.leafline.opds.model.OpdsNavigationLink
import com.jdluu.leafline.reader.search.SearchHistoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface OpdsUiState {
    data object NoCatalogs : OpdsUiState
    data class Loading(val searching: Boolean = false) : OpdsUiState
    data class Success(val feed: OpdsFeedResult) : OpdsUiState
    data class Error(val message: String?, val searching: Boolean = false) : OpdsUiState
}

data class NewestShelf(val link: OpdsNavigationLink, val books: List<OpdsBook>? = null)

data class LoadMoreError(val message: String?)

class OpdsViewModel(
    private val feedStore: OpdsFeedStore,
    private val opdsClient: OpdsClient,
    private val downloadQueue: OpdsDownloadQueue,
    private val libraryRepository: LibraryRepository,
    val downloadSettings: DownloadSettings,
    private val searchHistoryStore: SearchHistoryStore? = null
) : ViewModel() {

    private val _feedSources = MutableStateFlow<List<OpdsFeedSource>>(feedStore.loadFeeds())
    val feedSources: StateFlow<List<OpdsFeedSource>> = _feedSources.asStateFlow()

    private val _selectedSource = MutableStateFlow(resolveSelectedSource())
    val selectedSource: StateFlow<OpdsFeedSource?> = _selectedSource.asStateFlow()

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

    private val _newestShelf = MutableStateFlow<NewestShelf?>(null)

    /** The catalog's newest books, shown on its first page. Books are null while they load. */
    val newestShelf: StateFlow<NewestShelf?> = _newestShelf.asStateFlow()

    private var loadedNewest: NewestShelf? = null

    private val _arrangement = MutableStateFlow(OpdsBookArrangement())
    val arrangement: StateFlow<OpdsBookArrangement> = _arrangement.asStateFlow()

    private val _isLoadingAll = MutableStateFlow(false)
    val isLoadingAll: StateFlow<Boolean> = _isLoadingAll.asStateFlow()

    private val activeSearchTemplate = MutableStateFlow<String?>(null)

    val canSearch: StateFlow<Boolean> = activeSearchTemplate
        .map { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private var feedLoadJob: Job? = null
    private var nextPageJob: Job? = null

    val downloads: StateFlow<List<QueuedDownload>> = downloadQueue.downloads
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val downloadStatuses: StateFlow<Map<String, DownloadStatus>> = downloads
        .map { downloads -> downloads.associate { it.url to it.status } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val libraryBooks: StateFlow<List<LibraryBook>> = libraryRepository.getAllBooks()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _selection = MutableStateFlow<Map<String, OpdsBook>?>(null)

    /** The chosen books by download address, or null when the reader isn't choosing. */
    val selection: StateFlow<Map<String, OpdsBook>?> = _selection.asStateFlow()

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
        stopSelecting()
        _newestShelf.value = null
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

    fun recordSearchQuery(query: String = _searchQuery.value) {
        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            searchHistoryStore?.recordQuery(trimmed)
        }
    }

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
        val currentUrl = _breadcrumbs.value.lastOrNull()?.url ?: _selectedSource.value?.url
        if (currentUrl == null) {
            _uiState.value = OpdsUiState.NoCatalogs
            return
        }
        loadedNewest = null
        loadFeedUrl(currentUrl)
    }

    fun setSort(sort: OpdsBookSort) {
        _arrangement.value = _arrangement.value.copy(sort = sort)
    }

    fun filterByAuthor(author: String?) {
        _arrangement.value = _arrangement.value.copy(author = author)
    }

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
                    val after = (_uiState.value as? OpdsUiState.Success)?.feed ?: break
                    if (after.books.size == feed.books.size) break
                }
            } finally {
                _isLoadingNextPage.value = false
                _isLoadingAll.value = false
            }
        }
    }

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
        stopSelecting()
        _newestShelf.value = null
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
                    if (_breadcrumbs.value.size <= 1) loadNewestShelf(feed)
                },
                onFailure = { error ->
                    _uiState.value = OpdsUiState.Error(opdsFailureMessage(error))
                }
            )
        }
    }

    private suspend fun loadNewestShelf(feed: OpdsFeedResult) {
        if (feed.books.isNotEmpty() || feed.groups.any { it.books.isNotEmpty() }) return
        val link = feed.navigationLinks.firstOrNull { CatalogShelfKind.of(it) == CatalogShelfKind.NEWEST } ?: return
        loadedNewest?.takeIf { it.link.href == link.href }?.let {
            _newestShelf.value = it
            return
        }
        _newestShelf.value = NewestShelf(link)
        val books = opdsClient.fetchFeed(link.href, authHeaderFor(link.href)).getOrNull()?.books.orEmpty()
        val loaded = NewestShelf(link, books.take(NEWEST_SHELF_SIZE)).takeIf { books.isNotEmpty() }
        loadedNewest = loaded
        _newestShelf.value = loaded
    }

    fun statusOf(book: OpdsBook, statuses: Map<String, DownloadStatus>): DownloadStatus =
        book.downloadUrl?.let(statuses::get) ?: DownloadStatus.Idle

    fun downloadBook(book: OpdsBook) {
        downloadQueue.add(listOf(book), _selectedSource.value?.id)
    }

    fun canSelect(book: OpdsBook): Boolean =
        !book.downloadUrl.isNullOrBlank() &&
            !statusOf(book, downloadStatuses.value).isActive &&
            !isBookInLibrary(book)

    fun startSelecting() {
        _selection.value = emptyMap()
    }

    fun toggleSelected(book: OpdsBook) {
        val url = book.downloadUrl ?: return
        val chosen = _selection.value.orEmpty()
        _selection.value = when {
            url in chosen -> chosen - url
            canSelect(book) -> chosen + (url to book)
            else -> chosen
        }
    }

    fun toggleSelectAll() {
        val feed = (_uiState.value as? OpdsUiState.Success)?.feed ?: return
        val arrangement = _arrangement.value
        viewModelScope.launch {
            val shown = withContext(Dispatchers.Default) {
                (arrangement.apply(feed.books) + feed.groups.flatMap { it.books }).filter(::canSelect)
                    .associateBy { it.downloadUrl.orEmpty() }
            }
            _selection.update { chosen ->
                when {
                    chosen == null -> null
                    chosen.keys.containsAll(shown.keys) -> chosen - shown.keys
                    else -> chosen + shown
                }
            }
        }
    }

    fun stopSelecting() {
        _selection.value = null
    }

    fun downloadSelected() {
        val chosen = _selection.value.orEmpty().values.toList()
        stopSelecting()
        downloadQueue.add(chosen, _selectedSource.value?.id)
    }

    fun cancelDownload(url: String) {
        downloadQueue.cancel(url)
    }

    fun cancelAllDownloads() {
        downloadQueue.cancelAll()
    }

    fun retryFailedDownloads() {
        downloadQueue.retryFailed()
    }

    fun clearSettledDownloads() {
        downloadQueue.clearSettled()
    }

    fun setWifiOnly(enabled: Boolean) {
        downloadSettings.setWifiOnly(enabled)
        downloadQueue.networkRuleChanged()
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
        downloadQueue.cancelCatalog(id)
        _feedSources.value = feedStore.loadFeeds()
        if (!wasSelected) return

        val next = _feedSources.value.firstOrNull()
        if (next != null) {
            selectSource(next)
            return
        }
        cancelNextPageLoad()
        _selectedSource.value = null
        _breadcrumbs.value = emptyList()
        _searchQuery.value = ""
        feedStore.clearSelectedFeedId()
        _uiState.value = OpdsUiState.NoCatalogs
    }

    fun isBookInLibrary(book: OpdsBook): Boolean = libraryCopyOf(book) != null

    fun libraryCopyOf(book: OpdsBook): LibraryBook? {
        val library = libraryBooks.value
        OpdsLibraryMatch.find(book, library)?.let { return it }
        val downloaded = statusOf(book, downloadStatuses.value) as? DownloadStatus.Success ?: return null
        return library.firstOrNull { it.stableId == downloaded.bookStableId }
    }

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

private const val NEWEST_SHELF_SIZE = 12

internal const val LOAD_ALL_LIMIT = 2000

class OpdsViewModelFactory(
    private val feedStore: OpdsFeedStore,
    private val opdsClient: OpdsClient,
    private val downloadQueue: OpdsDownloadQueue,
    private val libraryRepository: LibraryRepository,
    private val downloadSettings: DownloadSettings,
    private val searchHistoryStore: SearchHistoryStore? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return OpdsViewModel(
            feedStore = feedStore,
            opdsClient = opdsClient,
            downloadQueue = downloadQueue,
            libraryRepository = libraryRepository,
            downloadSettings = downloadSettings,
            searchHistoryStore = searchHistoryStore
        ) as T
    }
}
