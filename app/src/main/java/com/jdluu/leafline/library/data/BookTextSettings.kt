package com.jdluu.leafline.library.data

/**
 * How one book is set, when the reader chose to keep it apart from the usual
 * reader settings: type, spacing, margins, columns, and scrolling. Theme and
 * brightness stay shared by every book. A null field leaves the reader's own
 * default in place, as it does in the shared settings.
 */
data class BookTextSettings(
    val fontFamily: String? = null,
    val fontSize: Double? = null,
    val lineHeight: Double? = null,
    val pageMargins: Double? = null,
    val publisherStyles: Boolean? = null,
    val scroll: Boolean? = null,
    val hyphens: Boolean? = null,
    /** A column count by name, such as "AUTO", "ONE", or "TWO". */
    val columnCount: String? = null
)

/** Where each book's own text settings are kept. */
interface BookTextSettingsRepository {
    suspend fun get(bookId: String): BookTextSettings?

    /** Saves [settings] for [bookId], or forgets them when null. */
    suspend fun set(bookId: String, settings: BookTextSettings?)

    suspend fun getAll(): Map<String, BookTextSettings>
}
