package com.jdluu.leafline.library.data

data class BookTextSettings(
    val fontFamily: String? = null,
    val fontSize: Double? = null,
    val lineHeight: Double? = null,
    val pageMargins: Double? = null,
    val publisherStyles: Boolean? = null,
    val scroll: Boolean? = null,
    val hyphens: Boolean? = null,
    val columnCount: String? = null
)

interface BookTextSettingsRepository {
    suspend fun get(bookId: String): BookTextSettings?

    suspend fun set(bookId: String, settings: BookTextSettings?)

    suspend fun getAll(): Map<String, BookTextSettings>
}
