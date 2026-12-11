package com.jdluu.leafline.shortcut

import com.jdluu.leafline.library.LibraryBook

/** The book the continue-reading shortcut opens: the one read most recently, or nothing. */
data class ContinueReading(
    val title: String,
    val filePath: String
) {
    companion object {
        /**
         * The shortcut's book from the most recently read book still in progress, or
         * null when there is none or its file is unknown.
         */
        fun from(book: LibraryBook?): ContinueReading? {
            if (book == null || book.filePath.isBlank()) return null
            return ContinueReading(title = book.title, filePath = book.filePath)
        }
    }
}
