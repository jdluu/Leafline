package com.jdluu.leafline.hardcover

class HardcoverException(
    message: String,
    val statusCode: Int? = null
) : Exception(message) {

    val isUnauthorized: Boolean get() = statusCode == 401
    val isRateLimited: Boolean get() = statusCode == 429
}

data class HardcoverEdition(
    val bookId: Int,
    val pages: Int?,
    val id: Int? = null
)

data class HardcoverRead(
    val userBookId: Int,
    val openReadId: Int?,
    val edition: HardcoverEdition?,
    val statusId: Int? = null
)

interface HardcoverApi {

    suspend fun userId(token: String): Int

    suspend fun editionByIsbn13(token: String, isbn13: String): HardcoverEdition?

    suspend fun userBookRead(token: String, userId: Int, bookId: Int): HardcoverRead?

    suspend fun insertUserBook(token: String, edition: HardcoverEdition, statusId: Int): HardcoverRead?

    suspend fun updateStatus(token: String, userBookId: Int, statusId: Int)

    suspend fun updateProgress(token: String, userBookReadId: Int, pages: Int)
}
