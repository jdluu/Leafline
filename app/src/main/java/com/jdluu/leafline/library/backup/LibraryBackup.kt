package com.jdluu.leafline.library.backup

import com.jdluu.leafline.library.data.BookTextSettings

data class BookBackup(
    val stableId: String,
    val title: String,
    val authors: List<String>,
    val tags: List<String> = emptyList(),
    val rating: Int? = null,
    val readingStatus: String? = null,
    val lastLocatorJson: String? = null,
    val lastReadAtEpochMillis: Long? = null,
    val series: String? = null,
    val seriesIndex: Float? = null,
    val koreaderHash: String? = null,
    val textSettings: BookTextSettings? = null
)

data class CollectionBackup(
    val name: String,
    val bookStableIds: List<String> = emptyList()
)

data class ReadingSessionBackup(
    val bookStableId: String,
    val startTimeEpochMillis: Long,
    val endTimeEpochMillis: Long,
    val activeDurationMillis: Long,
    val startProgression: Double? = null,
    val endProgression: Double? = null,
    val startLocatorJson: String? = null,
    val endLocatorJson: String? = null
) {
    val identity: Triple<String, Long, Long>
        get() = Triple(bookStableId, startTimeEpochMillis, endTimeEpochMillis)
}

data class BookmarkBackup(
    val bookStableId: String,
    val locatorJson: String,
    val label: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class AnnotationBackup(
    val bookStableId: String,
    val locatorJson: String,
    val colorHex: String,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class OpdsFeedBackup(
    val id: String,
    val title: String,
    val url: String,
    val description: String? = null
)

data class ReaderPreferencesBackup(
    val theme: String? = null,
    val fontFamily: String? = null,
    val fontSize: Double? = null,
    val lineHeight: Double? = null,
    val pageMargins: Double? = null,
    val publisherStyles: Boolean? = null,
    val scroll: Boolean? = null,
    val hyphens: Boolean? = null,
    val columnCount: String? = null,
    val tapZoneLeft: String? = null,
    val tapZoneCenter: String? = null,
    val tapZoneRight: String? = null,
    val pageTurnAnimation: String? = null,
    val brightness: Float? = null,
    val reduceMotion: Boolean? = null,
    val previewFootnotes: Boolean? = null,
    val keepScreenOn: Boolean? = null,
    val orientation: String? = null,
    val showMinimalHud: Boolean? = null,
    val minimalHudMode: String? = null,
    val hapticFeedback: Boolean? = null,
    val volumeKeyNavigation: Boolean? = null,
    val invertVolumeKeys: Boolean? = null,
    val fullScreen: Boolean? = null,
    val ttsRate: Float? = null
)

data class BackupPreferences(
    val appearanceMode: String? = null,
    val libraryLayout: String? = null,
    val librarySort: String? = null,
    val librarySortAscending: Boolean? = null,
    val opdsFeeds: List<OpdsFeedBackup> = emptyList(),
    val readerPreferences: ReaderPreferencesBackup? = null
)

const val BACKUP_FORMAT_VERSION = 4

data class LibraryBackup(
    val version: Int = BACKUP_FORMAT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0",
    val books: List<BookBackup> = emptyList(),
    val collections: List<CollectionBackup> = emptyList(),
    val bookmarks: List<BookmarkBackup> = emptyList(),
    val annotations: List<AnnotationBackup> = emptyList(),
    val hardcoverTracking: Map<String, String> = emptyMap(),
    val readingSessions: List<ReadingSessionBackup> = emptyList(),
    val preferences: BackupPreferences? = null
)

data class BackupRestoreSummary(
    val booksMatched: Int = 0,
    val booksNotInLibrary: Int = 0,
    val collectionsRestored: Int = 0,
    val bookmarksRestored: Int = 0,
    val annotationsRestored: Int = 0,
    val hardcoverChoicesRestored: Int = 0,
    val readingSessionsRestored: Int = 0,
    val readingSessionsSkipped: Int = 0,
    val preferencesRestored: Boolean = false,
    val opdsFeedsRestored: Int = 0
)
