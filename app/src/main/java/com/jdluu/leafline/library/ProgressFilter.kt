package com.jdluu.leafline.library

import com.jdluu.leafline.sync.ReadingProgressMath

/**
 * Progress ranges offered by the library filter bar. Their names are string
 * resources, looked up in the library UI.
 */
enum class ProgressFilter {
    ALL,
    UNREAD,
    IN_PROGRESS,
    NEAR_FINISH,
    FINISHED;

    fun matches(book: LibraryBook): Boolean {
        if (this == ALL) return true
        val progress = ReadingProgressMath.percentageFromLocator(book.lastLocatorJson)
        val isExplicitFinished = book.readingStatus == ReadingStatus.FINISHED

        return when (this) {
            ALL -> true
            UNREAD -> (progress == null || progress <= 0.1) && !isExplicitFinished
            IN_PROGRESS -> {
                if (isExplicitFinished) false
                else if (progress != null) progress > 0.1 && progress < 99.9
                else book.readingStatus == ReadingStatus.READING
            }
            NEAR_FINISH -> {
                if (isExplicitFinished) false
                else (progress != null && progress >= 75.0 && progress < 99.9)
            }
            FINISHED -> isExplicitFinished || (progress != null && progress >= 99.9)
        }
    }
}
