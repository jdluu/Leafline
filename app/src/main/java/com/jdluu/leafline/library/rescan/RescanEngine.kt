package com.jdluu.leafline.library.rescan

import com.jdluu.leafline.runCatchingUnlessCancelled
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.ImportedBookReconciler
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.SafStageResult
import com.jdluu.leafline.library.StageFailure
import java.io.File

/**
 * Pure reconciliation of scanned files against existing library books.
 *
 * Classifies each successfully imported file as added, updated, or skipped
 * using [ImportedBookReconciler.merge] semantics so stable identity and
 * reading state survive an unchanged file at a new path. Persistence is
 * injected as suspend lambdas, keeping this core plain-JVM testable.
 *
 * When [lookupByStableId] is provided and a content hash has no persisted
 * match but the imported book's [LibraryBook.stableId] already exists in the
 * library, the existing record is updated in place rather than a duplicate
 * being created.  This prevents identical content found in multiple folders
 * from retargeting one existing record and orphaning its prior file.
 *
 * [releaseFile] is handed every private copy a record no longer uses. It must keep a
 * file that some other record still points at.
 */
class RescanEngine(
    private val loadExisting: suspend (fileHash: String) -> LibraryBook?,
    private val persistAdded: suspend (book: LibraryBook) -> Unit,
    private val persistUpdated: suspend (book: LibraryBook) -> Unit,
    private val lookupByStableId: (suspend (stableId: String) -> LibraryBook?)? = null,
    private val lookupByPublication: (suspend (publication: String) -> LibraryBook?)? = null,
    private val fileExists: (path: String) -> Boolean = { true },
    private val releaseFile: suspend (path: String) -> Unit = {}
) {

    /**
     * Reconciles [imported] files and returns aggregate counts. A failed file
     * or a persistence/lookup error is counted as failed and the batch
     * continues; a single failure never aborts the scan.
     */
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

    /** A book that was read but could not be saved to the library, named by its file. */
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
                    // Same content already exists in the library. Preserve the
                    // existing record's path so an unchanged file found under a
                    // different display name/path never retargets (and orphans)
                    // the file it currently points at. A record whose file has
                    // gone missing is repaired with the copy just scanned.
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

        // No hash match. The same publication may still be in the library under other
        // bytes: the file was replaced, or the folder holds another edition of it. The
        // record keeps one row and one reading position either way.
        val prior = lookupByStableId?.invoke(imported.stableId)
            ?: BookIdentity.publicationOf(imported.stableId)?.let { lookupByPublication?.invoke(it) }
        if (prior != null) {
            // The record's own file is still in the folder, so this is a second edition
            // rather than a replacement. Repointing would flip the book on every rescan.
            if (prior.fileHash in scannedHashes) return MergeOutcome.OtherEdition(imported.filePath)
            return MergeOutcome.Replaced(
                book = ImportedBookReconciler.repoint(prior, imported),
                previousPath = prior.filePath
            )
        }

        return MergeOutcome.Added(imported)
    }
}
