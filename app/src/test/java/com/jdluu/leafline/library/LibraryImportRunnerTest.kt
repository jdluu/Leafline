package com.jdluu.leafline.library

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryImportRunnerTest {

    private val library = mutableListOf<String>()

    private fun TestScope.runner(
        scan: suspend (String) -> List<String> = { emptyList() },
        stage: suspend (String) -> SafStageResult = { SafStageResult.Imported(book(it)) }
    ) = LibraryImportRunner(
        scope = this,
        seedOccupied = { mutableMapOf() },
        scanFolder = scan,
        stage = { uri, _ -> stage(uri) },
        addToLibrary = { library += it.stableId }
    )

    private fun book(id: String) = LibraryBook(stableId = id, title = id)

    @Test
    fun `each book joins the library before the next one is copied`() = runTest {
        val second = CompletableDeferred<Unit>()
        val runner = runner(stage = {
            if (it == "b") second.await()
            SafStageResult.Imported(book(it))
        })

        runner.importFiles(listOf("a", "b"))
        testScheduler.runCurrent()

        assertEquals(listOf("a"), library)
        assertEquals(ImportProgress("Importing books…", 1, 2), runner.progress.value)

        second.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), library)
        assertNull(runner.progress.value)
        assertEquals("Imported 2 book(s)", runner.messages.first())
    }

    @Test
    fun `a file that fails does not stop the rest`() = runTest {
        val runner = runner(
            scan = { listOf("a", "bad", "c") },
            stage = { if (it == "bad") SafStageResult.Failed("broken") else SafStageResult.Imported(book(it)) }
        )

        runner.importFolder("folder")
        advanceUntilIdle()

        assertEquals(listOf("a", "c"), library)
        assertEquals("Imported 2 book(s), 1 failed", runner.messages.first())
    }

    @Test
    fun `a single failed file reports its own reason`() = runTest {
        val runner = runner(stage = { SafStageResult.Failed("Empty file cannot be imported") })

        runner.importFiles(listOf("a"))
        advanceUntilIdle()

        assertEquals("Empty file cannot be imported", runner.messages.first())
    }

    @Test
    fun `a folder that cannot be read reports it and clears the progress`() = runTest {
        val runner = runner(scan = { throw SecurityException("no access") })

        runner.importFolder("folder")
        advanceUntilIdle()

        assertEquals("Import failed: no access", runner.messages.first())
        assertNull(runner.progress.value)
    }
}
