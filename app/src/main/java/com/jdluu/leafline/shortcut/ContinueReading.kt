package com.jdluu.leafline.shortcut

import com.jdluu.leafline.library.LibraryBook

data class ContinueReading(
    val title: String,
    val filePath: String
) {
    companion object {
        fun from(book: LibraryBook?): ContinueReading? {
            if (book == null || book.filePath.isBlank()) return null
            return ContinueReading(title = book.title, filePath = book.filePath)
        }
    }
}
