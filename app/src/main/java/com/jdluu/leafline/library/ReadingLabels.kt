package com.jdluu.leafline.library

import android.content.res.Resources
import com.jdluu.leafline.R

internal fun percentReadLabel(percent: Int, resources: Resources): String =
    resources.getString(R.string.reading_progress_percent_read, percent)

internal fun formatReadingDuration(durationMillis: Long, resources: Resources): String {
    val totalMinutes = durationMillis / 60_000L
    val hours = (totalMinutes / 60L).toInt()
    val minutes = (totalMinutes % 60L).toInt()
    return when {
        durationMillis <= 0L -> resources.getString(R.string.duration_minutes, 0)
        totalMinutes < 1L -> resources.getString(R.string.duration_under_a_minute)
        hours == 0 -> resources.getString(R.string.duration_minutes, minutes)
        minutes == 0 -> resources.getString(R.string.duration_hours, hours)
        else -> resources.getString(R.string.duration_hours_minutes, hours, minutes)
    }
}

internal fun estimatedDurationLabel(minutes: Long, resources: Resources): String =
    if (minutes < 1L) {
        resources.getString(R.string.duration_under_a_minute)
    } else {
        resources.getString(R.string.duration_about, formatReadingDuration(minutes * 60_000L, resources))
    }

internal fun timeLeftLabel(remainingMinutes: Long, resources: Resources): String {
    val hours = (remainingMinutes / 60L).toInt()
    val minutes = (remainingMinutes % 60L).toInt()
    return when {
        remainingMinutes < 1L -> resources.getString(R.string.time_left_under_a_minute)
        hours == 0 -> resources.getString(R.string.time_left_minutes, minutes)
        minutes == 0 -> resources.getString(R.string.time_left_hours, hours)
        else -> resources.getString(R.string.time_left_hours_minutes, hours, minutes)
    }
}
