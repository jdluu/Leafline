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

/** Where a backup export or restore stands. Held outside the screen, so rotation keeps it. */
sealed interface BackupRestoreState {
    data object Idle : BackupRestoreState
    data object Working : BackupRestoreState
    data object Exported : BackupRestoreState
    /** Not a data class: two restores with the same counts are still two events. */
    class Restored(val summary: BackupRestoreSummary) : BackupRestoreState
    data class ExportFailed(val error: Throwable) : BackupRestoreState
    data class RestoreFailed(val error: Throwable) : BackupRestoreState
}

/**
 * Runs backup exports and restores in [scope], which outlives the settings screen.
 * The work used to run in the sheet's own scope, so rotating the phone mid-export
 * cancelled the write, and any result vanished with the old screen.
 */
class BackupRestoreRunner(
    private val scope: CoroutineScope,
    private val export: suspend (OutputStream) -> Unit,
    private val restore: suspend (InputStream) -> BackupRestoreSummary
) {
    private val _state = MutableStateFlow<BackupRestoreState>(BackupRestoreState.Idle)
    val state: StateFlow<BackupRestoreState> = _state.asStateFlow()

    /** Writes a backup to the stream [open] returns; null means the system gave no place to write. */
    fun exportTo(open: () -> OutputStream?) = launchWork({ BackupRestoreState.ExportFailed(it) }) {
        val stream = open() ?: throw FileNotFoundException("No location to write the backup")
        stream.use { export(it) }
        BackupRestoreState.Exported
    }

    /** Restores the backup in the stream [open] returns; null means the file could not be opened. */
    fun restoreFrom(open: () -> InputStream?) = launchWork({ BackupRestoreState.RestoreFailed(it) }) {
        val stream = open() ?: throw FileNotFoundException("No backup file to read")
        BackupRestoreState.Restored(stream.use { restore(it) })
    }

    /** Forgets a finished result, so the next visit starts clean. Work in progress keeps going. */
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
