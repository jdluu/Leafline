package com.jdluu.leafline.hardcover

import com.jdluu.leafline.library.ReadingStatus
import kotlin.math.roundToInt

object HardcoverStatus {
    const val WANT_TO_READ = 1
    const val CURRENTLY_READING = 2
    const val READ = 3

    fun idFor(status: ReadingStatus): Int = when (status) {
        ReadingStatus.UNREAD -> WANT_TO_READ
        ReadingStatus.READING -> CURRENTLY_READING
        ReadingStatus.FINISHED -> READ
    }

    fun shouldChange(remoteId: Int?, status: ReadingStatus): Boolean = when (status) {
        ReadingStatus.UNREAD -> false
        ReadingStatus.READING -> remoteId != READ
        ReadingStatus.FINISHED -> remoteId != READ
    }
}

object HardcoverProgress {

    fun pages(progression: Double?, editionPages: Int?): Int? {
        if (progression == null || editionPages == null || editionPages <= 0) return null
        val clamped = progression.coerceIn(0.0, 1.0)
        return (clamped * editionPages).roundToInt().coerceIn(1, editionPages)
    }
}
