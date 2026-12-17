package com.jdluu.leafline.export.ui

import com.jdluu.leafline.launchOrElse
import com.jdluu.leafline.fileFailureText
import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.export.BatchExportResult
import com.jdluu.leafline.export.BookExportData
import com.jdluu.leafline.export.ExportFormat
import com.jdluu.leafline.export.NotesExporter
import com.jdluu.leafline.export.SingleExportResult
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.sheetBelowStatusBar
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesExportSheet(
    notesExporter: NotesExporter,
    singleBookData: BookExportData? = null,
    batchBooksData: List<BookExportData>? = null,
    onDismiss: () -> Unit
) {
    val stringRes = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val isBatch = batchBooksData != null
    val hasNothingToExport = isBatch && batchBooksData.isNullOrEmpty()
    val availableFormats = remember(isBatch) {
        if (isBatch) {
            listOf(
                ExportFormat.VAULT_ZIP,
                ExportFormat.OBSIDIAN_MARKDOWN,
                ExportFormat.READWISE_CSV,
                ExportFormat.STRUCTURED_JSON
            )
        } else {
            listOf(
                ExportFormat.OBSIDIAN_MARKDOWN,
                ExportFormat.READWISE_CSV,
                ExportFormat.STRUCTURED_JSON
            )
        }
    }

    var selectedFormat by rememberSaveable {
        mutableStateOf(if (isBatch) ExportFormat.VAULT_ZIP else ExportFormat.OBSIDIAN_MARKDOWN)
    }

    var singleResult by remember { mutableStateOf<SingleExportResult?>(null) }
    var batchResult by remember { mutableStateOf<BatchExportResult?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(selectedFormat, singleBookData, batchBooksData) {
        if (singleBookData != null) {
            singleResult = notesExporter.exportSingle(singleBookData, selectedFormat)
        } else if (batchBooksData != null) {
            batchResult = notesExporter.exportBatch(batchBooksData, selectedFormat)
        }
    }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri: Uri? ->
        if (uri != null) {
            isExporting = true
            val single = singleResult
            val batch = batchResult
            val resolver = context.applicationContext.contentResolver
            scope.launch {
                try {
                    withContext(NonCancellable) {
                        val stream = resolver.openOutputStream(uri, "wt")
                            ?: throw java.io.FileNotFoundException("The chosen location could not be opened")
                        stream.use { out ->
                            if (single != null) {
                                notesExporter.writeSingleToStream(single, out)
                            } else if (batch != null) {
                                notesExporter.writeBatchToStream(batch, out)
                            }
                        }
                    }
                    snackbarHostState.showSnackbar(stringRes.getString(R.string.notes_export_file_saved_successfully))
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    val reason = stringRes.fileFailureText(e)
                    snackbarHostState.showSnackbar(stringRes.getString(R.string.notes_export_failed_to_save, reason))
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowStatusBar(),
        sheetState = sheetState,
        dragHandle = null
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.surface
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(paddingValues)
                    .padding(Spacing.md)
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBatch) stringResource(R.string.notes_export_export_library_notes) else stringResource(R.string.notes_export_export_book_notes),
                            style = MaterialTheme.typography.titleLarge
                        )
                        val subtitle = if (isBatch) {
                            val booksCount = batchBooksData?.size ?: 0
                            val highlightsCount = batchBooksData?.sumOf { it.annotations.size } ?: 0
                            stringResource(
                                R.string.notes_export_subtitle,
                                pluralStringResource(R.plurals.notes_export_books, booksCount, booksCount),
                                pluralStringResource(R.plurals.notes_export_highlight_count, highlightsCount, highlightsCount)
                            )
                        } else {
                            val title = singleBookData?.book?.title.orEmpty()
                            val count = singleBookData?.annotations?.size ?: 0
                            stringResource(
                                R.string.notes_export_subtitle,
                                title,
                                pluralStringResource(R.plurals.notes_export_highlight_count, count, count)
                            )
                        }
                        if (!hasNothingToExport) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.notes_export_close))
                    }
                }

                Spacer(Modifier.height(Spacing.sm))

                if (hasNothingToExport) {
                    EmptyExportState()
                    return@Column
                }

                Text(
                    text = stringResource(R.string.notes_export_format),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xs))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    availableFormats.forEach { format ->
                        FilterChip(
                            selected = selectedFormat == format,
                            onClick = { selectedFormat = format },
                            label = { Text(format.label) },
                            leadingIcon = if (selectedFormat == format) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp) // touch-target-ok: chip decorative icon
                                    )
                                }
                            } else null
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.md))

                Text(
                    text = stringResource(R.string.notes_export_preview),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xs))

                val previewText = remember(selectedFormat, singleResult, batchResult) {
                    when {
                        singleResult != null -> singleResult!!.content
                        batchResult?.textPayload != null -> batchResult!!.textPayload!!
                        selectedFormat == ExportFormat.VAULT_ZIP -> {
                            val count = batchBooksData?.size ?: 0
                            val hlCount = batchBooksData?.sumOf { it.annotations.size } ?: 0
                            listOf(
                                stringRes.getString(R.string.notes_export_vault_preview_title),
                                stringRes.getQuantityString(R.plurals.notes_export_vault_preview_books, count, count),
                                stringRes.getString(R.string.notes_export_vault_preview_index),
                                stringRes.getQuantityString(R.plurals.notes_export_vault_preview_highlights, hlCount, hlCount)
                            ).joinToString("\n\n")
                        }
                        else -> stringRes.getString(R.string.notes_export_generating_preview)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 220.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(Spacing.sm)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isExporting) {
                    Spacer(Modifier.height(Spacing.sm))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                }

                if (hasNothingToExport) {
                    Spacer(Modifier.height(Spacing.md))
                    return@Column
                }

                Spacer(Modifier.height(Spacing.md))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val copyableText = singleResult?.content ?: batchResult?.textPayload
                    if (copyableText != null) {
                        OutlinedButton(
                            onClick = {
                                notesExporter.copyToClipboard(context, copyableText, stringRes.getString(R.string.notes_export_leafline_notes))
                                scope.launch {
                                    snackbarHostState.showSnackbar(stringRes.getString(R.string.notes_export_copied_to_clipboard))
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp) // touch-target-ok: button decorative icon
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.notes_export_copy))
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (singleResult != null) {
                                notesExporter.shareSingle(context, singleResult!!)
                            } else if (batchResult != null) {
                                notesExporter.shareBatch(context, batchResult!!)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            Icons.Default.IosShare,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp) // touch-target-ok: button decorative icon
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.notes_export_share))
                    }

                    Button(
                        onClick = {
                            val defaultName = singleResult?.filename ?: batchResult?.filename ?: stringRes.getString(R.string.notes_export_notes, selectedFormat.extension.toString())
                            createDocLauncher.launchOrElse(defaultName) {
                                scope.launch { snackbarHostState.showSnackbar(stringRes.getString(R.string.no_files_app)) }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp) // touch-target-ok: button decorative icon
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.notes_export_save))
                    }
                }

                Spacer(Modifier.height(Spacing.md))
            }
        }
    }
}

@Composable
private fun EmptyExportState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.primaryContainer)
        ) {
            Icon(
                imageVector = Icons.Filled.Eco,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp) // touch-target-ok: decorative leaf glyph
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = stringResource(R.string.notes_export_nothing_to_export_yet),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.notes_export_highlights_and_notes_you_add_while),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
