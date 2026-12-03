package com.jdluu.leafline.library

import androidx.annotation.StringRes
import com.jdluu.leafline.R

/** The name of each sort order, as shown in the sort sheet. */
@get:StringRes
val LibrarySort.labelRes: Int
    get() = when (this) {
        LibrarySort.RECENT -> R.string.library_sort_date_added
        LibrarySort.RECENTLY_READ -> R.string.library_sort_recently_read
        LibrarySort.TITLE -> R.string.library_sort_title
        LibrarySort.AUTHOR -> R.string.library_sort_author
        LibrarySort.PROGRESS -> R.string.book_detail_progress
        LibrarySort.RATING -> R.string.book_detail_rating
        LibrarySort.SERIES -> R.string.library_sort_series
    }

/** The short chip name of each progress range; five share one row, so they stay short. */
@get:StringRes
val ProgressFilter.labelRes: Int
    get() = when (this) {
        ProgressFilter.ALL -> R.string.progress_filter_all
        ProgressFilter.UNREAD -> R.string.progress_filter_not_started
        ProgressFilter.IN_PROGRESS -> R.string.progress_filter_in_progress
        ProgressFilter.NEAR_FINISH -> R.string.progress_filter_almost_done
        ProgressFilter.FINISHED -> R.string.reading_status_finished
    }

@get:StringRes
val ReadingStatus.labelRes: Int
    get() = when (this) {
        ReadingStatus.UNREAD -> R.string.reading_status_unread
        ReadingStatus.READING -> R.string.reading_status_reading
        ReadingStatus.FINISHED -> R.string.reading_status_finished
    }
