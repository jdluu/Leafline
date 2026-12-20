package com.jdluu.leafline.library.backup

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException

@OptIn(ExperimentalCoroutinesApi::class)
class BackupRestoreRunnerTest {

    private val scope = TestScope(StandardTestDispatcher())

    private fun runner(
        export: suspend (java.io.OutputStream) -> Unit = { it.write("{}".toByteArray()) },
        restore: suspend (java.io.InputStream) -> BackupRestoreSummary = { BackupRestoreSummary(booksMatched = 2) }
    ) = BackupRestoreRunner(scope, export, restore)

    @Test
    fun anExportWritesTheBackupAndReportsIt() = scope.runTest {
        val out = ByteArrayOutputStream()
        val runner = runner()

        runner.exportTo { out }
        assertEquals(BackupRestoreState.Working, runner.state.value)
        advanceUntilIdle()

        assertEquals(BackupRestoreState.Exported, runner.state.value)
        assertEquals("{}", out.toString())
    }

    @Test
    fun aSavedBackupRecordsItsDate() = scope.runTest {
        val saved = mutableListOf<Long>()
        val runner = BackupRestoreRunner(
            scope, { it.write(1) }, { BackupRestoreSummary() }, lastBackupAt = 5L, saveLastBackupAt = { saved += it }, now = { 42L }
        )
        assertEquals(5L, runner.lastBackupAt.value)

        runner.exportTo { ByteArrayOutputStream() }
        advanceUntilIdle()

        assertEquals(42L, runner.lastBackupAt.value)
        assertEquals(listOf(42L), saved)
    }

    @Test
    fun aFailedBackupOrARestoreKeepsTheOldDate() = scope.runTest {
        val saved = mutableListOf<Long>()
        val runner = BackupRestoreRunner(
            scope, { throw java.io.IOException("full") }, { BackupRestoreSummary() }, lastBackupAt = 5L, saveLastBackupAt = { saved += it }, now = { 42L }
        )

        runner.exportTo { ByteArrayOutputStream() }
        advanceUntilIdle()
        runner.restoreFrom { ByteArrayInputStream(ByteArray(0)) }
        advanceUntilIdle()

        assertEquals(5L, runner.lastBackupAt.value)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aRestoreKeepsItsSummary() = scope.runTest {
        val runner = runner()

        runner.restoreFrom { ByteArrayInputStream(ByteArray(0)) }
        advanceUntilIdle()

        val state = runner.state.value
        assertTrue("got $state", state is BackupRestoreState.Restored)
        assertEquals(2, (state as BackupRestoreState.Restored).summary.booksMatched)
    }

    @Test
    fun aFileThatIsNotABackupIsReportedAsSuch() = scope.runTest {
        val problem = NotABackupException()
        val runner = runner(restore = { throw problem })

        runner.restoreFrom { ByteArrayInputStream(ByteArray(0)) }
        advanceUntilIdle()

        assertSame(problem, (runner.state.value as BackupRestoreState.RestoreFailed).error)
    }

    @Test
    fun noPlaceToWriteIsAMissingFile() = scope.runTest {
        val runner = runner()

        runner.exportTo { null }
        advanceUntilIdle()

        val error = (runner.state.value as BackupRestoreState.ExportFailed).error
        assertTrue("got $error", error is FileNotFoundException)
    }

    @Test
    fun closingTheSheetMidRestoreKeepsTheRestoreGoing() = scope.runTest {
        val gate = CompletableDeferred<Unit>()
        var restores = 0
        val runner = runner(restore = {
            restores++
            gate.await()
            BackupRestoreSummary()
        })

        runner.restoreFrom { ByteArrayInputStream(ByteArray(0)) }
        advanceUntilIdle()
        runner.clearResult()
        runner.restoreFrom { ByteArrayInputStream(ByteArray(0)) }
        assertEquals(BackupRestoreState.Working, runner.state.value)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, restores)
        assertTrue(runner.state.value is BackupRestoreState.Restored)
        runner.clearResult()
        assertEquals(BackupRestoreState.Idle, runner.state.value)
    }
}
