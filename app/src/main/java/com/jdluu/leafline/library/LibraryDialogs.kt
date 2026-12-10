package com.jdluu.leafline.library

import androidx.compose.ui.platform.LocalResources
import com.jdluu.leafline.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.jdluu.leafline.library.data.Collection
import com.jdluu.leafline.theme.LeaflineTextField
import com.jdluu.leafline.theme.Spacing

@Composable
internal fun RenameCollectionDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    nameTaken: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_rename_collection)) },
        text = {
            LeaflineTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = stringResource(R.string.library_collection_name),
                isError = nameTaken,
                supportingText = if (nameTaken) stringResource(R.string.library_collection_name_taken) else null
            )
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = name.isNotBlank() && !nameTaken) { Text(stringResource(R.string.notes_export_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.book_detail_cancel)) }
        }
    )
}

@Composable
internal fun CreateCollectionDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
    nameTaken: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_new_collection)) },
        text = {
            LeaflineTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = stringResource(R.string.library_collection_name),
                isError = nameTaken,
                supportingText = if (nameTaken) stringResource(R.string.library_collection_name_taken) else null
            )
        },
        confirmButton = {
            TextButton(onClick = onCreate, enabled = name.isNotBlank() && !nameTaken) { Text(stringResource(R.string.library_create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.book_detail_cancel)) }
        }
    )
}

@Composable
internal fun BatchDeleteBooksDialog(
    selectedCount: Int,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (selectedCount == 1) R.string.library_delete_book else R.string.library_delete_books))
        },
        text = { Text(pluralStringResource(R.plurals.library_remove_books_confirm, selectedCount, selectedCount)) },
        confirmButton = {
            TextButton(onClick = onConfirmDelete) {
                Text(stringResource(R.string.library_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.book_detail_cancel)) }
        }
    )
}

/** Names every file an import could not add, with the reason for each. */
@Composable
internal fun ImportProblemsDialog(report: ImportReport, onDismiss: () -> Unit) {
    FileProblemsDialog(
        title = stringResource(R.string.library_import_problems),
        summary = LocalResources.current.importSummary(report.counts),
        failures = report.failures,
        onDismiss = onDismiss
    )
}

/** Names each file in [failures] with the reason it was not added, below a one-line [summary]. */
@Composable
internal fun FileProblemsDialog(
    title: String,
    summary: String,
    failures: List<SafStageResult.Failed>,
    onDismiss: () -> Unit
) {
    val stringRes = LocalResources.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                item { Text(summary) }
                items(failures) { failure ->
                    Column {
                        Text(
                            failure.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(stringRes.stageFailure(failure), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_ok)) } }
    )
}

@Composable
internal fun BatchCollectionDialog(
    collections: List<Collection>,
    onSelectCollection: (Collection) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_add_to_collection)) },
        text = {
            LazyColumn {
                items(collections) { collection ->
                    ListItem(
                        headlineContent = { Text(collection.name) },
                        modifier = Modifier.clickable { onSelectCollection(collection) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.book_detail_cancel)) }
        }
    )
}

@Composable
internal fun DeleteBookDialog(
    bookTitle: String,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_delete_book)) },
        text = { Text(stringResource(R.string.library_remove_from_your_library_this_cannot, bookTitle.toString())) },
        confirmButton = {
            TextButton(onClick = onConfirmDelete) {
                Text(stringResource(R.string.library_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.book_detail_cancel)) }
        }
    )
}
