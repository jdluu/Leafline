package com.jdluu.leafline.widget

import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.sync.ReadingProgressMath

/** What the continue-reading widget shows: the book read most recently, or nothing. */
data class ContinueReading(
    val title: String,
    val authors: String,
    val percentRead: Int?,
    val coverPath: String?,
    val filePath: String
) {
    companion object {
        /**
         * The widget's book from the most recently read book still in progress, or
         * null when there is none or its file is unknown.
         */
        fun from(book: LibraryBook?): ContinueReading? {
            if (book == null || book.filePath.isBlank()) return null
            return ContinueReading(
                title = book.title,
                authors = book.authors.joinToString(", "),
                percentRead = ReadingProgressMath.roundedPercent(book.lastLocatorJson),
                coverPath = book.coverPath,
                filePath = book.filePath
            )
        }
    }
}
