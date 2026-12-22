package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.ReadingAggregate
import com.jdluu.leafline.library.data.ReadingSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class HistoryPeriod {
    WEEK,
    MONTH,
    YEAR,
    ALL_TIME
}

enum class HistoryStep { DAY, MONTH, YEAR }

data class HistoryBook(val stableId: String, val finished: Boolean, val lastReadAtEpochMillis: Long?)

data class HistoryBucket(val start: LocalDate, val aggregate: ReadingAggregate)

data class ReadingHistory(
    val period: HistoryPeriod,
    val step: HistoryStep,
    val total: ReadingAggregate,
    val buckets: List<HistoryBucket>,
    val booksFinished: Int
) {
    companion object {
        const val FINISHED_PROGRESSION = 0.99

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
                val finishedAt = finishedAt(sessionsByBook[book.stableId].orEmpty(), book.lastReadAtEpochMillis)
                    ?: return@count false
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

        fun finishedAt(sessionsForBook: List<ReadingSession>, lastReadAtEpochMillis: Long?): Long? =
            sessionsForBook
                .filter { (it.endProgression ?: 0.0) >= FINISHED_PROGRESSION }
                .minOfOrNull { it.endTimeEpochMillis }
                ?: lastReadAtEpochMillis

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
