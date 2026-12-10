package com.jdluu.leafline.opds.ui

import com.jdluu.leafline.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.opds.OpdsUiState
import com.jdluu.leafline.opds.OpdsViewModel
import com.jdluu.leafline.opds.model.BreadcrumbItem
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsFeedSource
import com.jdluu.leafline.opds.splitHttpStatus
import com.jdluu.leafline.theme.LeaflineEmptyState
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.RecentSearches
import com.jdluu.leafline.theme.Spacing

/**
 * Seeds the add-feed form from the catalog the reader subscribed to. A 401 can arrive
 * from a sub-feed, but the account belongs to the server, and saving a mid-hierarchy
 * URL as a catalog would leave one that cannot be browsed from its root.
 */
internal fun credentialSeed(
    breadcrumbs: List<BreadcrumbItem>,
    source: OpdsFeedSource
): OpdsFeedSource {
    val root = breadcrumbs.firstOrNull()
    return OpdsFeedSource(
        id = "",
        title = root?.title ?: source.title,
        url = root?.url ?: source.url
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpdsScreen(
    viewModel: OpdsViewModel,
    gridState: LazyGridState = rememberLazyGridState(),
    searchActive: Boolean? = null,
    onSearchActiveChange: ((Boolean) -> Unit)? = null,
    onOpenBook: (LibraryBook) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val feedSources by viewModel.feedSources.collectAsState()
    val selectedSource by viewModel.selectedSource.collectAsState()
    val breadcrumbs by viewModel.breadcrumbs.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val isLoadingNextPage by viewModel.isLoadingNextPage.collectAsState()
    val paginationError by viewModel.paginationError.collectAsState()
    val downloadStatuses by viewModel.downloadStatuses.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current

    var showAddFeedDialog by rememberSaveable { mutableStateOf(false) }
    // Non-null when the dialog should open pre-filled, which is how the 401 screen turns
    // "this catalog needs an account" into something the reader can finish.
    // Only the title and address are kept, so a stored password never enters saved state.
    var addFeedSeedTitle by rememberSaveable { mutableStateOf("") }
    var addFeedSeedUrl by rememberSaveable { mutableStateOf("") }
    // Entities are saved by id and found again in the live feed, so a rotation or theme change
    // keeps the dialog open and a feed that moved on closes it.
    var selectedBookId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedBookForDetails = (uiState as? OpdsUiState.Success)?.feed?.let { feed ->
        (feed.books.asSequence() + feed.groups.asSequence().flatMap { it.books })
            .firstOrNull { it.id == selectedBookId }
    }
    var localSearchActive by rememberSaveable { mutableStateOf(false) }
    val isSearchActive = searchActive ?: localSearchActive
    val setSearchActive: (Boolean) -> Unit = onSearchActiveChange ?: { localSearchActive = it }
    // Non-null while the confirmation for removing a catalog's stored account is open.
    var removeCredentialsForId by rememberSaveable { mutableStateOf<String?>(null) }
    // The catalog being edited, saved by id: its account never enters saved state.
    var editFeedId by rememberSaveable { mutableStateOf<String?>(null) }
    val editFeed = feedSources.firstOrNull { it.id == editFeedId }
    val removeCredentialsFor = feedSources.firstOrNull { it.id == removeCredentialsForId }

    // Intercept hardware back button to navigate backwards in catalog hierarchy
    BackHandler(enabled = breadcrumbs.size > 1) {
        viewModel.navigateBack()
    }
    // An open search closes before Back walks up the catalog or leaves the app.
    BackHandler(enabled = isSearchActive) {
        viewModel.clearSearch()
        setSearchActive(false)
    }

    Scaffold(
        topBar = {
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
                onDeleteSource = { sourceId -> viewModel.deleteCustomFeed(sourceId) },
                onEditSource = { source -> editFeedId = source.id },
                onRemoveCredentials = { source -> removeCredentialsForId = source.id },
                searchQuery = searchQuery,
                isSearchActive = isSearchActive,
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

            if (breadcrumbs.size > 1) {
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
                            breadcrumbs = breadcrumbs,
                            onAddWithCredentials = { seed ->
                                addFeedSeedTitle = seed.title
                                addFeedSeedUrl = seed.url
                                showAddFeedDialog = true
                            },
                            // Retrying a failed search searches again rather than reloading the shelf.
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
                            onDownloadClick = { book ->
                                viewModel.downloadBook(
                                    book = book,
                                    onSuccess = {},
                                    onError = {}
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    selectedBookForDetails?.let { book ->
        val status = downloadStatuses[book.id] ?: DownloadStatus.Idle
        val isInLibrary = viewModel.isBookInLibrary(book)

        OpdsBookDetailDialog(
            book = book,
            downloadStatus = status,
            isInLibrary = isInLibrary,
            onDismiss = { selectedBookId = null },
            onDownloadClick = {
                viewModel.downloadBook(
                    book = book,
                    onSuccess = {},
                    onError = {}
                )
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

    // Removing a stored account is its own action: blank fields preserve credentials now,
    // so this is the only path and the reader gets told what happens next.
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
}

@Composable
private fun OpdsErrorContent(
    message: String,
    searching: Boolean,
    onLeaveSearch: () -> Unit,
    selectedSource: OpdsFeedSource?,
    breadcrumbs: List<BreadcrumbItem>,
    onAddWithCredentials: (OpdsFeedSource) -> Unit,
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
                // The 401 sentence the client builds already names the recovery,
                // so echo it rather than inventing a settings screen this app does not have.
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (statusCode == "HTTP 401" && selectedSource != null) {
                // One action, and it carries the failing feed's name and
                // address into the add-feed form so the reader only has
                // to type the account.
                Button(onClick = { onAddWithCredentials(credentialSeed(breadcrumbs, selectedSource)) }) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.opds_add_with_credentials))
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
                    // A failed search leaves the catalog itself working, so the way out is
                    // back to browsing it, not adding another catalog.
                    if (searching) {
                        OutlinedButton(onClick = onLeaveSearch) {
                            Text(stringResource(R.string.opds_back_to_browsing))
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
