package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.LibraryRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one path every freshly imported EPUB takes into the library, whether it came
 * from the system picker or an OPDS download.
 *
 * - Same bytes as a book already in the library: keep that book's reading state and
 *   point it at the new file.
 * - Same publication identifier in a different file (another edition of the file, a
 *   re-download, a Calibre copy): keep the existing record and its progress, and point
 *   it at the new file and its KOReader hash.
 * - Otherwise: add a new book.
 *
 * When a record moves to a new file, the file it used to point at is handed to
 * [deleteOrphanedFile] once no other book references it, so re-imports do not leave
 * copies behind. Imports are serialized, so two copies of one book imported together
 * cannot both miss the duplicate check.
 *
 * Files are staged before they get here, so a copy this import meant to reuse may have
 * been released since. A record is never pointed at a file that is gone.
 */
class LibraryImportReconciler(
    private val repository: LibraryRepository,
    private val fileExists: (path: String) -> Boolean = { File(it).isFile },
    private val deleteOrphanedFile: (path: String) -> Unit
) {
    private val mutex = Mutex()

    /** Adds or merges [book] and returns the record now stored for it. */
    suspend fun addOrReconcile(book: LibraryBook): LibraryBook = mutex.withLock {
        val sameBytes = repository.getBookByFileHash(book.fileHash)
        if (sameBytes != null) {
            val merged = ImportedBookReconciler.merge(sameBytes, book) ?: sameBytes
            if (!fileExists(merged.filePath)) return@withLock sameBytes
            repository.updateBook(merged)
            releaseIfOrphaned(previousPath = sameBytes.filePath, currentPath = merged.filePath)
            return@withLock merged
        }

        val publicationId = BookIdentity.publicationOf(book.stableId)
        val samePublication = publicationId?.let { id ->
            repository.getAllBooks().first().firstOrNull { candidate ->
                BookIdentity.publicationOf(candidate.stableId) == id
            }
        }
        if (samePublication != null) {
            if (!fileExists(book.filePath)) return@withLock samePublication
            val repointed = ImportedBookReconciler.repoint(samePublication, book)
            repository.updateBook(repointed)
            releaseIfOrphaned(previousPath = samePublication.filePath, currentPath = repointed.filePath)
            return@withLock repointed
        }

        repository.addBook(book)
        book
    }

    private suspend fun releaseIfOrphaned(previousPath: String, currentPath: String) {
        if (previousPath.isBlank() || previousPath == currentPath) return
        if (repository.getBookByFilePath(previousPath) != null) return
        deleteOrphanedFile(previousPath)
    }
}
