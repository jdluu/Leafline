package com.jdluu.leafline.sync

import com.jdluu.leafline.library.data.ReadingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingPaceTest {

    private fun session(start: Double?, end: Double?, minutes: Long) = ReadingSession(
        bookId = "b",
        startTimeEpochMillis = 0L,
        endTimeEpochMillis = minutes * 60_000L,
        activeDurationMillis = minutes * 60_000L,
        startProgression = start,
        endProgression = end
    )

    @Test
    fun steadyReadingEstimatesFromPace() {
        // 10% in 60 minutes: the remaining 80% takes 8 hours.
        val pace = ReadingPace.fromSessions(listOf(session(0.10, 0.20, 60)))

        assertEquals("~8h left", pace.remainingLabel(20.0))
    }

    @Test
    fun jumpInsideASessionIsNotReadingSpeed() {
        // 28% in one minute is a jump through the contents, not reading.
        val pace = ReadingPace.fromSessions(listOf(session(0.0, 0.28, 1)))

        assertEquals(ReadingPace.NONE, pace)
        assertNull(pace.remainingLabel(28.0))
    }

    @Test
    fun jumpSessionsAreDroppedButOthersStillCount() {
        val pace = ReadingPace.fromSessions(
            listOf(session(0.0, 0.28, 1), session(0.28, 0.33, 50))
        )

        assertEquals(5.0, pace.progressPercent, 1e-9)
        assertEquals(50L * 60_000L, pace.activeMillis)
    }

    @Test
    fun backwardSessionsCountTimeButNoProgress() {
        val pace = ReadingPace.fromSessions(listOf(session(0.5, 0.4, 10)))

        assertEquals(0.0, pace.progressPercent, 1e-9)
        assertEquals(10L * 60_000L, pace.activeMillis)
    }

    @Test
    fun tooLittleReadingGivesNoEstimate() {
        assertNull(ReadingPace(0.4, 10 * 60_000L).remainingLabel(10.0))
        assertNull(ReadingPace(5.0, 30_000L).remainingLabel(10.0))
    }

    @Test
    fun finishedOrUnknownPositionGivesNoEstimate() {
        val pace = ReadingPace(10.0, 60 * 60_000L)
        assertNull(pace.remainingLabel(100.0))
        assertNull(pace.remainingLabel(null))
    }

    @Test
    fun labelsUseMinutesUnderAnHour() {
        // 1% per minute: 30% left is 30 minutes.
        assertEquals("~30 min left", ReadingPace(10.0, 10 * 60_000L).remainingLabel(70.0))
        assertEquals("< 1 min left", ReadingPace(10.0, 10 * 60_000L).remainingLabel(99.9))
        assertEquals("~1h 30m left", ReadingPace(10.0, 10 * 60_000L).remainingLabel(10.0))
    }
}
