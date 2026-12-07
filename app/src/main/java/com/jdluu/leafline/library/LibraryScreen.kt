package com.jdluu.leafline.library

import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jdluu.leafline.LibraryViewModel
import com.jdluu.leafline.export.BookExportData
import com.jdluu.leafline.export.NotesExporter
import com.jdluu.leafline.export.ui.NotesExportSheet
import com.jdluu.leafline.library.data.Collection
import com.jdluu.leafline.library.rescan.FolderRescanUiState
import com.jdluu.leafline.library.rescan.FolderRescanViewModel
import com.jdluu.leafline.theme.LeaflineEmptyState
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    foldersViewModel: LibraryFolderViewModel? = null,
    folderRescanViewModel: FolderRescanViewModel? = null,
    notesExporter: NotesExporter? = null,
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState(),
    searchActive: Boolean? = null,
    onSearchActiveChange: ((Boolean) -> Unit)? = null,
    onImportEpub: () -> Unit,
    onAddLibraryFolder: () -> Unit = {},
    onReselectFolder: (String) -> Unit = {},
    onOpenBook: (LibraryBook) -> Unit
) {
    val stringRes = LocalResources.current
    val books by viewModel.sortedBooks.collectAsStateWithLifecycle()
    // Unfiltered count: filters over an empty library are noise, and the empty state
    // already carries the import action.
    val allBooks by viewModel.books.collectAsStateWithLifecycle()
    val libraryIsEmpty = allBooks.isEmpty()
    val isLibraryLoaded by viewModel.isLibraryLoaded.collectAsStateWithLifecycle()
    val currentSort by viewModel.sort.collectAsStateWithLifecycle()
    val currentSortAscending by viewModel.sortAscending.collectAsStateWithLifecycle()
    val collectionCounts by viewModel.collectionCounts.collectAsStateWithLifecycle()
    // Saved across rotation and theme or text-size changes, which recreate the screen:
    // an open dialog, a half-typed name, or a selection should still be there after.
    var renameCollectionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var renameCollectionName by rememberSaveable { mutableStateOf("") }
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val renameCollectionTarget = renameCollectionId?.let { id -> collections.firstOrNull { it.id == id } }
    val selectedCollection by viewModel.selectedCollection.collectAsStateWithLifecycle()
    val readingStatusFilter by viewModel.readingStatusFilter.collectAsStateWithLifecycle()
    val continueReadingBooks by viewModel.continueReadingBooks.collectAsStateWithLifecycle()
    var localSearchActive by rememberSaveable { mutableStateOf(false) }
    val isSearchActive = searchActive ?: localSearchActive
    val setSearchActive: (Boolean) -> Unit = onSearchActiveChange ?: { localSearchActive = it }
    var showSortSheet by rememberSaveable { mutableStateOf(false) }
    var showCollectionSheet by rememberSaveable { mutableStateOf(false) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var newCollectionName by rememberSaveable { mutableStateOf("") }
    // Saved by id and looked up in the whole library, which outlives a filter or search.
    var detailSheetBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteConfirmBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var showFolderSheet by rememberSaveable { mutableStateOf(false) }
    var showInsightsSheet by rememberSaveable { mutableStateOf(false) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedBookIds by rememberSaveable(stateSaver = StringSetSaver) { mutableStateOf(emptySet<String>()) }
    var showBatchDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showBatchCollectionDialog by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var exportBookTarget by remember { mutableStateOf<LibraryBook?>(null) }
    var exportBookData by remember { mutableStateOf<BookExportData?>(null) }
    var exportBatchTarget by remember { mutableStateOf<List<BookExportData>?>(null) }

    LaunchedEffect(exportBookTarget) {
        val target = exportBookTarget
        exportBookData = if (target != null && notesExporter != null) {
            notesExporter.getExportDataForBook(target)
        } else {
            null
        }
    }

    // Unticking the last book leaves selection, as it does in the phone's own apps.
    fun toggleSelected(stableId: String) {
        selectedBookIds = if (stableId in selectedBookIds) selectedBookIds - stableId else selectedBookIds + stableId
        if (selectedBookIds.isEmpty()) selectionMode = false
    }

    // Back closes an open search before it leaves the app; selection, registered
    // after it, is cleared first when both are on.
    BackHandler(enabled = isSearchActive) {
        viewModel.setQuery("")
        setSearchActive(false)
    }
    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedBookIds = emptySet()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectionMode) {
                LibrarySelectionTopBar(
                    selectedCount = selectedBookIds.size,
                    hasCollections = collections.isNotEmpty(),
                    hasExporter = notesExporter != null,
                    onExitSelection = {
                        selectionMode = false
                        selectedBookIds = emptySet()
                    },
                    onToggleSelectAll = {
                        selectedBookIds = if (selectedBookIds.size == books.size) {
                            emptySet()
                        } else {
                            books.map { it.stableId }.toSet()
                        }
                    },
                    onSetReadingStatus = { status ->
                        viewModel.setBooksReadingStatus(selectedBookIds, status)
                        selectionMode = false
                        selectedBookIds = emptySet()
                    },
                    onOpenBatchCollection = { showBatchCollectionDialog = true },
                    onExportNotes = {
                        notesExporter?.let { exporter ->
                            scope.launch {
                                val selectedBooks = books.filter { it.stableId in selectedBookIds }
                                exportBatchTarget = selectedBooks.map { book ->
                                    exporter.getExportDataForBook(book)
                                }
                            }
                        }
                    },
                    onShowDetails = {
                        detailSheetBookId = books.firstOrNull { it.stableId in selectedBookIds }?.stableId
                        selectionMode = false
                        selectedBookIds = emptySet()
                    },
                    onDeleteSelected = { showBatchDeleteConfirm = true }
                )
            } else {
                LibraryMainTopBar(
                    layout = layout,
                    libraryIsEmpty = libraryIsEmpty,
                    onToggleSearch = {
                        if (isSearchActive) {
                            viewModel.setQuery("")
                        }
                        setSearchActive(!isSearchActive)
                    },
                    onOpenSortSheet = { showSortSheet = true },
                    onToggleLayout = { viewModel.toggleLayout() },
                    onEnterSelectionMode = { selectionMode = true },
                    onOpenInsights = { showInsightsSheet = true },
                    onOpenCollections = { showCollectionSheet = true },
                    onOpenFolders = {
                        foldersViewModel?.refresh()
                        showFolderSheet = true
                    }
                )
            }

            val shelfBooks = ContinueReadingShelf.visibleBooks(
                recent = continueReadingBooks,
                librarySize = books.size,
                isPlainAllView = selectedCollection == null &&
                    readingStatusFilter == null &&
                    query.isBlank() &&
                    !isSearchActive,
                selectionMode = selectionMode
            )

            val sectionTitle = when {
                selectedCollection != null ->
                    collections.firstOrNull { it.id == selectedCollection }?.name ?: stringResource(R.string.library_collection)
                readingStatusFilter != null -> stringResource(readingStatusFilter!!.labelRes)
                else -> stringResource(R.string.library_all_books)
            }

            if (!libraryIsEmpty) {
                LibraryFilterBar(
                    searchActive = isSearchActive,
                    query = query,
                    onQueryChange = viewModel::setQuery,
                    onCloseSearch = {
                        viewModel.setQuery("")
                        setSearchActive(false)
                    },
                    collections = collections,
                    selectedCollection = selectedCollection,
                    collectionCounts = collectionCounts,
                    onSelectCollection = { viewModel.selectCollection(it) },
                    readingStatusFilter = readingStatusFilter,
                    onSelectReadingStatus = { viewModel.setReadingStatusFilter(it) }
                )
            }
            if (showSortSheet) {
                LibrarySortSheet(
                    selected = currentSort,
                    ascending = currentSortAscending,
                    onSelectSort = { viewModel.setSort(it) },
                    onToggleDirection = { viewModel.toggleSortDirection() },
                    onDismiss = { showSortSheet = false }
                )
            }

            val activeFilterCount = listOf(
                query.isNotBlank(),
                selectedCollection != null,
                readingStatusFilter != null
            ).count { it }

            if (books.isEmpty()) {
                when {
                    !isLibraryLoaded -> LibraryLoadingState()
                    // Each filtered-empty state clears its own filter: once the last book is
                    // gone the filter bar hides, so without an action here the reader is left
                    // staring at a reason with no way out of it.
                    activeFilterCount > 1 -> LeaflineEmptyState(
                        title = stringResource(R.string.library_no_books_match_these_filters),
                        body = stringResource(R.string.library_try_clearing_filters_to_see_your),
                        actionLabel = stringResource(R.string.library_clear_all_filters),
                        onAction = {
                            viewModel.clearAllFilters()
                            setSearchActive(false)
                        }
                    )
                    query.isNotBlank() -> LeaflineEmptyState(
                        title = stringResource(R.string.library_no_books_match),
                        body = stringResource(R.string.library_try_a_different_search_term),
                        actionLabel = stringResource(R.string.library_clear_search),
                        onAction = {
                            viewModel.setQuery("")
                            setSearchActive(false)
                        }
                    )
                    selectedCollection != null -> LeaflineEmptyState(
                        title = stringResource(R.string.library_collection_is_empty),
                        body = stringResource(R.string.library_books_added_to_this_collection_will),
                        actionLabel = stringResource(R.string.library_show_all_books),
                        onAction = { viewModel.selectCollection(null) }
                    )
                    readingStatusFilter != null -> LeaflineEmptyState(
                        title = stringResource(R.string.library_no_books_with_this_status),
                        body = stringResource(R.string.library_status_filter, (stringResource(readingStatusFilter!!.labelRes)).toString()),
                        actionLabel = stringResource(R.string.library_clear_filter),
                        onAction = { viewModel.setReadingStatusFilter(null) }
                    )
                    else -> LeaflineEmptyState(
                        title = stringResource(R.string.library_your_library_awaits),
                        body = stringResource(R.string.library_import_an_epub_to_start_reading),
                        actionLabel = stringResource(R.string.library_import_epub),
                        onAction = onImportEpub
                    )
                }
            } else if (layout == LibraryLayout.LIST) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = Padding.screen, end = Padding.screen, top = Spacing.xs, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(Padding.compact)
                ) {
                    if (shelfBooks.isNotEmpty()) {
                        item {
                            ContinueReadingSection(
                                books = shelfBooks,
                                onOpenBook = onOpenBook
                            )
                        }
                    }

                    item {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = Spacing.xs)
                        )
                    }

                    items(items = books, key = { it.stableId }) { book ->
                        val isSelected = selectedBookIds.contains(book.stableId)
                        BookListRow(
                            book = book,
                            isSelected = isSelected,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) {
                                    toggleSelected(book.stableId)
                                } else {
                                    onOpenBook(book)
                                }
                            },
                            onLongClick = {
                                if (selectionMode) {
                                    toggleSelected(book.stableId)
                                } else {
                                    selectionMode = true
                                    selectedBookIds = setOf(book.stableId)
                                }
                            },
                            collections = collections,
                            bookCollectionIds = viewModel
                                .collectionIdsForBook(book.stableId)
                                .collectAsStateWithLifecycle(emptySet())
                                .value,
                            onAddToCollection = { collectionId ->
                                viewModel.addBookToCollection(book.stableId, collectionId)
                            },
                            onRemoveFromCollection = { collectionId ->
                                viewModel.removeBookFromCollection(book.stableId, collectionId)
                            }
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(rememberLibraryGridColumns()),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = Padding.screen, end = Padding.screen, top = Spacing.xs, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(Padding.compact),
                    horizontalArrangement = Arrangement.spacedBy(Padding.compact)
                ) {
                    if (shelfBooks.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            ContinueReadingSection(
                                books = shelfBooks,
                                onOpenBook = onOpenBook
                            )
                        }
                    }

                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = Spacing.xs)
                        )
                    }

                    items(items = books, key = { it.stableId }) { book ->
                        val isSelected = selectedBookIds.contains(book.stableId)
                        BookGridTile(
                            book = book,
                            isSelected = isSelected,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) {
                                    toggleSelected(book.stableId)
                                } else {
                                    onOpenBook(book)
                                }
                            },
                            onLongClick = {
                                if (selectionMode) {
                                    toggleSelected(book.stableId)
                                } else {
                                    selectionMode = true
                                    selectedBookIds = setOf(book.stableId)
                                }
                            },
                            collections = collections,
                            bookCollectionIds = viewModel
                                .collectionIdsForBook(book.stableId)
                                .collectAsStateWithLifecycle(emptySet())
                                .value,
                            onAddToCollection = { collectionId ->
                                viewModel.addBookToCollection(book.stableId, collectionId)
                            },
                            onRemoveFromCollection = { collectionId ->
                                viewModel.removeBookFromCollection(book.stableId, collectionId)
                            }
                        )
                    }
                }
            }
        }

        // Import FAB — always in reach, never blocks content. Hidden on an empty library:
        // the empty state already offers the same action, and two add controls compete.
        if (!libraryIsEmpty) {
            FloatingActionButton(
                onClick = onImportEpub,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(Padding.screen)
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.library_import_epub))
            }
        }
    }

    if (showCollectionSheet) {
        CollectionManagementSheet(
            collections = collections,
            collectionCounts = collectionCounts,
            onDismiss = { showCollectionSheet = false },
            onCreate = { showCreateDialog = true },
            onRename = { collection ->
                renameCollectionName = collection.name
                renameCollectionId = collection.id
            },
            onDelete = { collection -> viewModel.deleteCollection(collection.id) }
        )
    }

    renameCollectionTarget?.let { target ->
        val nameTaken = collectionNameTaken(renameCollectionName, collections, excludingId = target.id)
        RenameCollectionDialog(
            name = renameCollectionName,
            onNameChange = { renameCollectionName = it },
            nameTaken = nameTaken,
            onSave = {
                if (renameCollectionName.isNotBlank() && !nameTaken) {
                    viewModel.renameCollection(target.id, renameCollectionName.trim())
                    renameCollectionId = null
                }
            },
            onDismiss = { renameCollectionId = null }
        )
    }

    if (showFolderSheet && foldersViewModel != null) {
        val rescanState by folderRescanViewModel?.state?.collectAsStateWithLifecycle()
            ?: remember { mutableStateOf<FolderRescanUiState>(FolderRescanUiState.Idle) }
        // A rescan is when a revoked folder is noticed; refresh so its row offers Reselect.
        LaunchedEffect(rescanState) {
            if (rescanState is FolderRescanUiState.Done) foldersViewModel.refresh()
        }
        LibraryFoldersSheet(
            folders = foldersViewModel.folders.collectAsStateWithLifecycle().value,
            onDismiss = { showFolderSheet = false },
            onAddFolder = { onAddLibraryFolder() },
            onRemove = { uri -> foldersViewModel.remove(uri) },
            onReselect = { uri -> onReselectFolder(uri) },
            rescanState = rescanState,
            onRescanAll = {
                folderRescanViewModel?.rescanAll(
                    foldersViewModel.folders.value.map { it.uri }
                )
            },
            onRescanOne = { uri -> folderRescanViewModel?.rescanOne(uri) }
        )
    }

    if (showInsightsSheet) {
        ReadingInsightsSheet(
            viewModel = viewModel,
            onDismiss = { showInsightsSheet = false }
        )
    }

    if (showCreateDialog) {
        val nameTaken = collectionNameTaken(newCollectionName, collections)
        CreateCollectionDialog(
            name = newCollectionName,
            onNameChange = { newCollectionName = it },
            nameTaken = nameTaken,
            onCreate = {
                if (newCollectionName.isNotBlank() && !nameTaken) {
                    viewModel.createCollection(newCollectionName.trim())
                    newCollectionName = ""
                    showCreateDialog = false
                }
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    detailSheetBookId?.let { id -> allBooks.find { it.stableId == id } }?.let { book ->
        val currentBook = book
        val nextBook = remember(currentBook, allBooks) { currentBook.nextInSeries(allBooks) }
        BookDetailSheet(
            book = currentBook,
            collections = collections,
            bookCollectionIds = viewModel
                .collectionIdsForBook(book.stableId)
                .collectAsStateWithLifecycle(emptySet())
                .value,
            nextInSeries = nextBook,
            onSelectBook = { next -> detailSheetBookId = next.stableId },
            onOpenNextInSeries = { next ->
                detailSheetBookId = null
                onOpenBook(next)
            },
            onDismiss = { detailSheetBookId = null },
            onDelete = {
                detailSheetBookId = null
                deleteConfirmBookId = book.stableId
            },
            onSetReadingStatus = { status -> viewModel.setBookReadingStatus(book.stableId, status) },
            onSetRating = { rating -> viewModel.setRating(book.stableId, rating) },
            onAddToNewCollection = { name -> viewModel.addBookToNewCollection(book.stableId, name) },
            onAddToCollection = { id -> viewModel.addBookToCollection(book.stableId, id) },
            onRemoveFromCollection = { id -> viewModel.removeBookFromCollection(book.stableId, id) },
            onOpen = {
                detailSheetBookId = null
                onOpenBook(book)
            },
            onUpdateMetadata = { title, authors, series, seriesIndex, publisher, description ->
                viewModel.updateBookMetadata(
                    stableId = book.stableId,
                    title = title,
                    authors = authors,
                    series = series,
                    seriesIndex = seriesIndex,
                    publisher = publisher,
                    description = description
                )
            },
            onExportNotes = if (notesExporter != null) {
                { exportBookTarget = currentBook }
            } else null,
            onGetReadingStats = { viewModel.getReadingAggregateForBook(book.stableId) },
            onGetReadingPace = { viewModel.getReadingPaceForBook(book.stableId) }
        )
    }

    if (exportBookData != null && notesExporter != null) {
        NotesExportSheet(
            notesExporter = notesExporter,
            singleBookData = exportBookData,
            onDismiss = {
                exportBookTarget = null
                exportBookData = null
            }
        )
    }

    if (exportBatchTarget != null && notesExporter != null) {
        NotesExportSheet(
            notesExporter = notesExporter,
            batchBooksData = exportBatchTarget,
            onDismiss = {
                exportBatchTarget = null
            }
        )
    }

    if (showBatchDeleteConfirm) {
        BatchDeleteBooksDialog(
            selectedCount = selectedBookIds.size,
            onConfirmDelete = {
                viewModel.deleteBooks(selectedBookIds)
                showBatchDeleteConfirm = false
                selectionMode = false
                selectedBookIds = emptySet()
            },
            onDismiss = { showBatchDeleteConfirm = false }
        )
    }


    if (showBatchCollectionDialog) {
        BatchCollectionDialog(
            collections = collections,
            onSelectCollection = { collection ->
                viewModel.addBooksToCollection(selectedBookIds, collection.id)
                showBatchCollectionDialog = false
                selectionMode = false
                selectedBookIds = emptySet()
            },
            onDismiss = { showBatchCollectionDialog = false }
        )
    }

    deleteConfirmBookId?.let { id -> allBooks.find { it.stableId == id } }?.let { book ->
        DeleteBookDialog(
            bookTitle = book.title,
            onConfirmDelete = {
                viewModel.deleteBook(book.stableId)
                deleteConfirmBookId = null
            },
            onDismiss = { deleteConfirmBookId = null }
        )
    }
}

@Composable
private fun ContinueReadingSection(
    books: List<LibraryBook>,
    onOpenBook: (LibraryBook) -> Unit
) {
    Column(modifier = Modifier.padding(top = Spacing.xs)) {
        Text(
            stringResource(R.string.library_book_cards_continue_reading),
            style = MaterialTheme.typography.titleMedium
        )
        LazyRow(
            modifier = Modifier.padding(vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Padding.compact)
        ) {
            items(books, key = { it.stableId }) { book ->
                ContinueReadingTile(book = book, onClick = { onOpenBook(book) })
            }
        }
    }
}

/** Keeps a set of book ids across recreation; a Bundle holds a list, not a set. */
private val StringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() }
)
