package com.jdluu.leafline.reader.sync

import kotlin.math.abs

/**
 * Pure helpers for turning a KOReader remote position into somewhere the
 * reader can go. KOReader stores an xpointer rather than a Readium locator, so
 * the only portable value it sends is the overall percentage.
 */
object RemoteProgressTarget {

    /** Converts KOReader's 0 to 100 percentage into a 0 to 1 total progression. */
    fun progressionFromPercentage(percentage: Double?): Double? {
        val value = percentage ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return (value / 100.0).coerceIn(0.0, 1.0)
    }

    /**
     * The item whose total progression is closest to [target]. Items without a
     * progression are skipped; on a tie the earlier item wins so a jump never
     * lands past where the other device stopped.
     */
    fun <T> closestToProgression(items: List<T>, target: Double, progressionOf: (T) -> Double?): T? {
        var best: T? = null
        var bestDistance = Double.MAX_VALUE
        for (item in items) {
            val progression = progressionOf(item) ?: continue
            val distance = abs(progression - target)
            if (distance < bestDistance) {
                best = item
                bestDistance = distance
            }
        }
        return best
    }
}
