package com.jdluu.leafline.library.backup

import com.jdluu.leafline.library.data.BookTextSettings

data class BookBackup(
    val stableId: String,
    val title: String,
    val authors: List<String>,
    /** Read from backups made before tags became collections; never written now. */
    val tags: List<String> = emptyList(),
    val rating: Int? = null,
    val readingStatus: String? = null,
    val lastLocatorJson: String? = null,
    /** When the saved position was last read; absent in backups from older builds. */
    val lastReadAtEpochMillis: Long? = null,
    val series: String? = null,
    val seriesIndex: Float? = null,
    val koreaderHash: String? = null,
    /** The book's own text settings; absent when it follows the shared ones or in older backups. */
    val textSettings: BookTextSettings? = null
)

data class CollectionBackup(
    val name: String,
    val bookStableIds: List<String> = emptyList()
)

/**
 * One reading session, as it travels in a backup.
 *
 * Identity for de-duplication is the triple (bookStableId, start, end): a session's
 * start and end are recorded once, when the reader stops, so the same session imported
 * twice is byte-identical on those three fields. Its duration and progression are
 * carried but not compared, so a file written by a slightly different build cannot
 * resurrect the same hour twice.
 */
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
    /** The de-duplication key; see the class comment. */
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

/**
 * Non-secret OPDS catalog metadata carried in a backup.
 * Credentials (`username`, `password`, `authToken`) are deliberately excluded, and so are
 * catalogs whose address holds a key. A sign-in written into the address is removed.
 */
data class OpdsFeedBackup(
    val id: String,
    val title: String,
    val url: String,
    val description: String? = null
)

/**
 * Non-secret reader typography and interaction settings carried in a version 4 backup.
 */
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
    /** Only read from older backups: a true value restores as instant page turns. */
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

/**
 * Non-secret app, library, catalog, and reader preferences carried in a version 4 backup.
 * Sync credentials, OAuth tokens, and passwords are never included.
 */
data class BackupPreferences(
    val appearanceMode: String? = null,
    val libraryLayout: String? = null,
    val librarySort: String? = null,
    val librarySortAscending: Boolean? = null,
    val opdsFeeds: List<OpdsFeedBackup> = emptyList(),
    val readerPreferences: ReaderPreferencesBackup? = null
)

/**
 * The backup format this build writes and the newest it can read. Raise it with every
 * field a backup gains, so an older Leafline refuses the file instead of dropping that field.
 */
const val BACKUP_FORMAT_VERSION = 4

data class LibraryBackup(
    val version: Int = BACKUP_FORMAT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0",
    val books: List<BookBackup> = emptyList(),
    val collections: List<CollectionBackup> = emptyList(),
    val bookmarks: List<BookmarkBackup> = emptyList(),
    val annotations: List<AnnotationBackup> = emptyList(),
    /**
     * Per-book Hardcover choices, keyed by stable id, valued "TRACK" or "IGNORE".
     *
     * Added in version 2. A version 1 file simply has no entry here, so restoring an
     * older backup leaves these decisions alone rather than clearing them.
     */
    val hardcoverTracking: Map<String, String> = emptyMap(),
    /**
     * Reading sessions, so statistics survive a move between devices. Added in version
     * 3; a version 1 or 2 file has none and restores as before.
     */
    val readingSessions: List<ReadingSessionBackup> = emptyList(),
    /**
     * Non-secret app/library/reader preferences and catalog definitions. Added in version 4;
     * earlier files leave local preferences untouched.
     */
    val preferences: BackupPreferences? = null
)

data class BackupRestoreSummary(
    val booksMatched: Int = 0,
    val collectionsRestored: Int = 0,
    val bookmarksRestored: Int = 0,
    val annotationsRestored: Int = 0,
    val hardcoverChoicesRestored: Int = 0,
    val readingSessionsRestored: Int = 0,
    val readingSessionsSkipped: Int = 0,
    val preferencesRestored: Boolean = false,
    val opdsFeedsRestored: Int = 0
)
