package com.jdluu.leafline.opds.ui

import com.jdluu.leafline.R
import androidx.compose.ui.res.stringResource
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.opds.DownloadBatch
import com.jdluu.leafline.opds.DownloadPlan
import com.jdluu.leafline.opds.OpdsUiState
import com.jdluu.leafline.opds.OpdsViewModel
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedSource
import com.jdluu.leafline.opds.splitHttpStatus
import com.jdluu.leafline.theme.LeaflineEmptyState
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.RecentSearches
import com.jdluu.leafline.theme.Spacing

internal enum class OpdsErrorAction { EDIT_SIGN_IN, LEAVE_SEARCH, EDIT_ADDRESS, ADD_CATALOG }

internal fun opdsErrorAction(
    statusCode: String?,
    searching: Boolean,
    atRoot: Boolean,
    hasCatalog: Boolean
): OpdsErrorAction = when {
    (statusCode == "HTTP 401" || statusCode == "HTTP 403") && hasCatalog -> OpdsErrorAction.EDIT_SIGN_IN
    searching -> OpdsErrorAction.LEAVE_SEARCH
    statusCode == "HTTP 404" && atRoot && hasCatalog -> OpdsErrorAction.EDIT_ADDRESS
    else -> OpdsErrorAction.ADD_CATALOG
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpdsScreen(
    viewModel: OpdsViewModel,
    gridState: LazyGridState = rememberLazyGridState(),
    searchActive: Boolean? = null,
    onSearchActiveChange: ((Boolean) -> Unit)? = null,
    showDownloads: Boolean = false,
    onShowDownloadsChange: (Boolean) -> Unit = {},
    onOpenBook: (LibraryBook) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val feedSources by viewModel.feedSources.collectAsState()
    val selectedSource by viewModel.selectedSource.collectAsState()
    val breadcrumbs by viewModel.breadcrumbs.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val canSearch by viewModel.canSearch.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val isLoadingNextPage by viewModel.isLoadingNextPage.collectAsState()
    val paginationError by viewModel.paginationError.collectAsState()
    val downloadStatuses by viewModel.downloadStatuses.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current

    var showAddFeedDialog by rememberSaveable { mutableStateOf(false) }
    var addFeedSeedTitle by rememberSaveable { mutableStateOf("") }
    var addFeedSeedUrl by rememberSaveable { mutableStateOf("") }
    var selectedBookId by rememberSaveable { mutableStateOf<String?>(null) }
    val newestShelf by viewModel.newestShelf.collectAsState()
    val selectedBookForDetails = (uiState as? OpdsUiState.Success)?.feed?.let { feed ->
        (feed.books.asSequence() + feed.groups.asSequence().flatMap { it.books })
            .firstOrNull { it.id == selectedBookId }
    } ?: newestShelf?.books?.firstOrNull { it.id == selectedBookId }
    val atHome = breadcrumbs.size <= 1 && searchQuery.isBlank()
    val searchOnPage = atHome && canSearch && uiState is OpdsUiState.Success
    var localSearchActive by rememberSaveable { mutableStateOf(false) }
    val isSearchActive = searchActive ?: localSearchActive
    val setSearchActive: (Boolean) -> Unit = onSearchActiveChange ?: { localSearchActive = it }
    var removeCredentialsForId by rememberSaveable { mutableStateOf<String?>(null) }
    var editFeedId by rememberSaveable { mutableStateOf<String?>(null) }
    val editFeed = feedSources.firstOrNull { it.id == editFeedId }
    val removeCredentialsFor = feedSources.firstOrNull { it.id == removeCredentialsForId }
    var deleteFeedId by rememberSaveable { mutableStateOf<String?>(null) }
    val deleteFeed = feedSources.firstOrNull { it.id == deleteFeedId }

    BackHandler(enabled = breadcrumbs.size > 1) {
        viewModel.navigateBack()
    }
    BackHandler(enabled = isSearchActive) {
        viewModel.clearSearch()
        setSearchActive(false)
    }

    val selection by viewModel.selection.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val wifiOnly by viewModel.downloadSettings.wifiOnly.collectAsState()
    val network by rememberNetworkState()
    val waitReason = network.waitReason(wifiOnly)
    val notifications = rememberDownloadNotificationAccess(viewModel.downloadSettings)
    var confirmDownload by rememberSaveable { mutableStateOf(false) }
    var explainNotifications by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    fun planFor(books: Collection<OpdsBook>) = DownloadPlan.of(
        books = books,
        freeBytes = context.filesDir.usableSpace,
        onMeteredNetwork = network.metered,
        wifiOnly = wifiOnly
    )
    val downloadSelected = {
        val several = selection.orEmpty().size > 1
        confirmDownload = false
        viewModel.downloadSelected()
        explainNotifications = several && !notifications.enabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !viewModel.downloadSettings.notificationsExplained
    }

    BackHandler(enabled = selection != null) { viewModel.stopSelecting() }

    Scaffold(
        bottomBar = {
            selection?.let { chosen ->
                OpdsSelectionBottomBar(
                    selectedCount = chosen.size,
                    moreToLoad = (uiState as? OpdsUiState.Success)?.feed?.nextPageUrl?.isNotBlank() == true,
                    onDownload = {
                        if (planFor(chosen.values).needsConfirmation) confirmDownload = true else downloadSelected()
                    }
                )
            }
        },
        topBar = {
            selection?.let { chosen ->
                OpdsSelectionTopBar(
                    selectedCount = chosen.size,
                    onExit = viewModel::stopSelecting,
                    onSelectAll = viewModel::toggleSelectAll
                )
                return@Scaffold
            }
            OpdsTopBar(
                selectedSource = selectedSource,
                sources = feedSources,
                onSelectSource = { source ->
                    setSearchActive(false)
                    viewModel.selectSource(source)
                },
                onAddFeedClick = {
                    addFeedSeedTitle = ""
                    addFeedSeedUrl = ""
                    showAddFeedDialog = true
                },
                onRefreshClick = { viewModel.refresh() },
                onDeleteSource = { sourceId -> deleteFeedId = sourceId },
                onEditSource = { source -> editFeedId = source.id },
                onRemoveCredentials = { source -> removeCredentialsForId = source.id },
                searchQuery = searchQuery,
                isSearchActive = isSearchActive,
                canSearch = canSearch && !searchOnPage,
                onSearchToggle = { setSearchActive(!isSearchActive) },
                onSearchQueryChange = { query -> viewModel.search(query) },
                onSearchSubmit = { viewModel.recordSearchQuery() },
                onSearchClear = {
                    viewModel.clearSearch()
                    setSearchActive(false)
                },
                canNavigateBack = breadcrumbs.size > 1,
                onNavigateBack = { viewModel.navigateBack() }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isSearchActive && searchQuery.isBlank() && searchHistory.isNotEmpty() && selectedSource != null) {
                RecentSearches(
                    searches = searchHistory,
                    onSearch = { recentQuery ->
                        keyboardController?.hide()
                        viewModel.submitSearch(recentQuery)
                    },
                    onRemove = viewModel::removeSearchHistory,
                    onClearAll = viewModel::clearSearchHistory
                )
            }

            OpdsDownloadStrip(
                batch = remember(downloads) { DownloadBatch.of(downloads) },
                waitReason = waitReason,
                onClick = { onShowDownloadsChange(true) }
            )

            if (breadcrumbs.size > 1 && selection == null) {
                OpdsBreadcrumbBar(
                    breadcrumbs = breadcrumbs,
                    onBreadcrumbClick = { index -> viewModel.navigateToBreadcrumb(index) }
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (val state = uiState) {
                    is OpdsUiState.NoCatalogs -> {
                        LeaflineEmptyState(
                            title = stringResource(R.string.opds_no_catalogs_yet),
                            body = stringResource(R.string.opds_add_the_address_of_a_calibre),
                            actionLabel = stringResource(R.string.opds_add_catalog),
                            onAction = {
                                addFeedSeedTitle = ""
                                addFeedSeedUrl = ""
                                showAddFeedDialog = true
                            }
                        )
                    }
                    is OpdsUiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Spacing.md)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = if (state.searching) stringResource(R.string.opds_searching) else stringResource(R.string.opds_loading_catalog),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    is OpdsUiState.Error -> {
                        OpdsErrorContent(
                            message = state.message ?: if (state.searching) stringResource(R.string.opds_search_failed) else stringResource(R.string.opds_connect_failed),
                            searching = state.searching,
                            onLeaveSearch = {
                                viewModel.clearSearch()
                                setSearchActive(false)
                            },
                            selectedSource = selectedSource,
                            atRoot = breadcrumbs.size <= 1,
                            onEditCatalog = { source -> editFeedId = source.id },
                            onRetry = {
                                if (state.searching) viewModel.search(searchQuery) else viewModel.refresh()
                            },
                            onAddCatalog = {
                                addFeedSeedTitle = ""
                                addFeedSeedUrl = ""
                                showAddFeedDialog = true
                            }
                        )
                    }
                    is OpdsUiState.Success -> {
                        FeedContentView(
                            feed = state.feed,
                            viewModel = viewModel,
                            downloadStatuses = downloadStatuses,
                            gridState = gridState,
                            isLoadingNextPage = isLoadingNextPage,
                            paginationError = paginationError?.let { it.message ?: stringResource(R.string.opds_load_more_failed) },
                            onLoadMoreClick = { viewModel.loadNextPage() },
                            onSubfeedClick = { link ->
                                viewModel.navigateSubfeed(link.title, link.href)
                            },
                            onBookClick = { book ->
                                selectedBookId = book.id
                            },
                            selection = selection,
                            atHome = atHome,
                            onSearch = if (searchOnPage && !isSearchActive && selection == null) ({ setSearchActive(true) }) else null,
                            onDownloadClick = { book ->
                                viewModel.downloadBook(book)
                            }
                        )
                    }
                }
            }
        }
    }

    if (confirmDownload) {
        OpdsDownloadConfirmDialog(
            plan = planFor(selection.orEmpty().values),
            onWifiOnlyChange = viewModel::setWifiOnly,
            onConfirm = downloadSelected,
            onDismiss = { confirmDownload = false }
        )
    }

    if (explainNotifications) {
        DownloadNotificationDialog(
            onContinue = {
                viewModel.downloadSettings.notificationsExplained = true
                explainNotifications = false
                notifications.request()
            },
            onNotNow = {
                viewModel.downloadSettings.notificationsExplained = true
                explainNotifications = false
            }
        )
    }

    if (showDownloads) {
        OpdsDownloadsSheet(
            downloads = downloads,
            waitReason = waitReason,
            wifiOnly = wifiOnly,
            notificationsEnabled = notifications.enabled,
            onWifiOnlyChange = viewModel::setWifiOnly,
            onTurnOnNotifications = notifications.request,
            onCancel = { viewModel.cancelDownload(it.url) },
            onCancelAll = viewModel::cancelAllDownloads,
            onRetryFailed = viewModel::retryFailedDownloads,
            onClear = viewModel::clearSettledDownloads,
            onOpen = { stableId ->
                viewModel.libraryBooks.value.firstOrNull { it.stableId == stableId }?.let { book ->
                    onShowDownloadsChange(false)
                    onOpenBook(book)
                }
            },
            onDismiss = { onShowDownloadsChange(false) }
        )
    }

    selectedBookForDetails?.let { book ->
        val status = viewModel.statusOf(book, downloadStatuses)
        val isInLibrary = viewModel.isBookInLibrary(book)

        OpdsBookDetailDialog(
            book = book,
            downloadStatus = status,
            isInLibrary = isInLibrary,
            coverAuthHeader = viewModel.authHeaderFor(book.coverUrl),
            onDismiss = { selectedBookId = null },
            onDownloadClick = {
                viewModel.downloadBook(book)
            },
            onOpenInReader = {
                val libraryBook = viewModel.libraryCopyOf(book)
                if (libraryBook != null) {
                    selectedBookId = null
                    onOpenBook(libraryBook)
                }
            }
        )
    }

    if (showAddFeedDialog) {
        AddOpdsFeedDialog(
            onDismiss = {
                showAddFeedDialog = false
                addFeedSeedTitle = ""
                addFeedSeedUrl = ""
            },
            initialTitle = addFeedSeedTitle,
            initialUrl = addFeedSeedUrl,
            onAdd = { title, url, username, password, authToken ->
                viewModel.addCustomFeed(title, url, username, password, authToken)
                showAddFeedDialog = false
                addFeedSeedTitle = ""
                addFeedSeedUrl = ""
            }
        )
    }

    editFeed?.let { source ->
        AddOpdsFeedDialog(
            onDismiss = { editFeedId = null },
            initialTitle = source.title,
            initialUrl = source.url,
            initialUsername = source.username.orEmpty(),
            initialAuthType = when {
                source.username != null -> OpdsAuthType.BASIC
                source.authToken != null -> OpdsAuthType.BEARER
                else -> OpdsAuthType.NONE
            },
            editing = true,
            onAdd = { title, url, username, password, authToken ->
                viewModel.updateCustomFeed(source.id, title, url, username, password, authToken)
                editFeedId = null
            }
        )
    }

    removeCredentialsFor?.let { source ->
        OpdsRemoveCredentialsDialog(
            source = source,
            onConfirm = {
                viewModel.clearCredentials(source.id)
                removeCredentialsForId = null
            },
            onDismiss = { removeCredentialsForId = null }
        )
    }

    deleteFeed?.let { source ->
        OpdsDeleteCatalogDialog(
            source = source,
            onConfirm = {
                viewModel.deleteCustomFeed(source.id)
                deleteFeedId = null
            },
            onDismiss = { deleteFeedId = null }
        )
    }
}

@Composable
private fun OpdsErrorContent(
    message: String,
    searching: Boolean,
    onLeaveSearch: () -> Unit,
    selectedSource: OpdsFeedSource?,
    atRoot: Boolean,
    onEditCatalog: (OpdsFeedSource) -> Unit,
    onRetry: () -> Unit,
    onAddCatalog: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Padding.screen),
        contentAlignment = Alignment.Center
    ) {
        val (detail, statusCode) = remember(message) {
            splitHttpStatus(message)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = stringResource(if (searching) R.string.opds_search_failed else R.string.opds_failed_to_load_catalog),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val action = opdsErrorAction(statusCode, searching, atRoot, hasCatalog = selectedSource != null)
            if (action == OpdsErrorAction.EDIT_SIGN_IN) {
                Button(onClick = { selectedSource?.let(onEditCatalog) }) {
                    Icon(imageVector = Icons.Default.Edit, contentDescription = null)
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.opds_edit_catalog))
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = onRetry) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text(stringResource(R.string.opds_retry))
                    }
                    if (action == OpdsErrorAction.LEAVE_SEARCH) {
                        OutlinedButton(onClick = onLeaveSearch) {
                            Text(stringResource(R.string.opds_back_to_browsing))
                        }
                    } else if (action == OpdsErrorAction.EDIT_ADDRESS) {
                        OutlinedButton(onClick = { selectedSource?.let(onEditCatalog) }) {
                            Icon(imageVector = Icons.Default.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text(stringResource(R.string.opds_edit_catalog))
                        }
                    } else {
                        OutlinedButton(onClick = onAddCatalog) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text(stringResource(R.string.opds_add_catalog))
                        }
                    }
                }
            }
            if (statusCode != null) {
                Text(
                    text = statusCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}
