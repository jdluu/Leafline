package com.jdluu.leafline.library

object ImportedBookReconciler {

    fun merge(existing: LibraryBook, imported: LibraryBook): LibraryBook? {
        if (existing.fileHash != imported.fileHash) return null

        return existing.copy(
            filePath = imported.filePath,
            coverPath = existing.coverPath ?: imported.coverPath,
            koreaderHash = existing.koreaderHash ?: imported.koreaderHash
        )
    }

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
