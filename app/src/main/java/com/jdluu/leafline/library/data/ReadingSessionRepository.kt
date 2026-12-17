package com.jdluu.leafline.library.data

import java.time.LocalDate
import java.time.ZoneId

interface ReadingSessionRepository {
    suspend fun recordSession(session: ReadingSession): Long
    suspend fun updateSession(session: ReadingSession): Int
    suspend fun getAllSessions(): List<ReadingSession>
    suspend fun getSessionsForBook(bookId: String): List<ReadingSession>
    suspend fun getAggregate(startEpochMillis: Long, endEpochMillis: Long): ReadingAggregate
    suspend fun getAggregateForBook(bookId: String): ReadingAggregate
    suspend fun getDailyAggregate(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ReadingAggregate
}
