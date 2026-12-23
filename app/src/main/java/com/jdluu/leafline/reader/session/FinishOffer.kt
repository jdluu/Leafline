package com.jdluu.leafline.reader.session

/**
 * Progress names where the page starts, so the last page of a short book sits well under
 * 100%. Reaching the book's last position counts as the end there.
 */
internal object FinishOffer {

    private const val NEAR_END = 0.98

    fun isDue(totalProgression: Double?, position: Int?, positionCount: Int): Boolean {
        if (totalProgression != null && totalProgression >= NEAR_END) return true
        return position != null && positionCount > 1 && position >= positionCount
    }
}
