package com.jdluu.leafline.library.backup

import com.jdluu.leafline.fileFailureText
import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.leaflineEnterTransition
import com.jdluu.leafline.theme.leaflineExitTransition
import com.jdluu.leafline.theme.rememberReduceMotion
import com.jdluu.leafline.theme.sheetBelowStatusBar
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.res.pluralStringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreSheet(
    backupManager: LibraryBackupManager,
    onDismiss: () -> Unit,
    onBackupRestored: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val stringRes = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    // A failure must not look like the success it replaced, so the card changes with it.
    var statusFailed by remember { mutableStateOf(false) }
    var restoreSummary by remember { mutableStateOf<BackupRestoreSummary?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessing = true
            scope.launch {
                try {
                    // "w" alone keeps the end of a longer file that is being replaced.
                    val stream = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw java.io.FileNotFoundException("The chosen location could not be opened")
                    stream.use { backupManager.exportBackup(it) }
                    statusMessage = stringRes.getString(R.string.backup_restore_library_backup_saved_successfully)
                    statusFailed = false
                    restoreSummary = null
                } catch (e: Exception) {
                    statusMessage = stringRes.getString(R.string.backup_restore_export_failed, stringRes.failureReason(e))
                    statusFailed = true
                } finally {
                    isProcessing = false
                }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessing = true
            scope.launch {
                try {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: throw java.io.FileNotFoundException("The chosen file could not be opened")
                    val summary = stream.use { backupManager.importBackup(it) }
                    restoreSummary = summary
                    onBackupRestored()
                    statusMessage = stringRes.getString(R.string.backup_restore_backup_restored_successfully)
                    statusFailed = false
                } catch (e: NotABackupException) {
                    restoreSummary = null
                    statusMessage = stringRes.getString(R.string.backup_restore_not_a_backup)
                    statusFailed = true
                } catch (e: NewerBackupException) {
                    restoreSummary = null
                    statusMessage = stringRes.getString(R.string.backup_restore_newer_backup)
                    statusFailed = true
                } catch (e: Exception) {
                    statusMessage = stringRes.getString(R.string.backup_restore_restore_failed, stringRes.failureReason(e))
                    statusFailed = true
                } finally {
                    isProcessing = false
                }
            }
        }
    }

    val reduceMotion = rememberReduceMotion()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier.sheetBelowStatusBar()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Without this the last card sits under the gesture bar on gesture-nav devices.
                .navigationBarsPadding()
                .padding(horizontal = Padding.screen, vertical = Spacing.sm)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = stringResource(R.string.backup_restore_library_backup_restore),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(Spacing.xs))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp) // touch-target-ok: decorative icon
                )
                Text(
                    text = stringResource(R.string.backup_restore_100_on_device_and_private_no),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(
                visible = statusMessage != null,
                enter = leaflineEnterTransition(reduceMotion),
                exit = leaflineExitTransition(reduceMotion)
            ) {
                statusMessage?.let { msg ->
                    Spacer(Modifier.height(Spacing.md))
                    val onContainer = if (statusFailed) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (statusFailed) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Icon(
                                imageVector = if (statusFailed) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = onContainer,
                                modifier = Modifier.size(24.dp) // touch-target-ok: decorative feedback icon
                            )
                            Column {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onContainer
                                )
                                restoreSummary?.let { summary ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = buildList {
                                            add(pluralStringResource(R.plurals.backup_summary_books_matched, summary.booksMatched, summary.booksMatched))
                                            add(pluralStringResource(R.plurals.backup_summary_collections_restored, summary.collectionsRestored, summary.collectionsRestored))
                                            add(pluralStringResource(R.plurals.backup_summary_bookmarks, summary.bookmarksRestored, summary.bookmarksRestored))
                                            add(pluralStringResource(R.plurals.backup_summary_highlights, summary.annotationsRestored, summary.annotationsRestored))
                                            // Only mention sessions/preferences when the file
                                            // actually carried them, so older backups stay quiet.
                                            if (summary.readingSessionsRestored > 0) {
                                                add(pluralStringResource(R.plurals.backup_summary_sessions_restored, summary.readingSessionsRestored, summary.readingSessionsRestored))
                                            }
                                            if (summary.opdsFeedsRestored > 0) {
                                                add(pluralStringResource(R.plurals.backup_summary_catalogs_added, summary.opdsFeedsRestored, summary.opdsFeedsRestored))
                                            }
                                            if (summary.preferencesRestored) {
                                                add(stringResource(R.string.backup_summary_settings_restored))
                                            }
                                        }.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(Spacing.md))

            // Export Section
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(Spacing.md)) {
                    Text(
                        text = stringResource(R.string.backup_restore_export_backup),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = stringResource(R.string.backup_restore_save_collections_tags_series_ratings_reading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Button(
                        onClick = {
                            val timeStamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                            createDocumentLauncher.launch("leafline-backup-$timeStamp.json")
                        },
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp) // touch-target-ok: decorative button icon
                        )
                        Spacer(Modifier.size(Spacing.xs)) // touch-target-ok: layout spacing
                        Text(stringResource(R.string.backup_restore_export_to_file))
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            // Restore Section
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(Spacing.md)) {
                    Text(
                        text = stringResource(R.string.backup_restore_restore_from_backup),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = stringResource(R.string.backup_restore_merge_your_tags_shelves_bookmarks_and),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    OutlinedButton(
                        onClick = {
                            openDocumentLauncher.launch(BACKUP_MIME_TYPES)
                        },
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp) // touch-target-ok: decorative button icon
                        )
                        Spacer(Modifier.size(Spacing.xs)) // touch-target-ok: layout spacing
                        Text(stringResource(R.string.backup_restore_restore_from_file))
                    }
                }
            }

            if (isProcessing) {
                Spacer(Modifier.height(Spacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp) // touch-target-ok: progress spinner
                    )
                    Spacer(Modifier.size(Spacing.sm)) // touch-target-ok: layout spacing
                    Text(stringResource(R.string.backup_restore_processing_backup), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(Spacing.lg))
        }
    }
}

// Backups are JSON, but some storage providers label a .json file as plain text or
// as unknown binary, so those stay pickable. Books, images, and the rest stay hidden.
private val BACKUP_MIME_TYPES = arrayOf("application/json", "text/plain", "application/octet-stream")

/** Why a backup or restore failed, in the reader's terms. */
private fun android.content.res.Resources.failureReason(e: Exception): String =
    fileFailureText(e)
