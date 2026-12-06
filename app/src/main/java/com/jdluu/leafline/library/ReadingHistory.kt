package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.ReadingAggregate
import com.jdluu.leafline.library.data.ReadingSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The span the Insights history looks back over. */
enum class HistoryPeriod {
    /** The last 7 days, one bar per day. */
    WEEK,
    /** The last 30 days, one bar per day. */
    MONTH,
    /** The last 12 months, one bar per month. */
    YEAR,
    /** Every year with reading, one bar per year. */
    ALL_TIME
}

/** How long one bar of the history covers. */
enum class HistoryStep { DAY, MONTH, YEAR }

/** What the history needs to know about a book to count it as finished. */
data class HistoryBook(val stableId: String, val finished: Boolean, val lastReadAtEpochMillis: Long?)

/** One bar: the reading that started within [start] and the following step. */
data class HistoryBucket(val start: LocalDate, val aggregate: ReadingAggregate)

data class ReadingHistory(
    val period: HistoryPeriod,
    val step: HistoryStep,
    val total: ReadingAggregate,
    val buckets: List<HistoryBucket>,
    val booksFinished: Int
) {
    companion object {
        /** A finished book counts as finished when a session first reached the end. */
        const val FINISHED_PROGRESSION = 0.99

        /**
         * Groups [sessions] into the bars of [period], ending today. A session counts
         * on the day it started, as the daily figures do. Books marked finished count
         * once, on the first session that reached the end, or on their last read when
         * no session did (a book marked finished by hand).
         */
        fun build(
            period: HistoryPeriod,
            sessions: List<ReadingSession>,
            books: List<HistoryBook>,
            today: LocalDate,
            zone: ZoneId
        ): ReadingHistory {
            fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

            val step = when (period) {
                HistoryPeriod.WEEK, HistoryPeriod.MONTH -> HistoryStep.DAY
                HistoryPeriod.YEAR -> HistoryStep.MONTH
                HistoryPeriod.ALL_TIME -> HistoryStep.YEAR
            }
            val firstYear = sessions.minOfOrNull { dateOf(it.startTimeEpochMillis).year } ?: today.year
            val starts: List<LocalDate> = when (period) {
                HistoryPeriod.WEEK -> (6 downTo 0).map { today.minusDays(it.toLong()) }
                HistoryPeriod.MONTH -> (29 downTo 0).map { today.minusDays(it.toLong()) }
                HistoryPeriod.YEAR -> (11 downTo 0).map { today.withDayOfMonth(1).minusMonths(it.toLong()) }
                HistoryPeriod.ALL_TIME -> (minOf(firstYear, today.year)..today.year).map { LocalDate.of(it, 1, 1) }
            }
            fun bucketStart(date: LocalDate): LocalDate = when (step) {
                HistoryStep.DAY -> date
                HistoryStep.MONTH -> date.withDayOfMonth(1)
                HistoryStep.YEAR -> date.withDayOfYear(1)
            }
            val rangeStart = starts.first()
            val inRange = sessions.filter {
                val date = dateOf(it.startTimeEpochMillis)
                !date.isBefore(rangeStart) && !date.isAfter(today)
            }
            val byBucket = inRange.groupBy { bucketStart(dateOf(it.startTimeEpochMillis)) }
            val buckets = starts.map { start -> HistoryBucket(start, aggregate(byBucket[start].orEmpty())) }

            val sessionsByBook = sessions.groupBy { it.bookId }
            val booksFinished = books.count { book ->
                if (!book.finished) return@count false
                val reachedEnd = sessionsByBook[book.stableId].orEmpty()
                    .filter { (it.endProgression ?: 0.0) >= FINISHED_PROGRESSION }
                    .minOfOrNull { it.endTimeEpochMillis }
                val finishedAt = reachedEnd ?: book.lastReadAtEpochMillis ?: return@count false
                val date = dateOf(finishedAt)
                !date.isBefore(rangeStart) && !date.isAfter(today)
            }

            return ReadingHistory(
                period = period,
                step = step,
                total = aggregate(inRange),
                buckets = buckets,
                booksFinished = booksFinished
            )
        }

        private fun aggregate(sessions: List<ReadingSession>): ReadingAggregate {
            if (sessions.isEmpty()) return ReadingAggregate.EMPTY
            val duration = sessions.sumOf { it.activeDurationMillis }
            return ReadingAggregate(
                sessionCount = sessions.size,
                activeDurationMillis = duration,
                activeMinutes = duration / 60_000L,
                booksOpened = sessions.mapTo(HashSet()) { it.bookId }.size
            )
        }
    }
}
