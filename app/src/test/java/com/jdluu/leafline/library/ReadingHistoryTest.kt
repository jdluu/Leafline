package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.ReadingSession
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingHistoryTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 6)

    private fun at(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).toInstant(zone).toEpochMilli()

    private fun session(
        book: String,
        date: LocalDate,
        minutes: Long,
        endProgression: Double? = null
    ) = ReadingSession(
        bookId = book,
        startTimeEpochMillis = at(date),
        endTimeEpochMillis = at(date) + minutes * 60_000L,
        activeDurationMillis = minutes * 60_000L,
        endProgression = endProgression
    )

    private fun build(period: HistoryPeriod, sessions: List<ReadingSession>, books: List<HistoryBook> = emptyList()) =
        ReadingHistory.build(period, sessions, books, today, zone)

    @Test
    fun weekHasSevenDailyBarsEndingToday() {
        val history = build(
            HistoryPeriod.WEEK,
            listOf(
                session("a", today, 20),
                session("b", today, 10),
                session("a", today.minusDays(6), 5),
                session("a", today.minusDays(7), 99) // a day too old
            )
        )

        assertEquals(HistoryStep.DAY, history.step)
        assertEquals(7, history.buckets.size)
        assertEquals(today.minusDays(6), history.buckets.first().start)
        assertEquals(today, history.buckets.last().start)
        assertEquals(30L, history.buckets.last().aggregate.activeMinutes)
        assertEquals(2, history.buckets.last().aggregate.booksOpened)
        assertEquals(35L, history.total.activeMinutes)
        assertEquals(3, history.total.sessionCount)
        assertEquals(2, history.total.booksOpened)
    }

    @Test
    fun monthHasThirtyDailyBars() {
        val history = build(HistoryPeriod.MONTH, listOf(session("a", today.minusDays(29), 15)))

        assertEquals(30, history.buckets.size)
        assertEquals(15L, history.buckets.first().aggregate.activeMinutes)
        assertEquals(15L, history.total.activeMinutes)
    }

    @Test
    fun yearHasTwelveMonthlyBarsThatGroupByMonth() {
        val history = build(
            HistoryPeriod.YEAR,
            listOf(
                session("a", LocalDate.of(2026, 1, 3), 10),
                session("a", LocalDate.of(2026, 1, 28), 20),
                session("a", LocalDate.of(2025, 12, 31), 40),
                session("a", LocalDate.of(2025, 11, 30), 99) // before the twelve months
            )
        )

        assertEquals(HistoryStep.MONTH, history.step)
        assertEquals(12, history.buckets.size)
        assertEquals(LocalDate.of(2026, 1, 1), history.buckets.first().start)
        assertEquals(LocalDate.of(2026, 12, 1), history.buckets.last().start)
        assertEquals(30L, history.buckets.first().aggregate.activeMinutes)
        assertEquals(30L, history.total.activeMinutes)
    }

    @Test
    fun allTimeHasOneBarPerYearFromTheFirstSession() {
        val history = build(
            HistoryPeriod.ALL_TIME,
            listOf(
                session("a", LocalDate.of(2024, 5, 1), 60),
                session("b", LocalDate.of(2026, 2, 1), 30)
            )
        )

        assertEquals(HistoryStep.YEAR, history.step)
        assertEquals(listOf(2024, 2025, 2026), history.buckets.map { it.start.year })
        assertEquals(listOf(60L, 0L, 30L), history.buckets.map { it.aggregate.activeMinutes })
        assertEquals(90L, history.total.activeMinutes)
    }

    @Test
    fun allTimeWithNoReadingIsThisYearAlone() {
        val history = build(HistoryPeriod.ALL_TIME, emptyList())

        assertEquals(listOf(2026), history.buckets.map { it.start.year })
        assertEquals(0, history.total.sessionCount)
    }

    @Test
    fun aFinishedBookCountsWhereItFirstReachedTheEnd() {
        val sessions = listOf(
            session("done", LocalDate.of(2025, 6, 1), 30, endProgression = 0.5),
            session("done", LocalDate.of(2025, 6, 9), 30, endProgression = 1.0),
            session("done", today, 5, endProgression = 1.0), // a reread does not move it
            session("open", today, 5, endProgression = 1.0) // reached the end, not marked finished
        )
        val books = listOf(
            HistoryBook("done", finished = true, lastReadAtEpochMillis = at(today)),
            HistoryBook("open", finished = false, lastReadAtEpochMillis = at(today))
        )

        assertEquals(0, build(HistoryPeriod.WEEK, sessions, books).booksFinished)
        assertEquals(1, build(HistoryPeriod.ALL_TIME, sessions, books).booksFinished)
    }

    @Test
    fun aBookMarkedFinishedByHandCountsOnItsLastRead() {
        val books = listOf(HistoryBook("hand", finished = true, lastReadAtEpochMillis = at(today.minusDays(2))))

        assertEquals(1, build(HistoryPeriod.WEEK, emptyList(), books).booksFinished)
        assertEquals(0, build(HistoryPeriod.WEEK, emptyList(), listOf(HistoryBook("x", true, null))).booksFinished)
    }

    @Test
    fun aSessionCountsOnTheDayItStarted() {
        val lateNight = ReadingSession(
            bookId = "a",
            startTimeEpochMillis = at(today.minusDays(1), hour = 23),
            endTimeEpochMillis = at(today, hour = 1),
            activeDurationMillis = 120 * 60_000L
        )

        val history = build(HistoryPeriod.WEEK, listOf(lateNight))

        assertEquals(120L, history.buckets[5].aggregate.activeMinutes)
        assertEquals(0L, history.buckets[6].aggregate.activeMinutes)
    }
}
