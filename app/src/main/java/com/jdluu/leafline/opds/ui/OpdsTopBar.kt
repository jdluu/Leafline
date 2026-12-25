package com.jdluu.leafline.opds.ui

import com.jdluu.leafline.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.opds.model.BreadcrumbItem
import com.jdluu.leafline.opds.model.OpdsFeedSource
import com.jdluu.leafline.theme.LeaflineTextField
import com.jdluu.leafline.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpdsTopBar(
    selectedSource: OpdsFeedSource?,
    sources: List<OpdsFeedSource>,
    onSelectSource: (OpdsFeedSource) -> Unit,
    onAddFeedClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onDeleteSource: (String) -> Unit,
    onEditSource: (OpdsFeedSource) -> Unit,
    onRemoveCredentials: (OpdsFeedSource) -> Unit,
    searchQuery: String,
    isSearchActive: Boolean,
    canSearch: Boolean = true,
    onSearchToggle: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit = {},
    onSearchClear: () -> Unit,
    canNavigateBack: Boolean,
    onNavigateBack: () -> Unit
) {
    val switchLabel = stringResource(R.string.opds_top_bar_switch_catalog)
    var showSourceDropdown by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current

    if (selectedSource == null) {
        TopAppBar(
            title = {
                Text(text = stringResource(R.string.opds_top_bar_catalogs))
            },
            actions = {
                IconButton(onClick = onAddFeedClick) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.opds_add_catalog))
                }
            }
        )
        return
    }

    if (isSearchActive) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (searchQuery.isEmpty()) focus.requestFocus() }
        TopAppBar(
            title = {
                LeaflineTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = stringResource(R.string.opds_top_bar_search_catalog),
                    imeAction = ImeAction.Search,
                    keyboardActions = KeyboardActions(onSearch = {
                        onSearchSubmit()
                        keyboardController?.hide()
                    }),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                )
            },
            navigationIcon = {
                IconButton(onClick = onSearchClear) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.opds_top_bar_exit_search)
                    )
                }
            },
            actions = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = onSearchClear) {
                        Icon(imageVector = Icons.Default.Clear, contentDescription = stringResource(R.string.library_clear_search))
                    }
                }
            }
        )
    } else {
        TopAppBar(
            title = {
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable(onClickLabel = switchLabel, role = Role.DropdownList) { showSourceDropdown = true }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = Spacing.xs, vertical = 4.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = selectedSource.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (selectedSource.hasAuth) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = stringResource(R.string.opds_top_bar_authenticated_catalog),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp) // touch-target-ok
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showSourceDropdown,
                        onDismissRequest = { showSourceDropdown = false }
                    ) {
                        sources.forEach { source ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = source.title,
                                                fontWeight = if (source.id == selectedSource.id) FontWeight.Bold else FontWeight.Normal
                                            )
                                            if (source.hasAuth) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = stringResource(R.string.opds_top_bar_authenticated_catalog),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp) // touch-target-ok
                                                )
                                            }
                                        }
                                        source.url.toHttpUrlOrNull()?.host?.let { host ->
                                            Text(
                                                text = host,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                trailingIcon = if (!source.isBuiltIn) {
                                    {
                                        Row {
                                            if (source.hasAuth) {
                                                IconButton(onClick = {
                                                    showSourceDropdown = false
                                                    onRemoveCredentials(source)
                                                }) {
                                                    Icon(
                                                        imageVector = Icons.Default.LockOpen,
                                                        contentDescription = stringResource(R.string.opds_top_bar_remove_stored_credentials)
                                                    )
                                                }
                                            }
                                            IconButton(onClick = {
                                                showSourceDropdown = false
                                                onEditSource(source)
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = stringResource(R.string.opds_edit_named_catalog, source.title)
                                                )
                                            }
                                            IconButton(onClick = {
                                                showSourceDropdown = false
                                                onDeleteSource(source.id)
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = stringResource(R.string.opds_top_bar_delete_custom_feed),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                } else null,
                                onClick = {
                                    showSourceDropdown = false
                                    onSelectSource(source)
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.opds_add_catalog)) },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                            onClick = {
                                showSourceDropdown = false
                                onAddFeedClick()
                            }
                        )
                    }
                }
            },
            navigationIcon = {
                if (canNavigateBack) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.opds_top_bar_back)
                        )
                    }
                }
            },
            actions = {
                if (canSearch) {
                    IconButton(onClick = onSearchToggle) {
                        Icon(imageVector = Icons.Default.Search, contentDescription = stringResource(R.string.opds_top_bar_search_catalog_2))
                    }
                }
                IconButton(onClick = onRefreshClick) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = stringResource(R.string.opds_top_bar_refresh_catalog))
                }
            }
        )
    }
}

@Composable
internal fun OpdsBreadcrumbBar(
    breadcrumbs: List<BreadcrumbItem>,
    onBreadcrumbClick: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        breadcrumbs.forEachIndexed { index, item ->
            val isLast = index == breadcrumbs.lastIndex
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable(enabled = !isLast) { onBreadcrumbClick(index) }
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .wrapContentSize()
                    .padding(horizontal = 4.dp)
            )
            if (!isLast) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(16.dp) // touch-target-ok
                )
            }
        }
    }
}
