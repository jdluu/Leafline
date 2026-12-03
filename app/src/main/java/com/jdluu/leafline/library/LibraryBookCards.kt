package com.jdluu.leafline.library

import com.jdluu.leafline.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.library.cover.BitmapMemoryCache
import com.jdluu.leafline.library.data.Collection
import com.jdluu.leafline.sync.ReadingProgressMath
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.leaflineTween
import com.jdluu.leafline.theme.rememberReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val COVER_ASPECT_RATIO = 0.7f

/**
 * Grid columns for a window [widthDp] wide at a system [fontScale].
 *
 * A phone fits three covers across, which shows a shelf rather than two posters per
 * screen. Large system text keeps two columns so titles and authors still fit
 * without clipping to an ellipsis.
 */
internal fun libraryGridColumnsForWidth(widthDp: Int, fontScale: Float = 1f): Int {
    val roomy = fontScale <= LARGE_TEXT_FONT_SCALE
    return when {
        widthDp < 360 -> 2
        widthDp < 600 -> if (roomy) 3 else 2
        widthDp < 840 -> if (roomy) 4 else 3
        else -> if (roomy) 5 else 4
    }
}

/** Above this system font scale the grid drops a column so text has room. */
private const val LARGE_TEXT_FONT_SCALE = 1.15f

@Composable
fun rememberLibraryGridColumns(): Int {
    val configuration = LocalConfiguration.current
    return libraryGridColumnsForWidth(configuration.screenWidthDp, configuration.fontScale)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookGridTile(
    book: LibraryBook,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    collections: List<Collection> = emptyList(),
    bookCollectionIds: Set<Long> = emptySet(),
    onAddToCollection: (Long) -> Unit = {},
    onRemoveFromCollection: (Long) -> Unit = {}
) {
    val reduceMotion = rememberReduceMotion()
    var showCollectionPicker by remember { mutableStateOf(false) }
    // The cover is the tile. A card around it added a second rounded frame and a
    // tinted band of padding to every book, which DESIGN.md calls decoration.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClickLabel = if (selectionMode) stringResource(R.string.book_list_row_toggle_selection) else stringResource(R.string.book_detail_open_book),
                onClick = onClick,
                onLongClickLabel = if (selectionMode) stringResource(R.string.book_list_row_toggle_selection) else stringResource(R.string.book_list_row_book_details),
                onLongClick = onLongClick
            )
    ) {
        Column(modifier = Modifier.padding(bottom = Spacing.xs)) {
            val bitmap = rememberCoverBitmap(book.coverPath)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(COVER_ASPECT_RATIO)
                    .clip(MaterialTheme.shapes.medium)
                    .then(
                        if (selectionMode && isSelected) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                        } else {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        }
                    )
            ) {
                Crossfade(
                    targetState = bitmap,
                    animationSpec = leaflineTween(200, reduceMotion),
                    label = "gridCoverCrossfade"
                ) { bmp ->
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CoverPlaceholder(title = book.title)
                    }
                }

                if (book.readingStatus != ReadingStatus.UNREAD) {
                    ReadingStatusPill(
                        status = book.readingStatus,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(Spacing.xs)
                    )
                }
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                else Color.Transparent
                            )
                            .padding(Spacing.xs),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (isSelected) stringResource(R.string.book_list_row_selected) else stringResource(R.string.book_list_row_not_selected),
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(Spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (collections.isNotEmpty()) {
                    IconButton(
                        onClick = { showCollectionPicker = true }
                    ) {
                        Icon(
                            Icons.Default.CollectionsBookmark,
                            contentDescription = stringResource(R.string.library_book_cards_collections_for, book.title.toString()),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp) // touch-target-ok: decorative glyph inside icon button
                        )
                    }
                }
            }
            if (book.authors.isNotEmpty()) {
                Text(
                    text = book.authors.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    // Two lines, like the title: at a large system font scale a single
                    // line clipped real names to initials plus an ellipsis.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            book.formattedSeries()?.let { seriesText ->
                Text(
                    text = seriesText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            if ((book.rating != null && book.rating > 0) || book.tags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (book.rating != null && book.rating > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = Spacing.xs)
                        ) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = "${book.rating} stars",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp) // touch-target-ok: decorative star icon
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "${book.rating}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (book.tags.isNotEmpty()) {
                        Text(
                            text = book.tags.joinToString(" ") { "#$it" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }

    if (showCollectionPicker) {
        BookCollectionPickerSheet(
            bookStableId = book.stableId,
            collections = collections,
            bookCollectionIds = bookCollectionIds,
            onDismiss = { showCollectionPicker = false },
            onAddToCollection = { id ->
                onAddToCollection(id)
                showCollectionPicker = false
            },
            onRemoveFromCollection = { id ->
                onRemoveFromCollection(id)
                showCollectionPicker = false
            }
        )
    }
}

/** Reading status over the cover's corner: a word, not just a color. */
@Composable
private fun ReadingStatusPill(status: ReadingStatus, modifier: Modifier = Modifier) {
    val (container, content) = when (status) {
        ReadingStatus.READING -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        ReadingStatus.FINISHED -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary
        ReadingStatus.UNREAD -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = stringResource(status.labelRes),
        style = MaterialTheme.typography.labelSmall,
        color = content,
        maxLines = 1,
        modifier = modifier
            .background(container, CircleShape)
            .padding(horizontal = Spacing.xs, vertical = 2.dp)
    )
}

@Composable
internal fun CoverPlaceholder(title: String, compact: Boolean = false) {
    if (compact) {
        // A thumbnail is too small for a title; the row beside it already names the book.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(Padding.compact),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun rememberCoverBitmap(path: String?): Bitmap? {
    if (path == null) return null
    val cached = remember(path) { BitmapMemoryCache.get(path) }
    if (cached != null) return cached

    return produceState<Bitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            BitmapMemoryCache.decodeSampledBitmap(path)
        }
    }.value
}

@Composable
internal fun ContinueReadingTile(book: LibraryBook, onClick: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    val progressFraction = ReadingProgressMath.percentageFromLocator(book.lastLocatorJson)
        ?.div(ReadingProgressMath.FULL_PERCENT)
        ?.coerceIn(0.0, 1.0)
        ?.toFloat()
    val progressLabel = ReadingProgressMath.progressLabel(book.lastLocatorJson)

    Card(
        modifier = Modifier
            .width(120.dp)
            .clickable(onClickLabel = stringResource(R.string.library_book_cards_continue_reading), onClick = onClick)
            // Replace, not merge: merging kept the visible title and progress as well,
            // so screen readers announced the book twice.
            .clearAndSetSemantics {
                contentDescription = listOfNotNull(book.title, progressLabel).joinToString(", ")
            }
    ) {
        Column {
            val bitmap = rememberCoverBitmap(book.coverPath)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(COVER_ASPECT_RATIO)
                    .clip(MaterialTheme.shapes.medium)
            ) {
                Crossfade(
                    targetState = bitmap,
                    animationSpec = leaflineTween(200, reduceMotion),
                    label = "continueReadingCoverCrossfade"
                ) { bmp ->
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CoverPlaceholder(title = book.title)
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = book.title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Spacing.xs)
            )
            if (progressFraction != null && progressLabel != null) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xs)
                )
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.xs)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
