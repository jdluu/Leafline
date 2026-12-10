package com.jdluu.leafline.library

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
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
        addToLibrary = { book -> (book.stableId !in library).also { library += book.stableId } }
    )

    private fun book(id: String) = LibraryBook(stableId = id, title = id, fileHash = "hash-$id")

    @Test
    fun `a book handed over by another app is opened, new or already there`() = runTest {
        val runner = runner()

        runner.importAndOpen("a")
        runner.importAndOpen("a")
        advanceUntilIdle()

        assertEquals(listOf("hash-a", "hash-a"), listOf(runner.toOpen.first(), runner.toOpen.first()))
        assertEquals(ImportMessage.Finished(ImportCounts(added = 1)), runner.messages.first())
        assertEquals(ImportMessage.Finished(ImportCounts(alreadyThere = 1)), runner.messages.first())
    }

    @Test
    fun `a handed-over file that fails is reported, and only handed-over files open`() = runTest {
        val runner = runner(stage = {
            if (it == "x") SafStageResult.Failed("x.epub", StageFailure.NOT_EPUB) else SafStageResult.Imported(book(it))
        })

        runner.importAndOpen("x")
        runner.importFiles(listOf("y"))
        advanceUntilIdle()

        assertEquals(listOf("x.epub"), runner.problems.value.single().failures.map { it.fileName })
        assertEquals(listOf("y"), library)
        // A picked file is never opened either: only importAndOpen asks for that.
        assertNull(withTimeoutOrNull(1_000) { runner.toOpen.first() })
    }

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
        assertEquals(ImportProgress(ImportStage.IMPORTING_BOOKS, 1, 2), runner.progress.value)

        second.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), library)
        assertNull(runner.progress.value)
        assertEquals(ImportMessage.Finished(ImportCounts(added = 2)), runner.messages.first())
    }

    @Test
    fun `a file that fails does not stop the rest`() = runTest {
        val runner = runner(
            scan = { listOf("a", "bad", "c") },
            stage = { if (it == "bad") SafStageResult.Failed("bad.epub", StageFailure.NOT_EPUB) else SafStageResult.Imported(book(it)) }
        )

        runner.importFolder("folder")
        advanceUntilIdle()

        assertEquals(listOf("a", "c"), library)
        val report = ImportReport(
            ImportCounts(added = 2, failed = 1),
            listOf(SafStageResult.Failed("bad.epub", StageFailure.NOT_EPUB))
        )
        assertEquals(listOf(report), runner.problems.value)
    }

    @Test
    fun `problems from two imports wait in order until each is dismissed`() = runTest {
        val runner = runner(stage = { SafStageResult.Failed(it, StageFailure.EMPTY) })

        runner.importFiles(listOf("a"))
        runner.importFiles(listOf("b", "c"))
        advanceUntilIdle()

        assertEquals(listOf(listOf("a"), listOf("b", "c")), runner.problems.value.map { r -> r.failures.map { it.fileName } })
        runner.dismissProblem()
        assertEquals(ImportCounts(failed = 2), runner.problems.value.single().counts)
        runner.dismissProblem()
        assertEquals(emptyList<ImportReport>(), runner.problems.value)
    }

    @Test
    fun `a book the library already has is not counted as imported`() = runTest {
        val runner = runner()

        runner.importFiles(listOf("a", "b", "a"))
        advanceUntilIdle()

        assertEquals(ImportMessage.Finished(ImportCounts(added = 2, alreadyThere = 1)), runner.messages.first())
    }

    @Test
    fun `an empty folder says so`() = runTest {
        val runner = runner()

        runner.importFolder("folder")
        advanceUntilIdle()

        assertEquals(ImportMessage.Finished(ImportCounts()), runner.messages.first())
    }

    @Test
    fun `a folder that cannot be read reports it and clears the progress`() = runTest {
        val runner = runner(scan = { throw SecurityException("no access") })

        runner.importFolder("folder")
        advanceUntilIdle()

        assertEquals(
            ImportMessage.Stopped("Leafline no longer has access to that file or folder. Choose it again."),
            runner.messages.first()
        )
        assertNull(runner.progress.value)
    }
}
