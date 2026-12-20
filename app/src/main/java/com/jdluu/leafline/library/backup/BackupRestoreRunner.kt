package com.jdluu.leafline.library.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream

sealed interface BackupRestoreState {
    data object Idle : BackupRestoreState
    data object Working : BackupRestoreState
    data object Exported : BackupRestoreState
    class Restored(val summary: BackupRestoreSummary) : BackupRestoreState
    data class ExportFailed(val error: Throwable) : BackupRestoreState
    data class RestoreFailed(val error: Throwable) : BackupRestoreState
}

class BackupRestoreRunner(
    private val scope: CoroutineScope,
    private val export: suspend (OutputStream) -> Unit,
    private val restore: suspend (InputStream) -> BackupRestoreSummary,
    lastBackupAt: Long? = null,
    private val saveLastBackupAt: (Long) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis
) {
    private val _state = MutableStateFlow<BackupRestoreState>(BackupRestoreState.Idle)
    val state: StateFlow<BackupRestoreState> = _state.asStateFlow()

    private val _lastBackupAt = MutableStateFlow(lastBackupAt)
    val lastBackupAt: StateFlow<Long?> = _lastBackupAt.asStateFlow()

    fun exportTo(open: () -> OutputStream?) = launchWork({ BackupRestoreState.ExportFailed(it) }) {
        val stream = open() ?: throw FileNotFoundException("No location to write the backup")
        stream.use { export(it) }
        val finishedAt = now()
        saveLastBackupAt(finishedAt)
        _lastBackupAt.value = finishedAt
        BackupRestoreState.Exported
    }

    fun restoreFrom(open: () -> InputStream?) = launchWork({ BackupRestoreState.RestoreFailed(it) }) {
        val stream = open() ?: throw FileNotFoundException("No backup file to read")
        BackupRestoreState.Restored(stream.use { restore(it) })
    }

    fun clearResult() {
        _state.update { if (it == BackupRestoreState.Working) it else BackupRestoreState.Idle }
    }

    private inline fun launchWork(
        crossinline failed: (Throwable) -> BackupRestoreState,
        crossinline work: suspend () -> BackupRestoreState
    ) {
        if (_state.value == BackupRestoreState.Working) return
        _state.value = BackupRestoreState.Working
        scope.launch {
            _state.value = try {
                work()
            } catch (cancelled: CancellationException) {
                _state.value = BackupRestoreState.Idle
                throw cancelled
            } catch (e: Exception) {
                failed(e)
            }
        }
    }
}
