package com.jdluu.leafline

import java.time.ZoneId
import com.jdluu.leafline.library.ReadingHistory
import com.jdluu.leafline.library.HistoryPeriod
import com.jdluu.leafline.library.HistoryBook
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jdluu.leafline.library.ContinueReadingShelf
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.LibrarySearch
import com.jdluu.leafline.library.LibrarySort
import com.jdluu.leafline.library.LibraryLayout
import com.jdluu.leafline.library.LibraryLayoutStore
import com.jdluu.leafline.library.LibrarySortStore
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.cover.CoverLoader
import com.jdluu.leafline.library.data.Collection
import com.jdluu.leafline.library.data.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.jdluu.leafline.library.data.ReadingAggregate
import com.jdluu.leafline.library.data.ReadingSessionRepository
import java.time.LocalDate

class LibraryViewModel(
    private val repository: LibraryRepository,
    private val coverLoader: CoverLoader? = null,
    private val sortStore: LibrarySortStore? = null,
    private val readingSessionRepository: ReadingSessionRepository? = null,
    private val layoutStore: LibraryLayoutStore? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val importReconciler: LibraryImportReconciler = LibraryImportReconciler(repository) {},
    /** Scope for imports, which must finish even if this ViewModel is cleared. */
    private val importScope: CoroutineScope? = null,
    private val onBooksDeleted: suspend (deleted: List<LibraryBook>, remaining: List<LibraryBook>) -> Unit = { _, _ -> },
    /** Called after the reader marks a book finished in the library. */
    private val onMarkedFinished: (stableId: String) -> Unit = {},
    /**
     * Where search, filters, and sorting run. Folding every title for an accent-blind
     * search on each keystroke is too much for the main thread in a large library.
     */
    private val listDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val sharedAllBooks: SharedFlow<List<LibraryBook>> = repository.getAllBooks()
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            replay = 1
        )

    val books: StateFlow<List<LibraryBook>> = sharedAllBooks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /**
     * True once the library has emitted at least one book list.
     *
     * The `books` and `sortedBooks` flows start at `emptyList()`, which is
     * indistinguishable from a genuinely empty library. The Library screen
     * shows a loading surface while this is false and only presents the
     * empty state after the store has actually been read.
     */
    val isLibraryLoaded: StateFlow<Boolean> = sharedAllBooks
        .map { true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    /** Books in progress with a saved position, newest-read first. */
    val continueReadingBooks: StateFlow<List<LibraryBook>> = repository
        .getRecentlyReadBooks(limit = ContinueReadingShelf.MAX_BOOKS)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _sort = MutableStateFlow(sortStore?.load() ?: LibrarySort.RECENT)
    val sort: StateFlow<LibrarySort> = _sort.asStateFlow()

    private val _sortAscending = MutableStateFlow(
        sortStore?.loadAscending(_sort.value.defaultAscending) ?: _sort.value.defaultAscending
    )
    val sortAscending: StateFlow<Boolean> = _sortAscending.asStateFlow()


    private val _layout = MutableStateFlow(layoutStore?.load() ?: LibraryLayout.GRID)
    val layout: StateFlow<LibraryLayout> = _layout.asStateFlow()


    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private val searchedBooks: Flow<List<LibraryBook>> = _query
        .debounce { query -> if (query.isBlank()) 0L else 200L }
        .flatMapLatest { query ->
            // Matched here rather than in SQL, whose LIKE folds only ASCII case and no accents.
            if (query.isBlank()) sharedAllBooks
            else sharedAllBooks.map { books -> books.filter { LibrarySearch.matches(it, query) } }
        }

    /** Collections available in the library. */
    val collections: StateFlow<List<Collection>> = repository.getAllCollections()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** Map of collection ID to book count in that collection. */
    val collectionCounts: StateFlow<Map<Long, Int>> = repository.observeCollectionCounts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    /** Currently selected collection filter (null = show all). */
    private val _selectedCollection = MutableStateFlow<Long?>(null)
    val selectedCollection: StateFlow<Long?> = _selectedCollection.asStateFlow()

    /** Book stableIds that belong to the currently selected collection. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val collectionBookIds: StateFlow<Set<String>?> = _selectedCollection
        .flatMapLatest { collectionId ->
            if (collectionId == null) {
                flowOf(null)
            } else {
                repository.observeBookIdsForCollection(collectionId).map { it.toSet() }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    /** Currently selected reading status filter (null = show all). */
    private val _readingStatusFilter = MutableStateFlow<ReadingStatus?>(null)
    val readingStatusFilter: StateFlow<ReadingStatus?> = _readingStatusFilter.asStateFlow()

    private data class LibraryFilterCriteria(
        val sort: LibrarySort,
        val sortAscending: Boolean,
        val collectionId: Long?,
        val bookIds: Set<String>?,
        val statusFilter: ReadingStatus?
    )

    private val filterCriteria: Flow<LibraryFilterCriteria> =
        combine(
            _sort,
            _sortAscending,
            _selectedCollection,
            collectionBookIds,
            _readingStatusFilter
        ) { sort, sortAscending, collectionId, bookIds, statusFilter ->
            LibraryFilterCriteria(
                sort = sort,
                sortAscending = sortAscending,
                collectionId = collectionId,
                bookIds = bookIds,
                statusFilter = statusFilter
            )
        }

    val sortedBooks: StateFlow<List<LibraryBook>> =
        combine(searchedBooks, filterCriteria) { books, criteria ->
            val byCollection = if (criteria.collectionId == null || criteria.bookIds == null) {
                books
            } else {
                books.filter { it.stableId in criteria.bookIds }
            }
            val byStatus = if (criteria.statusFilter == null) {
                byCollection
            } else {
                byCollection.filter { it.readingStatus == criteria.statusFilter }
            }
            criteria.sort.sorted(byStatus, criteria.sortAscending)
        }.flowOn(listDispatcher).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val coverExtractionSemaphore = Semaphore(MAX_CONCURRENT_COVER_EXTRACTIONS)

    init {
        val loader = coverLoader
        if (loader != null) {
            // Cover loading on IO dispatcher to prevent main thread blocking
            viewModelScope.launch(ioDispatcher) {
                sharedAllBooks.collect { list ->
                    val pending = list.filter { it.coverPath == null && attemptedCoverIds.add(it.stableId) }
                    for (book in pending) {
                        launch {
                            coverExtractionSemaphore.withPermit {
                                val path = try {
                                    loader.loadCoverPath(book)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    null
                                }
                                if (path != null) {
                                    repository.setCoverPath(book.stableId, path)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private val attemptedCoverIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val collectionIdsCache = java.util.concurrent.ConcurrentHashMap<String, Flow<Set<Long>>>()

    /**
     * Reactive set of collection IDs that [bookStableId] belongs to.
     *
     * Emits the known membership whenever the repository's
     * [LibraryRepository.getCollectionsForBook] flow emits. Repeated calls for
     * the same stable ID return the same cached flow instance.
     */
    fun collectionIdsForBook(bookStableId: String): Flow<Set<Long>> =
        collectionIdsCache.getOrPut(bookStableId) {
            repository.getCollectionsForBook(bookStableId).map { collections ->
                collections.mapTo(mutableSetOf()) { it.id }
            }
        }

    fun setSort(sort: LibrarySort) {
        if (_sort.value == sort) {
            toggleSortDirection()
        } else {
            _sort.value = sort
            _sortAscending.value = sort.defaultAscending
            sortStore?.save(sort)
            sortStore?.saveAscending(sort.defaultAscending)
        }
    }

    fun toggleSortDirection() {
        val next = !_sortAscending.value
        _sortAscending.value = next
        sortStore?.saveAscending(next)
    }

    fun setLayout(layout: LibraryLayout) {
        if (_layout.value == layout) return
        _layout.value = layout
        layoutStore?.save(layout)
    }

    fun toggleLayout() {
        val next = if (_layout.value == LibraryLayout.GRID) LibraryLayout.LIST else LibraryLayout.GRID
        setLayout(next)
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    fun addBook(book: LibraryBook) {
        (importScope ?: viewModelScope).launch {
            importReconciler.addOrReconcile(book)
        }
    }

    fun deleteBook(stableId: String) {
        deleteBooks(setOf(stableId))
    }

    fun deleteBooks(stableIds: Set<String>) {
        if (stableIds.isEmpty()) return
        viewModelScope.launch {
            val removedBooks = stableIds.mapNotNull { id -> repository.getBookByStableId(id) }
            stableIds.forEach { id ->
                repository.deleteBook(id)
                attemptedCoverIds.remove(id)
                collectionIdsCache.remove(id)
            }
            if (removedBooks.isNotEmpty()) {
                val remaining = repository.getAllBooks().first()
                onBooksDeleted(removedBooks, remaining)
            }
        }
    }

    fun setBooksReadingStatus(stableIds: Set<String>, status: ReadingStatus) {
        viewModelScope.launch {
            stableIds.forEach { id -> saveReadingStatus(id, status) }
        }
    }

    fun addBooksToCollection(stableIds: Set<String>, collectionId: Long) {
        viewModelScope.launch {
            stableIds.forEach { id ->
                repository.addBookToCollection(collectionId, id)
            }
        }
    }

    // -- Reading status filter --

    fun setReadingStatusFilter(status: ReadingStatus?) {
        _readingStatusFilter.value = status
    }

    fun clearAllFilters() {
        _query.value = ""
        _selectedCollection.value = null
        _readingStatusFilter.value = null
    }

    fun setRating(stableId: String, rating: Int?) {
        viewModelScope.launch {
            repository.setRating(stableId, rating)
        }
    }

    fun setBookReadingStatus(stableId: String, status: ReadingStatus) {
        viewModelScope.launch { saveReadingStatus(stableId, status) }
    }

    private suspend fun saveReadingStatus(stableId: String, status: ReadingStatus) {
        repository.setReadingStatus(stableId, status)
        if (status == ReadingStatus.FINISHED) onMarkedFinished(stableId)
    }

    fun updateBookMetadata(
        stableId: String,
        title: String,
        authors: List<String>,
        series: String?,
        seriesIndex: Float?,
        publisher: String? = null,
        description: String? = null
    ) {
        viewModelScope.launch {
            val book = repository.getBookByStableId(stableId) ?: return@launch
            val updated = book.copy(
                title = title.trim(),
                authors = authors.map { it.trim() }.filter { it.isNotEmpty() },
                series = series?.trim()?.takeIf { it.isNotEmpty() },
                seriesIndex = seriesIndex,
                publisher = publisher?.trim()?.takeIf { it.isNotEmpty() } ?: book.publisher,
                description = description?.trim()?.takeIf { it.isNotEmpty() } ?: book.description
            )
            repository.updateBook(updated)
        }
    }

    // -- Collection operations --

    fun selectCollection(id: Long?) {
        _selectedCollection.value = id
    }

    fun createCollection(name: String) {
        viewModelScope.launch {
            repository.createCollection(name)
        }
    }

    fun deleteCollection(id: Long) {
        viewModelScope.launch {
            repository.deleteCollection(id)
            if (_selectedCollection.value == id) _selectedCollection.value = null
        }
    }

    fun renameCollection(id: Long, name: String) {
        viewModelScope.launch {
            repository.renameCollection(id, name)
        }
    }

    /**
     * Adds the book to the collection named [name], making it first when none
     * has that name. Names match ignoring case, so "sci-fi" joins "Sci-Fi".
     */
    fun addBookToNewCollection(bookStableId: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val existing = repository.getAllCollections().first()
                .firstOrNull { it.name.trim().equals(trimmed, ignoreCase = true) }
            val collectionId = existing?.id ?: repository.createCollection(trimmed)
            repository.addBookToCollection(collectionId, bookStableId)
        }
    }

    fun addBookToCollection(bookStableId: String, collectionId: Long) {
        viewModelScope.launch {
            repository.addBookToCollection(collectionId, bookStableId)
        }
    }

    fun removeBookFromCollection(bookStableId: String, collectionId: Long) {
        viewModelScope.launch {
            repository.removeBookFromCollection(collectionId, bookStableId)
        }
    }

    suspend fun getReadingAggregateForBook(bookId: String): ReadingAggregate {
        return readingSessionRepository?.getAggregateForBook(bookId) ?: ReadingAggregate.EMPTY
    }

    suspend fun getReadingPaceForBook(bookId: String): com.jdluu.leafline.sync.ReadingPace {
        val sessions = readingSessionRepository?.getSessionsForBook(bookId) ?: return com.jdluu.leafline.sync.ReadingPace.NONE
        return com.jdluu.leafline.sync.ReadingPace.fromSessions(sessions)
    }

    suspend fun getTodayAggregate(): ReadingAggregate {
        return readingSessionRepository?.getDailyAggregate(LocalDate.now()) ?: ReadingAggregate.EMPTY
    }

    /** Reading grouped into the bars of [period], ending today, for the Insights history. */
    suspend fun getReadingHistory(
        period: HistoryPeriod,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): ReadingHistory {
        val repo = readingSessionRepository
        val sessions = repo?.getAllSessions().orEmpty()
        val books = repository.getAllBooks().first().map {
            HistoryBook(
                stableId = it.stableId,
                finished = it.readingStatus == ReadingStatus.FINISHED,
                lastReadAtEpochMillis = it.lastReadAtEpochMillis
            )
        }
        return ReadingHistory.build(period, sessions, books, today, zone)
    }

    fun reloadPreferences() {
        sortStore?.let { store ->
            val loadedSort = store.load()
            _sort.value = loadedSort
            _sortAscending.value = store.loadAscending(loadedSort.defaultAscending)
        }
        layoutStore?.let { _layout.value = it.load() }
    }

    private companion object {
        const val MAX_CONCURRENT_COVER_EXTRACTIONS = 3
    }
}
