package com.jdluu.leafline.library.data

data class ReadingAggregate(
    val sessionCount: Int = 0,
    val activeDurationMillis: Long = 0L,
    val activeMinutes: Long = activeDurationMillis / 60_000L,
    val booksOpened: Int = 0
) {
    companion object {
        val EMPTY = ReadingAggregate(
            sessionCount = 0,
            activeDurationMillis = 0L,
            activeMinutes = 0L,
            booksOpened = 0
        )
    }
}
