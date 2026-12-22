package com.jdluu.leafline.settings

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.runtime.rememberCoroutineScope
import com.jdluu.leafline.export.ReadingListExporter
import com.jdluu.leafline.fileFailureText
import com.jdluu.leafline.launchOrElse
import kotlinx.coroutines.launch
import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jdluu.leafline.export.BookExportData
import com.jdluu.leafline.export.NotesExporter
import com.jdluu.leafline.export.ui.NotesExportSheet
import com.jdluu.leafline.library.backup.BackupRestoreSheet
import com.jdluu.leafline.library.backup.BackupRestoreRunner
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTab(
    appearance: ThemeMode,
    onAppearanceChange: (ThemeMode) -> Unit,
    notesExporter: NotesExporter? = null,
    backupRunner: BackupRestoreRunner? = null,
    readingListExporter: ReadingListExporter? = null,
    scrollState: ScrollState = rememberScrollState(),
    onMessage: (String) -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_settings)) }
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = Spacing.md)
        ) {
            Spacer(Modifier.height(Spacing.xs))
            AppearanceSection(
                appearance = appearance,
                onAppearanceChange = onAppearanceChange
            )
            Spacer(Modifier.height(Spacing.lg))
            SyncSection(onMessage = onMessage)
            Spacer(Modifier.height(Spacing.lg))
            HardcoverSection(onMessage = onMessage)
            Spacer(Modifier.height(Spacing.lg))
            if (notesExporter != null || backupRunner != null || readingListExporter != null) {
                YourDataSection(
                    notesExporter = notesExporter,
                    backupRunner = backupRunner,
                    readingListExporter = readingListExporter,
                    onMessage = onMessage,
                )
                Spacer(Modifier.height(Spacing.lg))
            }
            AboutSection(onMessage = onMessage)
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
internal fun SettingsSectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(bottom = Spacing.xs).semantics { heading() }
    )
}

@Composable
internal fun SettingsRow(
    title: String,
    summary: String?,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(vertical = Spacing.xs)
            .semantics(mergeDescendants = true) {}
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(Spacing.xs))
        trailing()
    }
}

@Composable
private fun YourDataSection(
    notesExporter: NotesExporter?,
    backupRunner: BackupRestoreRunner?,
    readingListExporter: ReadingListExporter?,
    onMessage: (String) -> Unit,
) {
    var showBackupSheet by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionHeading(stringResource(R.string.settings_your_data))
        if (notesExporter != null) {
            ExportNotesRow(notesExporter = notesExporter)
        }
        if (readingListExporter != null) {
            ExportReadingListRow(exporter = readingListExporter, onMessage = onMessage)
        }
        if (backupRunner != null) {
            val lastBackupAt by backupRunner.lastBackupAt.collectAsStateWithLifecycle()
            SettingsRow(
                title = stringResource(R.string.library_top_backup_restore),
                summary = lastBackupAt?.let {
                    stringResource(R.string.settings_last_backed_up, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)))
                } ?: stringResource(R.string.settings_never_backed_up),
                onClick = { showBackupSheet = true },
                trailing = {
                    Icon(
                        imageVector = Icons.Default.SaveAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    }
    if (showBackupSheet && backupRunner != null) {
        BackupRestoreSheet(
            runner = backupRunner,
            onDismiss = { showBackupSheet = false },
        )
    }
}

@Composable
private fun ExportReadingListRow(exporter: ReadingListExporter, onMessage: (String) -> Unit) {
    val resources = LocalResources.current
    val contentResolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ReadingListExporter.MIME_TYPE)
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isSaving = true
        scope.launch {
            try {
                val export = exporter.buildCsv()
                exporter.write(export.csv) { contentResolver.openOutputStream(uri, "wt") }
                onMessage(resources.getQuantityString(R.plurals.settings_reading_list_saved, export.bookCount, export.bookCount))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                onMessage(resources.getString(R.string.settings_reading_list_failed, resources.fileFailureText(error)))
            } finally {
                isSaving = false
            }
        }
    }
    SettingsRow(
        title = stringResource(R.string.settings_export_reading_list),
        summary = if (isSaving) stringResource(R.string.settings_preparing_u2026) else stringResource(R.string.settings_export_reading_list_summary),
        onClick = {
            if (!isSaving) {
                createDocument.launchOrElse(ReadingListExporter.FILE_NAME) { onMessage(resources.getString(R.string.no_files_app)) }
            }
        },
        trailing = {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp), // touch-target-ok: status indicator inside the row's 56dp target
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ListAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun ExportNotesRow(notesExporter: NotesExporter) {
    val stringRes = LocalResources.current
    var batchData by remember { mutableStateOf<List<BookExportData>?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var showExportSheet by rememberSaveable { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }

    LaunchedEffect(showExportSheet) {
        if (!showExportSheet || batchData != null) return@LaunchedEffect
        isLoading = true
        loadFailed = false
        try {
            batchData = notesExporter.getAllExportData(includeEmptyBooks = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
            showExportSheet = false
        } finally {
            isLoading = false
        }
    }

    SettingsRow(
        title = stringResource(R.string.book_detail_export_notes_highlights),
        summary = when {
            isLoading -> stringResource(R.string.settings_preparing_u2026)
            loadFailed ->
                stringRes.getString(R.string.settings_could_not_read_your_notes_tap)
            else -> stringResource(R.string.settings_export_formats_summary)
        },
        onClick = {
            if (!isLoading) showExportSheet = true
        },
        trailing = {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp), // touch-target-ok: status indicator inside the row's 56dp target
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )

    if (showExportSheet && batchData != null) {
        NotesExportSheet(
            notesExporter = notesExporter,
            batchBooksData = batchData,
            onDismiss = {
                showExportSheet = false
                batchData = null
            }
        )
    }
}

@Composable
private fun AboutSection(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val noBrowser = stringResource(R.string.settings_link_no_browser)
    fun open(url: String) {
        try {
            uriHandler.openUri(url)
        } catch (_: IllegalArgumentException) {
            onMessage(noBrowser)
        } catch (_: ActivityNotFoundException) {
            onMessage(noBrowser)
        }
    }
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    } ?: stringResource(R.string.settings_version_unknown)
    var showLicences by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionHeading(stringResource(R.string.settings_about))
        Text(stringResource(R.string.settings_leafline, versionName.toString()), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(R.string.settings_all_reading_data_stays_on_this),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs)
        )
        SettingsRow(
            title = stringResource(R.string.settings_report_problem),
            summary = stringResource(R.string.settings_report_problem_summary),
            onClick = { open(problemReportUrl(versionName, Build.VERSION.RELEASE)) },
            trailing = { OpensBrowserIcon() }
        )
        SettingsRow(
            title = stringResource(R.string.settings_source_code),
            summary = stringResource(R.string.settings_source_code_summary),
            onClick = { open(SOURCE_CODE_URL) },
            trailing = { OpensBrowserIcon() }
        )
        SettingsRow(
            title = stringResource(R.string.settings_open_source_licences),
            summary = stringResource(R.string.settings_open_source_licences_summary),
            onClick = { showLicences = true },
            trailing = {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
    if (showLicences) {
        OpenSourceLicencesSheet(onDismiss = { showLicences = false })
    }
}

@Composable
private fun OpensBrowserIcon() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
