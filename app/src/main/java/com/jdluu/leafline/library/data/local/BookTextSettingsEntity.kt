package com.jdluu.leafline.library.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.jdluu.leafline.library.data.BookTextSettings

/** One book's own text settings; a book without a row follows the shared settings. */
@Entity(tableName = "book_text_settings")
data class BookTextSettingsEntity(
    @PrimaryKey val bookStableId: String,
    val fontFamily: String? = null,
    val fontSize: Double? = null,
    val lineHeight: Double? = null,
    val pageMargins: Double? = null,
    val publisherStyles: Boolean? = null,
    val scroll: Boolean? = null,
    val hyphens: Boolean? = null,
    val columnCount: String? = null
) {
    fun toDomain() = BookTextSettings(
        fontFamily = fontFamily,
        fontSize = fontSize,
        lineHeight = lineHeight,
        pageMargins = pageMargins,
        publisherStyles = publisherStyles,
        scroll = scroll,
        hyphens = hyphens,
        columnCount = columnCount
    )

    companion object {
        fun from(bookStableId: String, settings: BookTextSettings) = BookTextSettingsEntity(
            bookStableId = bookStableId,
            fontFamily = settings.fontFamily,
            fontSize = settings.fontSize,
            lineHeight = settings.lineHeight,
            pageMargins = settings.pageMargins,
            publisherStyles = settings.publisherStyles,
            scroll = settings.scroll,
            hyphens = settings.hyphens,
            columnCount = settings.columnCount
        )
    }
}
