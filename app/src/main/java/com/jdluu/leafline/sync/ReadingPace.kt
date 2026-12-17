package com.jdluu.leafline.sync

import com.jdluu.leafline.library.data.ReadingSession

data class ReadingPace(val progressPercent: Double, val activeMillis: Long) {

    operator fun plus(other: ReadingPace) = ReadingPace(
        progressPercent = progressPercent + other.progressPercent,
        activeMillis = activeMillis + other.activeMillis
    )

    fun remainingMinutes(currentPercent: Double?): Long? {
        if (currentPercent == null || currentPercent >= FULL_PERCENT || currentPercent < 0.0) return null
        if (activeMillis < MIN_ACTIVE_MILLIS || progressPercent < MIN_PROGRESS_PERCENT) return null
        val millisPerPercent = activeMillis / progressPercent
        return ((FULL_PERCENT - currentPercent) * millisPerPercent).toLong() / 60_000L
    }

    companion object {
        val NONE = ReadingPace(0.0, 0L)

        private const val FULL_PERCENT = 100.0
        private const val MIN_ACTIVE_MILLIS = 60_000L
        private const val MIN_PROGRESS_PERCENT = 0.5

        internal const val MAX_PERCENT_PER_MINUTE = 3.0

        const val MAX_PAGE_STEP = 0.03

        fun fromSessions(sessions: List<ReadingSession>): ReadingPace =
            sessions.fold(NONE) { pace, session -> pace + fromSession(session) }

        private fun fromSession(session: ReadingSession): ReadingPace {
            val start = session.startProgression ?: return NONE
            val end = session.endProgression ?: return NONE
            val millis = session.activeDurationMillis
            if (millis <= 0L) return NONE
            val percent = (end - start) * FULL_PERCENT
            if (percent <= 0.0) return ReadingPace(0.0, millis)
            val perMinute = percent / (millis / 60_000.0)
            return if (perMinute > MAX_PERCENT_PER_MINUTE) NONE else ReadingPace(percent, millis)
        }
    }
}
