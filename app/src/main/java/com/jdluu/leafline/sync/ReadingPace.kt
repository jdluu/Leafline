package com.jdluu.leafline.sync

import com.jdluu.leafline.library.data.ReadingSession

/**
 * How much of a book the reader has actually read, in percent, and how long it took.
 *
 * The old estimate divided all reading time by the current position, as if every book
 * were read from the start in one pass. A jump through the contents, a link, or a
 * synced position from another device then looked like reading speed: Moby Dick at
 * 28% after one minute became "~3 min left". Pace only counts progress made by
 * reading, so a jump moves the position without making the estimate absurd.
 */
data class ReadingPace(val progressPercent: Double, val activeMillis: Long) {

    operator fun plus(other: ReadingPace) = ReadingPace(
        progressPercent = progressPercent + other.progressPercent,
        activeMillis = activeMillis + other.activeMillis
    )

    /**
     * "~N min left" for a reader at [currentPercent], or null while there is not yet
     * enough reading to say anything honest.
     */
    fun remainingLabel(currentPercent: Double?): String? {
        if (currentPercent == null || currentPercent >= FULL_PERCENT || currentPercent < 0.0) return null
        if (activeMillis < MIN_ACTIVE_MILLIS || progressPercent < MIN_PROGRESS_PERCENT) return null
        val millisPerPercent = activeMillis / progressPercent
        val remainingMinutes = ((FULL_PERCENT - currentPercent) * millisPerPercent).toLong() / 60_000L
        return when {
            remainingMinutes < 1L -> "< 1 min left"
            remainingMinutes < 60L -> "~$remainingMinutes min left"
            else -> {
                val hours = remainingMinutes / 60L
                val mins = remainingMinutes % 60L
                if (mins == 0L) "~${hours}h left" else "~${hours}h ${mins}m left"
            }
        }
    }

    companion object {
        val NONE = ReadingPace(0.0, 0L)

        private const val FULL_PERCENT = 100.0
        private const val MIN_ACTIVE_MILLIS = 60_000L
        private const val MIN_PROGRESS_PERCENT = 0.5

        /**
         * Faster than this is not reading. Three percent a minute finishes a book in
         * about half an hour; a session that claims more contained a jump.
         */
        internal const val MAX_PERCENT_PER_MINUTE = 3.0

        /** Largest single forward step, as a fraction of the book, counted as a page turn. */
        const val MAX_PAGE_STEP = 0.03

        /** Pace from finished sessions, skipping sessions whose progress came from jumps. */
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
