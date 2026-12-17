package com.jdluu.leafline.library.rescan

import com.jdluu.leafline.runCatchingUnlessCancelled
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.ImportedBookReconciler
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.SafStageResult
import com.jdluu.leafline.library.StageFailure
import java.io.File

class RescanEngine(
    private val loadExisting: suspend (fileHash: String) -> LibraryBook?,
    private val persistAdded: suspend (book: LibraryBook) -> Unit,
    private val persistUpdated: suspend (book: LibraryBook) -> Unit,
    private val lookupByStableId: (suspend (stableId: String) -> LibraryBook?)? = null,
    private val lookupByPublication: (suspend (publication: String) -> LibraryBook?)? = null,
    private val fileExists: (path: String) -> Boolean = { true },
    private val releaseFile: suspend (path: String) -> Unit = {}
) {

    suspend fun reconcile(imported: List<ScannedFile>): RescanCounts {
        var added = 0
        var updated = 0
        var skipped = 0
        val failures = mutableListOf<SafStageResult.Failed>()
        val scannedHashes = imported.filterIsInstance<ScannedFile.Imported>()
            .mapTo(mutableSetOf()) { it.book.fileHash }

        for (file in imported) {
            val book = when (file) {
                is ScannedFile.Failed -> {
                    failures += file.failure
                    continue
                }
                is ScannedFile.Imported -> file.book
            }

            val outcome = runCatchingUnlessCancelled {
                classify(loadExisting(book.fileHash), book, scannedHashes)
            }.getOrElse {
                failures += saveFailure(book)
                continue
            }

            val persisted = when (outcome) {
                is MergeOutcome.Added -> runCatchingUnlessCancelled { persistAdded(outcome.book) }.isSuccess
                is MergeOutcome.Updated -> runCatchingUnlessCancelled { persistUpdated(outcome.book) }.isSuccess
                is MergeOutcome.Replaced -> runCatchingUnlessCancelled { persistUpdated(outcome.book) }.isSuccess
                is MergeOutcome.OtherEdition,
                MergeOutcome.Skipped -> true
            }

            when (outcome) {
                is MergeOutcome.Added -> if (persisted) added++ else failures += saveFailure(book)
                is MergeOutcome.Updated -> if (persisted) updated++ else failures += saveFailure(book)
                is MergeOutcome.Replaced -> if (persisted) updated++ else failures += saveFailure(book)
                is MergeOutcome.OtherEdition,
                MergeOutcome.Skipped -> skipped++
            }

            when {
                outcome is MergeOutcome.Replaced && persisted && outcome.previousPath != outcome.book.filePath ->
                    runCatchingUnlessCancelled { releaseFile(outcome.previousPath) }
                outcome is MergeOutcome.OtherEdition -> runCatchingUnlessCancelled { releaseFile(outcome.unusedPath) }
            }
        }

        return RescanCounts(
            added = added,
            updated = updated,
            skipped = skipped,
            failedFiles = failures.size,
            failures = failures
        )
    }

    private fun saveFailure(book: LibraryBook) =
        SafStageResult.Failed(File(book.filePath).name, StageFailure.SAVE_FAILED)

    private suspend fun classify(
        existing: LibraryBook?,
        imported: LibraryBook,
        scannedHashes: Set<String>
    ): MergeOutcome {
        if (existing != null) {
            val merged = ImportedBookReconciler.merge(existing, imported)
            return when {
                merged == null -> MergeOutcome.Skipped
                else -> {
                    val reconciled = if (fileExists(existing.filePath)) {
                        merged.copy(filePath = existing.filePath)
                    } else {
                        merged
                    }
                    if (reconciled == existing) MergeOutcome.Skipped
                    else MergeOutcome.Updated(reconciled)
                }
            }
        }

        val prior = lookupByStableId?.invoke(imported.stableId)
            ?: BookIdentity.publicationOf(imported.stableId)?.let { lookupByPublication?.invoke(it) }
        if (prior != null) {
            if (prior.fileHash in scannedHashes) return MergeOutcome.OtherEdition(imported.filePath)
            return MergeOutcome.Replaced(
                book = ImportedBookReconciler.repoint(prior, imported),
                previousPath = prior.filePath
            )
        }

        return MergeOutcome.Added(imported)
    }
}
