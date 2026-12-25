package com.jdluu.leafline.opds.ui

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.R
import com.jdluu.leafline.opds.DownloadBatch
import com.jdluu.leafline.opds.DownloadPlan
import com.jdluu.leafline.opds.QueuedDownload
import com.jdluu.leafline.opds.model.DownloadFailure
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.sheetBelowStatusBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpdsSelectionTopBar(selectedCount: Int, onExit: () -> Unit, onSelectAll: () -> Unit) {
    TopAppBar(
        title = {
            Text(
                stringResource(R.string.library_top_selected_count, selectedCount),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        },
        navigationIcon = {
            IconButton(onClick = onExit) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.library_top_exit_selection))
            }
        },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.library_top_select_or_deselect_all))
            }
        }
    )
}

@Composable
internal fun OpdsSelectionBottomBar(selectedCount: Int, moreToLoad: Boolean, onDownload: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.xs)
        ) {
            if (moreToLoad) {
                Text(
                    text = stringResource(R.string.opds_select_loaded_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.xs)
                )
            }
            Button(
                onClick = onDownload,
                enabled = selectedCount > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    if (selectedCount == 0) {
                        stringResource(R.string.opds_select_books_to_download)
                    } else {
                        pluralStringResource(R.plurals.opds_download_books, selectedCount, selectedCount)
                    }
                )
            }
        }
    }
}

@Composable
internal fun OpdsDownloadStrip(batch: DownloadBatch, waitReason: WaitReason?, onClick: () -> Unit) {
    if (batch.remaining == 0 && batch.failed == 0) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                Text(
                    text = batchText(batch, waitReason),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.opds_downloads_view),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (batch.remaining > 0 && waitReason == null) {
                LinearProgressIndicator(
                    progress = { batch.finished.toFloat() / batch.total },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun batchText(batch: DownloadBatch, waitReason: WaitReason?): String = when {
    batch.remaining == 0 && batch.failed > 0 ->
        pluralStringResource(R.plurals.download_notification_failed, batch.failed, batch.failed)
    batch.remaining == 0 -> stringResource(R.string.opds_downloads_finished)
    waitReason == WaitReason.CONNECTION ->
        pluralStringResource(R.plurals.opds_waiting_for_connection, batch.remaining, batch.remaining)
    waitReason == WaitReason.WIFI ->
        pluralStringResource(R.plurals.opds_waiting_for_wifi, batch.remaining, batch.remaining)
    else -> pluralStringResource(R.plurals.download_notification_progress, batch.total, batch.finished, batch.total)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun OpdsDownloadsSheet(
    downloads: List<QueuedDownload>,
    waitReason: WaitReason?,
    wifiOnly: Boolean,
    notificationsEnabled: Boolean,
    onWifiOnlyChange: (Boolean) -> Unit,
    onTurnOnNotifications: () -> Unit,
    onCancel: (QueuedDownload) -> Unit,
    onCancelAll: () -> Unit,
    onRetryFailed: () -> Unit,
    onClear: () -> Unit,
    onOpen: (bookStableId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val batch = DownloadBatch.of(downloads)
    val listed = remember(downloads) { inListOrder(downloads) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowStatusBar(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = Padding.screen, end = Padding.screen, bottom = Padding.screen),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                Text(
                    stringResource(R.string.opds_downloads),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    if (downloads.isEmpty()) stringResource(R.string.opds_downloads_empty) else batchText(batch, waitReason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.xs)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (batch.failed > 0) {
                        TextButton(onClick = onRetryFailed) { Text(stringResource(R.string.opds_downloads_retry_failed)) }
                    }
                    if (batch.remaining > 0) {
                        TextButton(onClick = onCancelAll) { Text(stringResource(R.string.opds_downloads_cancel_all)) }
                    }
                    if (batch.finished + batch.failed > 0) {
                        TextButton(onClick = onClear) { Text(stringResource(R.string.opds_downloads_clear)) }
                    }
                }
                WifiOnlyRow(wifiOnly, onWifiOnlyChange)
                if (!notificationsEnabled) NotificationsOffRow(onTurnOnNotifications)
            }
            items(listed, key = { it.url }) { download ->
                DownloadRow(download, onCancel = { onCancel(download) }, onOpen = onOpen)
            }
        }
    }
}

internal fun inListOrder(downloads: List<QueuedDownload>): List<QueuedDownload> = downloads.sortedBy {
    when (it.status) {
        is DownloadStatus.Downloading, DownloadStatus.Importing -> 0
        is DownloadStatus.Error -> 1
        DownloadStatus.Waiting, DownloadStatus.Idle -> 2
        is DownloadStatus.Success -> 3
    }
}

@Composable
private fun WifiOnlyRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .padding(vertical = Spacing.xs)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.opds_wifi_only), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.opds_wifi_only_explained),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun NotificationsOffRow(onTurnOn: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
        Text(stringResource(R.string.opds_notifications_off), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.opds_notifications_off_explained),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onTurnOn) { Text(stringResource(R.string.opds_notifications_turn_on)) }
    }
}

