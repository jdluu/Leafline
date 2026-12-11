package com.jdluu.leafline.reader.ui

import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.reader.search.BookSearchQuery
import com.jdluu.leafline.reader.search.BookSearchResult
import com.jdluu.leafline.reader.search.BookSearchState
import com.jdluu.leafline.reader.search.BookSearchStatus
import com.jdluu.leafline.reader.search.SearchOptions
import com.jdluu.leafline.theme.LeaflineTextField
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.RecentSearches
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.sheetBelowStatusBar
import kotlinx.coroutines.delay
import androidx.compose.ui.res.pluralStringResource

internal const val SEARCH_DEBOUNCE_MS = 300L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BookSearchSheet(
    state: BookSearchState,
    currentChapterTitle: String? = null,
    currentChapterHref: String? = null,
    recentSearches: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSubmitSearch: (String, SearchOptions) -> Unit,
    onClearSearch: () -> Unit,
    onResultClick: (BookSearchResult) -> Unit,
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {}
) {
    val stringRes = LocalResources.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowStatusBar(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        // Saved so text typed but not yet searched survives a rotation or theme change.
        // The cursor starts after the text, so typing refines the last search.
        var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(state.query.orEmpty().let { TextFieldValue(it, TextRange(it.length)) })
        }
        val query = field.text
        var options by remember { mutableStateOf(state.options) }
        var lastSubmittedQuery by remember { mutableStateOf(state.query) }
        var lastSubmittedOptions by remember { mutableStateOf(state.options) }
        val focusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Padding.screen)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(R.string.book_search_search_in_book),
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.library_filter_bar_close_search))
                }
            }

            LeaflineTextField(
                value = field,
                onValueChange = { field = it },
                placeholder = stringResource(R.string.book_search_find_in_this_book),
                imeAction = ImeAction.Search,
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        val normalized = BookSearchQuery.normalize(query)
                        if (normalized != null) {
                            lastSubmittedQuery = normalized
                            lastSubmittedOptions = options
                            onSubmitSearch(normalized, options)
                        }
                    }
                ),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            field = TextFieldValue("")
                            lastSubmittedQuery = null
                            onClearSearch()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.book_search_clear_search_query))
                        }
                    }
                },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.xs)
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = stringRes.getString(R.string.book_search_search_in_book) }
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }

            // Search options filter chips
            // Wraps rather than scrolls: at large text sizes the last chip ran off the edge.
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                FilterChip(
                    selected = options.caseSensitive,
                    onClick = { options = options.copy(caseSensitive = !options.caseSensitive) },
                    label = { Text(stringResource(R.string.book_search_match_case)) },
                    leadingIcon = if (options.caseSensitive) {
                        { Icon(Icons.Default.Check, contentDescription = null) }
                    } else null
                )
                FilterChip(
                    selected = options.wholeWord,
                    onClick = { options = options.copy(wholeWord = !options.wholeWord) },
                    label = { Text(stringResource(R.string.book_search_whole_word)) },
                    leadingIcon = if (options.wholeWord) {
                        { Icon(Icons.Default.Check, contentDescription = null) }
                    } else null
                )
                if (currentChapterHref != null) {
                    val isChapterScoped = options.chapterHref != null
                    FilterChip(
                        selected = isChapterScoped,
                        onClick = {
                            options = options.copy(
                                chapterHref = if (isChapterScoped) null else currentChapterHref
                            )
                        },
                        label = {
                            Text(
                                if (isChapterScoped && currentChapterTitle != null) {
                                    stringResource(R.string.book_search_chapter, currentChapterTitle.toString())
                                } else {
                                    stringResource(R.string.book_search_this_chapter)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = if (isChapterScoped) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null
                    )
                }
            }

            // Debounced auto search
            LaunchedEffect(query, options) {
                val normalized = BookSearchQuery.normalize(query)
                when {
                    normalized == null -> {
                        lastSubmittedQuery = null
                        lastSubmittedOptions = options
                        onClearSearch()
                    }
                    normalized == lastSubmittedQuery && options == lastSubmittedOptions -> Unit
                    else -> {
                        delay(SEARCH_DEBOUNCE_MS)
                        lastSubmittedQuery = normalized
                        lastSubmittedOptions = options
                        onSubmitSearch(normalized, options)
                    }
                }
            }

            SearchStatusText(state, Modifier.padding(top = 4.dp, bottom = 4.dp))
        }

        if (query.isBlank()) {
            if (recentSearches.isNotEmpty()) {
                RecentSearches(
                    searches = recentSearches,
                    onSearch = { recentQuery ->
                        field = TextFieldValue(recentQuery, TextRange(recentQuery.length))
                        keyboardController?.hide()
                        val normalized = BookSearchQuery.normalize(recentQuery)
                        if (normalized != null) {
                            lastSubmittedQuery = normalized
                            lastSubmittedOptions = options
                            onSubmitSearch(normalized, options)
                        }
                    },
                    onRemove = onRemoveRecentSearch,
                    onClearAll = onClearRecentSearches,
                    modifier = Modifier.weight(1f, fill = false)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Padding.screen),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.book_search_search_across_chapters_footnotes_and_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (state.status is BookSearchStatus.Completed && state.results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(Padding.screen),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp) // touch-target-ok: decorative icon
                    )
                    Text(
                        text = stringResource(R.string.book_search_no_matches_found_for, query.toString()),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Text(
                        text = stringResource(R.string.book_search_check_spelling_or_adjust_search_filters),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                items(state.results, key = { it.id }) { result ->
                    SearchResultRow(result = result, onClick = { onResultClick(result) })
                }
            }
        }
        Spacer(modifier = Modifier.navigationBarsPadding())
        Spacer(modifier = Modifier.height(Spacing.sm))
    }
}

@Composable
internal fun SearchStatusText(state: BookSearchState, modifier: Modifier = Modifier) {
    val stringRes = LocalResources.current
    when (val status = state.status) {
        is BookSearchStatus.Idle -> Unit
        is BookSearchStatus.Searching -> Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.fillMaxWidth()
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 2.dp)
                    .semantics { contentDescription = stringRes.getString(R.string.book_search_searching) }
            )
            // Results stream in page by page on a long book, so say how many have
            // turned up. Not a live region: it changes too often to announce.
            if (state.results.isNotEmpty()) {
                Text(
                    text = pluralStringResource(R.plurals.book_search_match_count_so_far, state.results.size, state.results.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Spacing.sm)
                )
            }
        }
        // With no results the empty state below says so, and announces it, on its own.
        is BookSearchStatus.Completed -> if (status.resultCount > 0) Text(
            text = pluralStringResource(
                if (status.reachedLimit) R.plurals.book_search_match_limit else R.plurals.book_search_match_count,
                status.resultCount,
                status.resultCount
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        is BookSearchStatus.Failed -> Text(
            text = status.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
internal fun SearchResultRow(
    result: BookSearchResult,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClickLabel = stringResource(R.string.book_search_open_search_result), onClick = onClick)
            .semantics(mergeDescendants = true) {}
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Padding.screen, vertical = Padding.compact)
        ) {
            if (!result.sectionTitle.isNullOrBlank()) {
                Text(
                    text = result.sectionTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = searchExcerpt(result),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
internal fun searchExcerpt(result: BookSearchResult): AnnotatedString {
    val highlightBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    val highlightColor = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        append(result.excerptBefore)
        if (result.excerptMatch.isNotEmpty()) {
            withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    color = highlightColor,
                    background = highlightBg
                )
            ) {
                append(result.excerptMatch)
            }
        }
        append(result.excerptAfter)
    }
}
