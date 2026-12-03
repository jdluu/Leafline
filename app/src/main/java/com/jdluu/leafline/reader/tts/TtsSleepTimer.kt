package com.jdluu.leafline.reader.tts

import java.util.Locale

/**
 * Selectable sleep timer durations for text-to-speech reading mode.
 */
enum class TtsSleepOption(val minutes: Int? = null) {
    OFF(null),
    MINUTES_5(5),
    MINUTES_10(10),
    MINUTES_15(15),
    MINUTES_30(30),
    MINUTES_45(45),
    MINUTES_60(60),
    END_OF_CHAPTER(null);

    val isTimed: Boolean get() = minutes != null
}

/**
 * Pure Kotlin representation of the active TTS sleep timer state.
 *
 * @param option The selected sleep option (off, timed, or end of chapter).
 * @param remainingSeconds Seconds remaining until auto-pause for timed options.
 * @param targetChapterHref Normalized chapter href being tracked for [TtsSleepOption.END_OF_CHAPTER].
 */
data class TtsSleepState(
    val option: TtsSleepOption = TtsSleepOption.OFF,
    val remainingSeconds: Long? = null,
    val targetChapterHref: String? = null
) {
    val isActive: Boolean get() = option != TtsSleepOption.OFF
}

/**
 * The time left on a running sleep timer as "MM:SS", or "H:MM:SS" from an hour up.
 * The words for an idle timer and the end-of-chapter option are string resources.
 */
fun formatSleepCountdown(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins >= 60) {
        val hours = mins / 60
        val remMins = mins % 60
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, remMins, secs)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", mins, secs)
    }
}

/**
 * Normalizes a publication resource href for reliable chapter comparison by
 * stripping query parameters, URI fragments, and leading slashes.
 */
fun normalizeChapterHref(href: String?): String? {
    if (href == null) return null
    return href.substringBefore('#').substringBefore('?').trimStart('/')
}
