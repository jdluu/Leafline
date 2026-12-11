package com.jdluu.leafline.reader.navigation

import com.jdluu.leafline.reader.ui.labelRes
import com.jdluu.leafline.reader.ui.titleRes
import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.reader.ui.HighlightTintPickerSheet
import com.jdluu.leafline.reader.ui.TocItem
import com.jdluu.leafline.reader.ui.annotationExcerpt
import com.jdluu.leafline.reader.ui.annotationExcerptParts
import com.jdluu.leafline.reader.ui.formatCreatedAt
import com.jdluu.leafline.library.data.Annotation
import com.jdluu.leafline.library.data.Bookmark
import com.jdluu.leafline.library.data.LocatorIdentity
import com.jdluu.leafline.sync.ReadingProgressMath
import com.jdluu.leafline.reader.ui.resolveActiveTocIndex
import com.jdluu.leafline.reader.annotations.HighlightUndoCoordinator
import com.jdluu.leafline.reader.annotations.confirmHighlightDismiss
import com.jdluu.leafline.theme.HIGHLIGHT_TINTS
import com.jdluu.leafline.theme.HighlightTint
import com.jdluu.leafline.theme.LeaflineTextField
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Link
import androidx.compose.ui.res.pluralStringResource
import com.jdluu.leafline.library.percentReadLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderNavigationDrawerContent(
    selectedTab: ReaderNavigationTab,
    onTabSelected: (ReaderNavigationTab) -> Unit,
    // TOC
    tocLinks: List<Pair<Link, Int>>,
    currentChapterHref: String?,
    currentChapterTitle: String? = null,
    onTocClick: (Link) -> Unit,
    // Bookmarks
    bookmarks: List<Bookmark>,
    onBookmarkClick: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    // Highlights
    annotations: List<Annotation>,
    onAnnotationClick: (Annotation) -> Unit,
    onDeleteAnnotation: (Annotation) -> Unit,
    onRestoreAnnotation: (Annotation) -> Unit,
    onEditAnnotation: (Annotation, String?) -> Unit,
    onChangeColor: (Annotation, HighlightTint) -> Unit,
    onExportAnnotations: (List<Annotation>) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        // An open drawer pulls focus into itself, a drawer restored after rotation or a theme
        // change included. In touch mode tabs and rows cannot take it, so it would land on the
        // highlights search field and open the keyboard unasked. Let the pane hold it instead.
        modifier = modifier
            .fillMaxSize()
            .focusTarget()
    ) {
        // Scrollable rather than fixed: a fixed row splits the width three ways and
        // ellipsises the longest label ("Bookma…"). Tabs now size to their text.
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab.ordinal,
            edgePadding = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            ReaderNavigationTab.entries.forEach { tab ->
                Tab(
                    selected = selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    text = {
                        // Counts live inside each pane; appending them to the title only
                        // widened the labels.
                        Text(
                            text = stringResource(tab.titleRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            ReaderNavigationTab.CONTENTS -> {
                TocTabContent(
                    tocLinks = tocLinks,
                    currentChapterHref = currentChapterHref,
                    currentChapterTitle = currentChapterTitle,
                    onTocClick = onTocClick,
                    modifier = Modifier.weight(1f)
                )
            }
            ReaderNavigationTab.BOOKMARKS -> {
                BookmarkTabContent(
                    bookmarks = bookmarks,
                    onBookmarkClick = onBookmarkClick,
                    onDeleteBookmark = onDeleteBookmark,
                    modifier = Modifier.weight(1f)
                )
            }
            ReaderNavigationTab.HIGHLIGHTS -> {
                HighlightTabContent(
                    annotations = annotations,
                    onAnnotationClick = onAnnotationClick,
                    onDeleteAnnotation = onDeleteAnnotation,
                    onRestoreAnnotation = onRestoreAnnotation,
                    onEditAnnotation = onEditAnnotation,
                    onChangeColor = onChangeColor,
                    onExportAnnotations = onExportAnnotations,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TocTabContent(
    tocLinks: List<Pair<Link, Int>>,
    currentChapterHref: String?,
    currentChapterTitle: String?,
    onTocClick: (Link) -> Unit,
    modifier: Modifier = Modifier
) {
    val tocListState = rememberLazyListState()
    val activeTocIndex = remember(tocLinks, currentChapterHref, currentChapterTitle) {
        resolveActiveTocIndex(
            tocLinks.map { (link, _) -> link.href.toString() to link.title },
            currentChapterHref,
            currentChapterTitle
        )
    }
    val activeTocKey = remember(tocLinks, activeTocIndex) {
        tocLinks.getOrNull(activeTocIndex)?.let { (link, _) -> tocLinkKey(link) }
    }
    var collapsedTocKeys by remember { mutableStateOf(setOf<String>()) }
    val allParentKeys = remember(tocLinks) {
        tocLinks.filter { (link, _) -> link.children.isNotEmpty() }
            .map { (link, _) -> tocLinkKey(link) }
            .toSet()
    }
    val hasNestedTocItems = allParentKeys.isNotEmpty()

    LaunchedEffect(activeTocIndex) {
        if (activeTocIndex >= 0) {
            val ancestors = findAncestorKeysForIndex(tocLinks, activeTocIndex)
            if (ancestors.any { it in collapsedTocKeys }) {
                collapsedTocKeys = collapsedTocKeys - ancestors
            }
        }
    }

    val visibleTocLinks = remember(tocLinks, collapsedTocKeys) {
        filterVisibleTocLinks(tocLinks, collapsedTocKeys)
    }

    LaunchedEffect(activeTocIndex) {
        if (activeTocIndex >= 0) {
            val visibleIndex = visibleTocLinks.indexOfFirst { (link, _) ->
                tocLinkKey(link) == activeTocKey
            }
            if (visibleIndex >= 0) {
                tocListState.animateScrollToItem(visibleIndex)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Padding.screen, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.reader_navigation_drawer_sections),
                    style = MaterialTheme.typography.titleMedium
                )
                if (tocLinks.isNotEmpty()) {
                    Text(
                        text = pluralStringResource(R.plurals.reader_navigation_drawer_section_count, tocLinks.size, tocLinks.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (hasNestedTocItems) {
                TextButton(
                    onClick = {
                        collapsedTocKeys = if (collapsedTocKeys.isEmpty()) {
                            allParentKeys
                        } else {
                            emptySet()
                        }
                    }
                ) {
                    Text(if (collapsedTocKeys.isEmpty()) stringResource(R.string.reader_navigation_drawer_collapse_all) else stringResource(R.string.reader_navigation_drawer_expand_all))
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = Padding.screen),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Spacer(modifier = Modifier.height(4.dp))

        if (tocLinks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Padding.screen),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.reader_navigation_drawer_no_table_of_contents_available),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val tocItemKeys = remember(visibleTocLinks) { uniqueTocItemKeys(visibleTocLinks.map { it.first }) }
            LazyColumn(state = tocListState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = visibleTocLinks,
                    key = { index, _ -> tocItemKeys[index] }
                ) { _, (link, depth) ->
                    val key = tocLinkKey(link)
                    val isCurrent = key == activeTocKey
                    val hasChildren = link.children.isNotEmpty()
                    val isExpanded = hasChildren && key !in collapsedTocKeys
                    TocItem(
                        link = link,
                        depth = depth,
                        isCurrent = isCurrent,
                        hasChildren = hasChildren,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            collapsedTocKeys = if (isExpanded) {
                                collapsedTocKeys + key
                            } else {
                                collapsedTocKeys - key
                            }
                        },
                        onClick = { onTocClick(link) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarkTabContent(
    bookmarks: List<Bookmark>,
    onBookmarkClick: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    modifier: Modifier = Modifier
) {
    val stringRes = LocalResources.current
    if (bookmarks.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(Padding.screen),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(Spacing.lg)
            ) {
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp) // touch-target-ok: decorative empty state icon
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = stringResource(R.string.reader_navigation_drawer_no_bookmarks_yet),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.reader_navigation_drawer_add_bookmarks_while_reading_to_quickly),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(modifier = modifier.fillMaxSize()) {
            item {
                Text(
                    text = pluralStringResource(R.plurals.reader_navigation_drawer_bookmark_count, bookmarks.size, bookmarks.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Padding.screen, vertical = Spacing.xs)
                )
            }
            items(bookmarks, key = { it.id }) { bookmark ->
                SwipeToDismissBox(
                    state = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                onDeleteBookmark(bookmark)
                                true
                            } else {
                                false
                            }
                        }
                    ),
                    enableDismissFromStartToEnd = false,
                    backgroundContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.errorContainer),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(end = Spacing.md)
                            )
                        }
                    }
                ) {
                    val progressLabel = ReadingProgressMath.roundedPercent(bookmark.locatorJson)?.let { percentReadLabel(it, LocalResources.current) }
                    val title = bookmark.label
                        ?: LocatorIdentity.displayTitle(bookmark.locatorJson)
                        ?: stringResource(R.string.reader_navigation_drawer_bookmark)

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(
                                onClickLabel = stringResource(R.string.reader_navigation_drawer_open_bookmark),
                                onClick = { onBookmarkClick(bookmark) }
                            )
                            .semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction(stringRes.getString(R.string.reader_navigation_drawer_delete_bookmark)) {
                                        onDeleteBookmark(bookmark)
                                        true
                                    }
                                )
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Padding.screen, vertical = Padding.compact)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = buildString {
                                    if (progressLabel != null) {
                                        append(progressLabel)
                                        append(" • ")
                                    }
                                    append(formatCreatedAt(bookmark.createdAt))
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteBookmark(bookmark) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.reader_navigation_drawer_delete_bookmark_2, title.toString()),
                                    tint = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HighlightTabContent(
    annotations: List<Annotation>,
    onAnnotationClick: (Annotation) -> Unit,
    onDeleteAnnotation: (Annotation) -> Unit,
    onRestoreAnnotation: (Annotation) -> Unit,
    onEditAnnotation: (Annotation, String?) -> Unit,
    onChangeColor: (Annotation, HighlightTint) -> Unit,
    onExportAnnotations: (List<Annotation>) -> Unit,
    modifier: Modifier = Modifier,
    excerptFor: (Annotation) -> String = { annotationExcerpt(it) }
) {
    val stringRes = LocalResources.current
    // Saved, so a rotation or theme change mid-note keeps the dialog and what was typed.
    // Annotations are saved by id and looked up again in the live list.
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTint by remember { mutableStateOf<HighlightTint?>(null) }
    var editDialogAnnotationId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editNoteText by rememberSaveable { mutableStateOf("") }
    var colorPickerAnnotationId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editDialogAnnotation = editDialogAnnotationId?.let { id -> annotations.firstOrNull { it.id == id } }
    val colorPickerAnnotation = colorPickerAnnotationId?.let { id -> annotations.firstOrNull { it.id == id } }
    val focusRequester = remember { FocusRequester() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val undoCoordinator = remember {
        HighlightUndoCoordinator(
            delete = onDeleteAnnotation,
            restore = onRestoreAnnotation,
            showUndoSnackbar = {
                snackbarHostState.showSnackbar(
                    message = stringRes.getString(R.string.reader_navigation_drawer_highlight_deleted),
                    actionLabel = stringRes.getString(R.string.reader_navigation_drawer_undo)
                )
            }
        )
    }

    val currentTint = selectedTint
    val filteredAnnotations = remember(annotations, searchQuery, currentTint) {
        annotations.filter { annotation ->
            val matchesTint = currentTint == null || annotation.colorHex.equals(currentTint.hex, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                excerptFor(annotation).contains(searchQuery, ignoreCase = true) ||
                (annotation.note?.contains(searchQuery, ignoreCase = true) == true)
            matchesTint && matchesQuery
        }
    }

    // The search, filters and export scroll with the list: pinned, they took over half
    // the drawer at large text sizes and left room for about one highlight.
    val header: @Composable () -> Unit = {
        Column {
            LeaflineTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = stringResource(R.string.reader_navigation_drawer_search_highlights_or_notes),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.library_clear_search))
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Padding.screen, vertical = Spacing.xs)
            )

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Padding.screen, vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                FilterChip(
                    selected = selectedTint == null,
                    onClick = { selectedTint = null },
                    label = { Text(stringResource(R.string.reader_navigation_drawer_all, annotations.size.toString())) }
                )
                HIGHLIGHT_TINTS.forEach { tint ->
                    val count = annotations.count { it.colorHex.equals(tint.hex, ignoreCase = true) }
                    if (count > 0) {
                        FilterChip(
                            selected = selectedTint == tint,
                            onClick = { selectedTint = if (selectedTint == tint) null else tint },
                            label = { Text(stringResource(R.string.reader_tint_with_count, stringResource(tint.labelRes), count.toString())) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp) // touch-target-ok: decorative swatch inside FilterChip
                                        .clip(CircleShape)
                                        .background(tint.swatchColor)
                                )
                            }
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { onExportAnnotations(filteredAnnotations) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Padding.screen, vertical = Spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp) // touch-target-ok: decorative button icon
                )
                Spacer(Modifier.size(Spacing.xs)) // touch-target-ok: layout spacing
                Text(stringResource(R.string.reader_navigation_drawer_export_highlights))
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (annotations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Padding.screen),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(Spacing.lg)
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatColorFill,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp) // touch-target-ok: decorative empty state icon
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        text = stringResource(R.string.reader_navigation_drawer_no_highlights_yet),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = stringResource(R.string.reader_navigation_drawer_select_text_while_reading_to_create),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                item(key = "header") { header() }
                if (filteredAnnotations.isEmpty()) {
                    item(key = "no-matches") {
                        Text(
                            text = stringResource(R.string.reader_navigation_drawer_no_matching_highlights_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Padding.screen)
                        )
                    }
                }
                items(filteredAnnotations, key = { it.id }) { annotation ->
                    SwipeToDismissBox(
                        state = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (confirmHighlightDismiss(value)) {
                                    scope.launch { undoCoordinator.deleteWithUndo(annotation) }
                                    true
                                } else {
                                    false
                                }
                            }
                        ),
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(end = Spacing.md)
                                )
                            }
                        }
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable(
                                    onClickLabel = stringResource(R.string.reader_navigation_drawer_open_highlight),
                                    onClick = { onAnnotationClick(annotation) }
                                )
                                .semantics {
                                    customActions = listOf(
                                        CustomAccessibilityAction(stringRes.getString(R.string.reader_navigation_drawer_delete_highlight)) {
                                            scope.launch { undoCoordinator.deleteWithUndo(annotation) }
                                            true
                                        }
                                    )
                                }
                        ) {
                            val excerpt = excerptFor(annotation)
                            val excerptShort = excerpt.take(30)
                            val details: @Composable () -> Unit = {
                                val context = MaterialTheme.colorScheme.onSurfaceVariant
                                val styledExcerpt = remember(annotation.locatorJson, excerpt, context) {
                                    highlightedExcerpt(annotation, excerpt, context)
                                }
                                Text(
                                    text = styledExcerpt,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!annotation.note.isNullOrBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.reader_navigation_drawer_note, annotation.note.toString()),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = formatCreatedAt(annotation.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val actions: @Composable () -> Unit = {
                                IconButton(
                                    onClick = {
                                        editDialogAnnotationId = annotation.id
                                        editNoteText = annotation.note.orEmpty()
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.reader_navigation_drawer_edit_note_for_highlight, excerptShort.toString())
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        colorPickerAnnotationId = annotation.id
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.FormatColorFill,
                                        contentDescription = stringResource(R.string.reader_navigation_drawer_change_color_for_highlight, excerptShort.toString())
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch { undoCoordinator.deleteWithUndo(annotation) }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.reader_navigation_drawer_delete_highlight_2, excerptShort.toString())
                                    )
                                }
                            }
                            val padding = Modifier.padding(
                                start = Padding.screen,
                                top = Padding.compact,
                                bottom = Padding.compact,
                                end = 4.dp
                            )
                            // At large text sizes three icons beside the excerpt left it a
                            // few words a line, cut off before the highlight; put them below.
                            if (LocalDensity.current.fontScale > STACKED_ACTIONS_FONT_SCALE) {
                                Column(modifier = padding) {
                                    details()
                                    Row(
                                        modifier = Modifier.align(Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) { actions() }
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = padding) {
                                    Column(modifier = Modifier.weight(1f)) { details() }
                                    actions()
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(hostState = snackbarHostState)
    }

    editDialogAnnotation?.let { annotation ->
        AlertDialog(
            onDismissRequest = { editDialogAnnotationId = null },
            title = { Text(stringResource(R.string.reader_navigation_drawer_edit_note)) },
            text = {
                LeaflineTextField(
                    value = editNoteText,
                    onValueChange = { editNoteText = it },
                    label = stringResource(R.string.reader_navigation_drawer_note_2),
                    placeholder = stringResource(R.string.reader_navigation_drawer_add_a_note),
                    imeAction = ImeAction.Done,
                    singleLine = false,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Padding.screen)
                        .focusRequester(focusRequester)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onEditAnnotation(annotation, editNoteText)
                    editDialogAnnotationId = null
                }) { Text(stringResource(R.string.notes_export_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editDialogAnnotationId = null }) { Text(stringResource(R.string.book_detail_cancel)) }
            }
        )
    }

    colorPickerAnnotation?.let { annotation ->
        HighlightTintPickerSheet(
            onDismiss = { colorPickerAnnotationId = null },
            onTintSelected = { tint ->
                onChangeColor(annotation, tint)
                colorPickerAnnotationId = null
            }
        )
    }
}

/**
 * The excerpt with the highlighted words stressed and their quoted context softened, so
 * a one-word highlight reads as that word rather than as the sentence around it.
 */
private fun highlightedExcerpt(annotation: Annotation, excerpt: String, contextColor: Color): AnnotatedString {
    val parts = annotationExcerptParts(annotation)
    val range = parts.highlight?.takeIf { parts.text == excerpt } ?: return AnnotatedString(excerpt)
    return buildAnnotatedString {
        append(excerpt)
        addStyle(SpanStyle(color = contextColor), 0, range.first)
        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), range.first, range.last + 1)
        addStyle(SpanStyle(color = contextColor), range.last + 1, excerpt.length)
    }
}

private const val STACKED_ACTIONS_FONT_SCALE = 1.5f
