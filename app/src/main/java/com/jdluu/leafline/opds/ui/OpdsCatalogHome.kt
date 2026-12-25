package com.jdluu.leafline.opds.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.R
import com.jdluu.leafline.opds.CatalogShelfKind
import com.jdluu.leafline.opds.NewestShelf
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsNavigationLink
import com.jdluu.leafline.opds.rememberOpdsCoverBitmap
import com.jdluu.leafline.theme.IconSize
import com.jdluu.leafline.theme.Spacing

private val COVER_WIDTH = 104.dp
private const val PLACEHOLDER_COVERS = 4

@Composable
internal fun CatalogSearchField(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Spacing.md)
            .semantics { role = Role.Button }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.opds_home_search),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun NewestShelfRow(
    shelf: NewestShelf,
    authHeaderFor: (String?) -> String?,
    onBookClick: (OpdsBook) -> Unit,
    onSeeAll: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            CatalogHeading(shelf.link.title, Modifier.weight(1f))
            val seeAllLabel = stringResource(R.string.opds_home_see_all_of, shelf.link.title)
            TextButton(onClick = onSeeAll, modifier = Modifier.semantics { contentDescription = seeAllLabel }) {
                Text(stringResource(R.string.opds_home_see_all), modifier = Modifier.clearAndSetSemantics {})
            }
        }
        val width = COVER_WIDTH * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            modifier = Modifier.bleedHorizontally(Spacing.sm)
        ) {
            val books = shelf.books
            if (books == null) {
                items(PLACEHOLDER_COVERS) {
                    Column(Modifier.width(width).clearAndSetSemantics {}) {
                        CoverFrame { }
                        Text("", style = MaterialTheme.typography.labelMedium, minLines = 2, modifier = Modifier.padding(top = Spacing.xs))
                    }
                }
            } else {
                items(books, key = { it.id }) { book ->
                    NewestBook(book, authHeaderFor(book.coverUrl), Modifier.width(width)) { onBookClick(book) }
                }
            }
        }
    }
}

private fun Modifier.bleedHorizontally(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-extra, 0) }
}

@Composable
private fun NewestBook(book: OpdsBook, authHeader: String?, modifier: Modifier, onClick: () -> Unit) {
    val cover = rememberOpdsCoverBitmap(book.coverUrl, authHeader)
    val label = listOfNotNull(book.title, book.author?.takeIf { it.isNotBlank() }).joinToString(", ")
    Column(
        modifier
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick { onClick(); true }
            }
    ) {
        CoverFrame {
            if (cover != null) {
                Image(
                    bitmap = cover.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    book.title,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(Spacing.xs)
                )
            }
        }
        Text(
            book.title,
            style = MaterialTheme.typography.labelMedium,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Spacing.xs)
        )
    }
}

@Composable
private fun CoverFrame(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
internal fun CatalogHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .padding(vertical = Spacing.xs)
            .semantics { heading() }
    )
}

@Composable
internal fun CatalogShelfRow(link: OpdsNavigationLink, showIcon: Boolean, onClick: () -> Unit) {
    val count = link.count?.let { pluralStringResource(R.plurals.opds_feed_shelf_count, it, it) }
    val supporting = listOfNotNull(CatalogShelfKind.usefulSubtitle(link), count).joinToString(" · ")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = Spacing.xs)
    ) {
        if (showIcon) {
            Icon(
                iconOf(CatalogShelfKind.of(link)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(IconSize.medium)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(link.title, style = MaterialTheme.typography.bodyLarge)
            if (supporting.isNotEmpty()) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun iconOf(kind: CatalogShelfKind): ImageVector = when (kind) {
    CatalogShelfKind.ALL -> Icons.AutoMirrored.Filled.LibraryBooks
    CatalogShelfKind.NEWEST -> Icons.Default.Schedule
    CatalogShelfKind.RANDOM -> Icons.Default.Shuffle
    CatalogShelfKind.POPULAR -> Icons.Default.Star
    CatalogShelfKind.AUTHORS -> Icons.Default.People
    CatalogShelfKind.SERIES -> Icons.Default.FormatListNumbered
    CatalogShelfKind.GENRES -> Icons.Default.Category
    CatalogShelfKind.LANGUAGES -> Icons.Default.Language
    CatalogShelfKind.PUBLISHERS -> Icons.Default.Business
    CatalogShelfKind.SMART -> Icons.Default.AutoAwesome
    CatalogShelfKind.SHELVES -> Icons.Default.CollectionsBookmark
    CatalogShelfKind.LIBRARIES -> Icons.Default.LocalLibrary
    CatalogShelfKind.OTHER -> Icons.Default.Folder
}
