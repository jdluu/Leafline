package com.jdluu.leafline.library

/**
 * Points a library record at a newly imported file without losing anything the reader
 * set. The library cannot tell an edited title from the one a file came with, so the
 * record's own values always win and the file only fills in what is missing.
 */
object ImportedBookReconciler {

    /** The same bytes again: the file has nothing new to say about the book. */
    fun merge(existing: LibraryBook, imported: LibraryBook): LibraryBook? {
        if (existing.fileHash != imported.fileHash) return null

        return existing.copy(
            filePath = imported.filePath,
            coverPath = existing.coverPath ?: imported.coverPath,
            koreaderHash = existing.koreaderHash ?: imported.koreaderHash
        )
    }

    /** A different file of the same publication, such as a re-export from Calibre. */
    fun repoint(existing: LibraryBook, imported: LibraryBook): LibraryBook = existing.copy(
        filePath = imported.filePath,
        fileHash = imported.fileHash,
        // KOReader identifies documents by a hash of the file, so the old hash would
        // sync progress against a file this book no longer uses.
        koreaderHash = imported.koreaderHash,
        coverPath = existing.coverPath ?: imported.coverPath,
        language = existing.language ?: imported.language,
        description = existing.description ?: imported.description,
        publisher = existing.publisher ?: imported.publisher,
        publishedAtEpochMillis = existing.publishedAtEpochMillis ?: imported.publishedAtEpochMillis,
        pageCount = imported.pageCount ?: existing.pageCount,
        series = existing.series ?: imported.series,
        seriesIndex = if (existing.series == null) imported.seriesIndex else existing.seriesIndex
    )
}
