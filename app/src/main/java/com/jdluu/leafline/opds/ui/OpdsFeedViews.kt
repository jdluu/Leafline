package com.jdluu.leafline.opds.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.jdluu.leafline.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.opds.OpdsViewModel
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedResult
import com.jdluu.leafline.opds.model.OpdsNavigationLink
import com.jdluu.leafline.opds.rememberOpdsCoverBitmap
import com.jdluu.leafline.opds.OpdsBookArrangement
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing

private const val COVER_ASPECT_RATIO = 1f / 1.5f
private const val UNSELECTABLE_ALPHA = 0.5f

@Composable
internal fun FeedContentView(
    feed: OpdsFeedResult,
    viewModel: OpdsViewModel,
    downloadStatuses: Map<String, DownloadStatus>,
    gridState: LazyGridState = rememberLazyGridState(),
    isLoadingNextPage: Boolean = false,
    paginationError: String? = null,
    onLoadMoreClick: () -> Unit = {},
    onSubfeedClick: (OpdsNavigationLink) -> Unit,
    onBookClick: (OpdsBook) -> Unit,
    onDownloadClick: (OpdsBook) -> Unit,
    selection: Map<String, OpdsBook>? = null
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val columns = when {
        screenWidth < 600 -> 2
        screenWidth < 840 -> 3
        else -> 4
    }

    val navigationLinks = feed.navigationLinks.filterNot { it.href == feed.feedUrl }
    val countFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    val arrangement by viewModel.arrangement.collectAsState()
    val isLoadingAll by viewModel.isLoadingAll.collectAsState()
    val shownBooks = remember(feed.books, arrangement) { arrangement.apply(feed.books) }
    val authors = remember(feed.books) { OpdsBookArrangement.authors(feed.books) }
    val series = remember(feed.books) { OpdsBookArrangement.series(feed.books) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        contentPadding = PaddingValues(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.fillMaxSize()
    ) {
        if (navigationLinks.isNotEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                Text(
                    text = stringResource(R.string.opds_feed_categories_shelves),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() }
                )
            }
            items(
                items = navigationLinks,
                span = { GridItemSpan(columns) }
            ) { navLink ->
                OpdsShelfRow(navLink = navLink, onClick = { onSubfeedClick(navLink) })
            }
        }

        if (feed.books.isNotEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                Text(
                    text = feed.unshownTotal?.let { total ->
                        stringResource(R.string.opds_feed_books_of_total, countFormat.format(feed.books.size), countFormat.format(total))
                    } ?: stringResource(R.string.opds_feed_books, countFormat.format(feed.books.size)),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = Spacing.xs)
                )
            }

            if (feed.books.size > 1) {
                item(span = { GridItemSpan(columns) }) {
                    OpdsShelfControls(
                        arrangement = arrangement,
                        authors = authors,
                        series = series,
                        loadedCount = feed.books.size,
                        unshownTotal = feed.unshownTotal,
                        canLoadMore = !feed.nextPageUrl.isNullOrBlank(),
                        isLoadingAll = isLoadingAll,
                        countFormat = countFormat,
                        onSort = viewModel::setSort,
                        onAuthor = viewModel::filterByAuthor,
                        onSeries = viewModel::filterBySeries,
                        onLoadAll = viewModel::loadAll,
                        selecting = selection != null,
                        onSelect = viewModel::startSelecting
                    )
                }
            }

            if (shownBooks.isEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.opds_no_loaded_book_matches),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        TextButton(
                            onClick = {
                                viewModel.filterByAuthor(null)
                                viewModel.filterBySeries(null)
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.opds_clear_filters))
                        }
                    }
                }
            }

            items(shownBooks, key = { it.id }) { book ->
                val status = viewModel.statusOf(book, downloadStatuses)
                val isInLibrary = viewModel.isBookInLibrary(book)

                OpdsBookTile(
                    book = book,
                    downloadStatus = status,
                    isInLibrary = isInLibrary,
                    authHeader = viewModel.authHeaderFor(book.coverUrl),
                    onClick = { onBookClick(book) },
                    onDownloadClick = { onDownloadClick(book) },
                    selecting = selection != null,
                    selected = selection?.containsKey(book.downloadUrl) == true,
                    selectable = !isInLibrary && !status.isActive && !book.downloadUrl.isNullOrBlank(),
                    onToggle = { viewModel.toggleSelected(book) }
                )
            }
        }

        feed.groups.forEach { group ->
            if (group.books.isNotEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = Spacing.sm)
                    )
                }

                items(group.books, key = { "${group.title}_${it.id}" }) { book ->
                    val status = viewModel.statusOf(book, downloadStatuses)
                    val isInLibrary = viewModel.isBookInLibrary(book)

                    OpdsBookTile(
                        book = book,
                        downloadStatus = status,
                        isInLibrary = isInLibrary,
                        authHeader = viewModel.authHeaderFor(book.coverUrl),
                        onClick = { onBookClick(book) },
                        onDownloadClick = { onDownloadClick(book) },
                        selecting = selection != null,
                        selected = selection?.containsKey(book.downloadUrl) == true,
                        selectable = !isInLibrary && !status.isActive && !book.downloadUrl.isNullOrBlank(),
                        onToggle = { viewModel.toggleSelected(book) }
                    )
                }
            }
        }

        if (!feed.nextPageUrl.isNullOrBlank()) {
            item(span = { GridItemSpan(columns) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    if (!paginationError.isNullOrBlank()) {
                        Text(
                            text = paginationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (isLoadingNextPage) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            modifier = Modifier.padding(vertical = Spacing.sm)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp) // touch-target-ok: progress indicator
                            )
                            Text(
                                text = stringResource(R.string.opds_feed_loading_more_books),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onLoadMoreClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(if (paginationError != null) stringResource(R.string.opds_feed_retry_loading_more) else if (feed.books.isEmpty()) stringResource(R.string.opds_feed_load_more) else stringResource(R.string.opds_feed_load_more_books))
                        }
                    }
                }
            }
        }

        if (feed.books.isEmpty() && feed.groups.isEmpty() && navigationLinks.isEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Padding.screen),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(48.dp) // touch-target-ok
                        )
                        Text(
                            text = stringResource(R.string.opds_feed_no_books_found_in_this_section),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpdsBookTile(
    book: OpdsBook,
    downloadStatus: DownloadStatus,
    isInLibrary: Boolean,
    authHeader: String? = null,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    selecting: Boolean,
    selected: Boolean,
    selectable: Boolean,
    onToggle: () -> Unit
) {
    Card(
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (selecting && !selectable) UNSELECTABLE_ALPHA else 1f)
            .then(
                if (selecting) {
                    Modifier.heightIn(min = 48.dp).toggleable(
                        value = selected,
                        enabled = selectable,
                        role = Role.Checkbox,
                        onValueChange = { onToggle() }
                    )
                } else {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClickLabel = stringResource(R.string.book_list_row_select),
                        onLongClick = if (selectable) onToggle else null
                    )
                }
            )
    ) {
        Column(modifier = Modifier.padding(Spacing.xs)) {
            val coverBitmap = rememberOpdsCoverBitmap(book.coverUrl, authHeader)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(COVER_ASPECT_RATIO)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(Spacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(32.dp) // touch-target-ok
                        )
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (selecting && selectable) {
                    Icon(
                        imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(Spacing.xs)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }

                if (isInLibrary) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(Spacing.xs),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        SurfaceBadge(label = stringResource(R.string.opds_feed_in_library), color = MaterialTheme.colorScheme.primaryContainer)
                    }
                }
            }

            Spacer(modifier = Modifier.height(Spacing.xs))

            Text(
                text = book.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (!book.author.isNullOrBlank()) {
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            book.formattedSeries()?.let { seriesLine ->
                Text(
                    text = seriesLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            when (downloadStatus) {
                is DownloadStatus.Downloading -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LinearProgressIndicator(
                            progress = { downloadStatus.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(R.string.opds_feed_downloading, ((downloadStatus.progressFraction * 100).toInt()).toString()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                is DownloadStatus.Importing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp)) // touch-target-ok
                        Text(
                            text = stringResource(R.string.opds_feed_importing),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                is DownloadStatus.Success -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp) // touch-target-ok
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.book_detail_added),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                DownloadStatus.Waiting -> {
                    Text(
                        text = stringResource(R.string.opds_feed_waiting),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is DownloadStatus.Error -> {
                    Text(
                        text = stringResource(R.string.opds_feed_download_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (selecting) return@Column
                    val retryLabel = stringResource(R.string.opds_feed_retry_download_of, book.title)
                    OutlinedButton(
                        onClick = onDownloadClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = retryLabel },
                        contentPadding = PaddingValues(horizontal = Spacing.xs, vertical = 4.dp)
                    ) {
                        Text(
                            stringResource(R.string.opds_feed_try_again),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.clearAndSetSemantics {}
                        )
                    }
                }
                DownloadStatus.Idle -> {
                    if (selecting) {
                        Spacer(modifier = Modifier.height(48.dp))
                    } else if (!isInLibrary && !book.downloadUrl.isNullOrBlank()) {
                        val getLabel = if (book.author.isNullOrBlank()) {
                            stringResource(R.string.opds_feed_get_epub_for, book.title)
                        } else {
                            stringResource(R.string.opds_feed_get_epub_for_by, book.title, book.author)
                        }
                        OutlinedButton(
                            onClick = onDownloadClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = getLabel },
                            contentPadding = PaddingValues(horizontal = Spacing.xs, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp) // touch-target-ok
                            )
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text(
                                stringResource(R.string.opds_feed_get_epub),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurfaceBadge(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(color)
            .padding(horizontal = Spacing.xs, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun OpdsShelfRow(navLink: OpdsNavigationLink, onClick: () -> Unit) {
    val countText = navLink.count?.let {
        pluralStringResource(R.plurals.opds_feed_shelf_count, it, it)
    }
    val supporting = listOfNotNull(navLink.subtitle?.takeIf { it.isNotBlank() }, countText)
        .joinToString(" · ")
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp) // touch-target-ok
            )
            Spacer(Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = navLink.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (supporting.isNotEmpty()) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
