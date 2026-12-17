package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.LibraryRepository
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LibraryImportReconciler(
    private val repository: LibraryRepository,
    private val fileExists: (path: String) -> Boolean = { File(it).isFile },
    private val deleteOrphanedFile: (path: String) -> Unit
) {
    private val mutex = Mutex()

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
        val samePublication = publicationId?.let { repository.getBookByPublication(it) }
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