@Composable
private fun DownloadRow(download: QueuedDownload, onCancel: () -> Unit, onOpen: (String) -> Unit) {
    val status = download.status
    val open = (status as? DownloadStatus.Success)?.let { done -> { onOpen(done.bookStableId) } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (open != null) {
                    Modifier.clickable(onClickLabel = stringResource(R.string.book_detail_open_book), onClick = open)
                } else {
                    Modifier
                }
            )
            .heightIn(min = 56.dp)
            .padding(vertical = Spacing.xs)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(download.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = listOfNotNull(download.author?.takeIf { it.isNotBlank() }, statusText(status)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (status is DownloadStatus.Error) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            if (status is DownloadStatus.Downloading) {
                LinearProgressIndicator(
                    progress = { status.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.xs)
                )
            }
        }
        if (status.isActive || status is DownloadStatus.Error) {
            IconButton(onClick = onCancel) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(
                        if (status.isActive) R.string.opds_cancel_download_of else R.string.opds_remove_download_of,
                        download.title
                    )
                )
            }
        }
    }
}

@Composable
private fun statusText(status: DownloadStatus): String? = when (status) {
    DownloadStatus.Idle -> null
    DownloadStatus.Waiting -> stringResource(R.string.opds_feed_waiting)
    is DownloadStatus.Downloading ->
        stringResource(R.string.opds_downloading, (status.progressFraction * 100).toInt().toString())
    DownloadStatus.Importing -> stringResource(R.string.opds_feed_importing)
    is DownloadStatus.Success -> stringResource(R.string.book_detail_added)
    is DownloadStatus.Error -> downloadErrorText(status)
}

@Composable
internal fun downloadErrorText(error: DownloadStatus.Error): String = error.message ?: stringResource(
    when (error.reason) {
        DownloadFailure.NO_LINK -> R.string.opds_download_no_link
        DownloadFailure.NOT_EPUB -> R.string.opds_download_not_epub
        DownloadFailure.DRM_PROTECTED -> R.string.opds_download_drm_protected
        DownloadFailure.FAILED -> R.string.opds_download_failed_generic
    }
)

@Composable
internal fun OpdsDownloadConfirmDialog(
    plan: DownloadPlan,
    onWifiOnlyChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.opds_download_books_question, plan.count, plan.count)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                val free = Formatter.formatShortFileSize(context, plan.freeBytes)
                val known = Formatter.formatShortFileSize(context, plan.knownBytes)
                Text(
                    when {
                        plan.knownBytes == 0L -> stringResource(R.string.opds_download_size_unknown, free)
                        plan.unsizedCount > 0 -> stringResource(R.string.opds_download_size_at_least, known, free)
                        else -> stringResource(R.string.opds_download_size, known, free)
                    }
                )
                if (!plan.fits) {
                    Text(stringResource(R.string.opds_download_no_room), color = MaterialTheme.colorScheme.error)
                }
                if (plan.onMeteredNetwork) Text(stringResource(R.string.opds_download_on_mobile_data))
                WifiOnlyRow(plan.wifiOnly, onWifiOnlyChange)
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = plan.fits) { Text(stringResource(R.string.opds_download)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.opds_download_not_now)) }
        }
    )
}

@Composable
internal fun DownloadNotificationDialog(onContinue: () -> Unit, onNotNow: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNotNow,
        title = { Text(stringResource(R.string.opds_notifications_ask_title)) },
        text = {
            Text(
                stringResource(R.string.opds_notifications_ask_body),
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        },
        confirmButton = { Button(onClick = onContinue) { Text(stringResource(R.string.opds_notifications_ask_continue)) } },
        dismissButton = { TextButton(onClick = onNotNow) { Text(stringResource(R.string.opds_download_not_now)) } }
    )
}
