package com.jdluu.leafline.export

import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.data.InMemoryBookDataSource
import com.jdluu.leafline.library.data.LibraryRepositoryImpl
import com.jdluu.leafline.library.data.ReadingAggregate
import com.jdluu.leafline.library.data.ReadingSession
import com.jdluu.leafline.library.data.ReadingSessionRepository
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ReadingListExporterTest {

    private class FakeSessions(private val sessions: List<ReadingSession>) : ReadingSessionRepository {
        override suspend fun recordSession(session: ReadingSession): Long = 0
        override suspend fun updateSession(session: ReadingSession): Int = 0
        override suspend fun getAllSessions(): List<ReadingSession> = sessions
        override suspend fun getSessionsForBook(bookId: String) = sessions.filter { it.bookId == bookId }
        override suspend fun getAggregate(startEpochMillis: Long, endEpochMillis: Long) = ReadingAggregate.EMPTY
        override suspend fun getAggregateForBook(bookId: String) = ReadingAggregate.EMPTY
        override suspend fun getDailyAggregate(date: LocalDate, zoneId: ZoneId) = ReadingAggregate.EMPTY
    }

    private fun millis(date: LocalDate) = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun exportsEveryBookSortedByTitleWithFinishDateFromSessions() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = LibraryRepositoryImpl(InMemoryBookDataSource(), ioDispatcher = dispatcher)
        repository.addBook(LibraryBook(stableId = "hash:b", title = "Dracula", readingStatus = ReadingStatus.UNREAD))
        repository.addBook(
            LibraryBook(
                stableId = "hash:a",
                title = "Alice",
                readingStatus = ReadingStatus.FINISHED,
                lastReadAtEpochMillis = millis(LocalDate.of(2026, 12, 15)),
            )
        )
        val sessions = listOf(
            ReadingSession(bookId = "hash:a", startTimeEpochMillis = 0, endTimeEpochMillis = millis(LocalDate.of(2026, 12, 10)), activeDurationMillis = 1, endProgression = 0.995),
            ReadingSession(bookId = "hash:a", startTimeEpochMillis = 0, endTimeEpochMillis = millis(LocalDate.of(2026, 12, 3)), activeDurationMillis = 1, endProgression = 0.5),
        )
        val exporter = ReadingListExporter(repository, FakeSessions(sessions), zone = { ZoneOffset.UTC }, ioDispatcher = dispatcher)

        val export = exporter.buildCsv()

        assertEquals(2, export.bookCount)
        val rows = export.csv.split("\r\n").filter { it.isNotEmpty() }
        assert(rows[1].startsWith(",Alice,")) { rows[1] }
        assert(rows[1].contains(",2026/12/10,")) { rows[1] }
        assert(rows[2].startsWith(",Dracula,")) { rows[2] }

        val out = ByteArrayOutputStream()
        exporter.write(export.csv) { out }
        assertEquals(export.csv, out.toString(Charsets.UTF_8))
    }
}
