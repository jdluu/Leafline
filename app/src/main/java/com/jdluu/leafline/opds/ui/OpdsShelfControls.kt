package com.jdluu.leafline.opds.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.R
import com.jdluu.leafline.opds.OpdsBookArrangement
import com.jdluu.leafline.opds.OpdsBookSort
import com.jdluu.leafline.theme.Spacing
import java.text.NumberFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OpdsShelfControls(
    arrangement: OpdsBookArrangement,
    authors: List<String>,
    series: List<String>,
    loadedCount: Int,
    unshownTotal: Int?,
    canLoadMore: Boolean,
    isLoadingAll: Boolean,
    countFormat: NumberFormat,
    onSort: (OpdsBookSort) -> Unit,
    onAuthor: (String?) -> Unit,
    onSeries: (String?) -> Unit,
    onLoadAll: () -> Unit,
    selecting: Boolean,
    onSelect: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            if (!selecting) {
                AssistChip(
                    onClick = onSelect,
                    label = { Text(stringResource(R.string.opds_select)) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Checklist,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp) // touch-target-ok: whole chip is the 48dp target
                        )
                    }
                )
            }
            val sortNames = OpdsBookSort.entries.associateWith { sortName(it) }
            MenuChip(
                label = stringResource(R.string.opds_sort_by, sortNames.getValue(arrangement.sort)),
                selected = arrangement.sort != OpdsBookSort.CATALOG,
                options = OpdsBookSort.entries.map { sortNames.getValue(it) },
                chosen = sortNames.getValue(arrangement.sort),
                anyLabel = null,
                onChoose = { name -> sortNames.entries.firstOrNull { it.value == name }?.key?.let(onSort) }
            )
            if (authors.size > 1 || arrangement.author != null) {
                MenuChip(
                    label = arrangement.author ?: stringResource(R.string.opds_filter_author),
                    selected = arrangement.author != null,
                    options = authors,
                    chosen = arrangement.author,
                    anyLabel = stringResource(R.string.opds_filter_any_author),
                    onChoose = onAuthor
                )
            }
            if (series.size > 1 || arrangement.series != null) {
                MenuChip(
                    label = arrangement.series ?: stringResource(R.string.opds_filter_series),
                    selected = arrangement.series != null,
                    options = series,
                    chosen = arrangement.series,
                    anyLabel = stringResource(R.string.opds_filter_any_series),
                    onChoose = onSeries
                )
            }
        }

        if (isLoadingAll) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp) // touch-target-ok: progress indicator
                )
                Text(
                    text = stringResource(
                        R.string.opds_loading_all,
                        countFormat.format(loadedCount),
                        countFormat.format(unshownTotal ?: loadedCount)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (canLoadMore && unshownTotal != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = stringResource(R.string.opds_arranged_loaded_only, countFormat.format(loadedCount)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onLoadAll,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.opds_load_all, countFormat.format(unshownTotal)))
                }
            }
        }
    }
}

@Composable
private fun sortName(sort: OpdsBookSort): String = stringResource(
    when (sort) {
        OpdsBookSort.CATALOG -> R.string.opds_sort_catalog
        OpdsBookSort.TITLE -> R.string.opds_sort_title
        OpdsBookSort.AUTHOR -> R.string.opds_sort_author
        OpdsBookSort.SERIES -> R.string.opds_sort_series
    }
)

@Composable
private fun MenuChip(
    label: String,
    selected: Boolean,
    options: List<String>,
    chosen: String?,
    anyLabel: String?,
    onChoose: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected,
            onClick = { expanded = true },
            label = { Text(label, maxLines = 1) },
            trailingIcon = {
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp) // touch-target-ok: whole chip is the 48dp target
                )
            }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (anyLabel != null) {
                MenuOption(text = anyLabel, checked = chosen == null) {
                    expanded = false
                    onChoose(null)
                }
            }
            options.forEach { option ->
                MenuOption(text = option, checked = option == chosen) {
                    expanded = false
                    onChoose(option)
                }
            }
        }
    }
}

@Composable
private fun MenuOption(text: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        leadingIcon = {
            if (checked) Icon(Icons.Filled.Check, contentDescription = null)
        },
        modifier = Modifier.heightIn(min = 48.dp)
    )
}
