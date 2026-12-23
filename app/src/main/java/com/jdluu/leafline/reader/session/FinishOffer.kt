package com.jdluu.leafline.reader.session

/**
 * Progress names where the page starts, so the last page of a short book sits well under
 * 100%. Readium's positions follow compressed file size, so the last one can span a whole
 * chapter: only the page itself knows whether anything is left after it.
 */
internal object FinishOffer {

    private const val NEAR_END = 0.98

    /** Right-to-left pages count scrollLeft down from zero. */
    val NOTHING_LEFT_SCRIPT = """
        (function() {
            if (document.readyState !== 'complete') return false;
            var page = document.scrollingElement;
            var below = page.scrollHeight - page.scrollTop - window.innerHeight;
            var across = page.scrollWidth - Math.abs(page.scrollLeft) - window.innerWidth;
            return below < 2 && across < 2;
        })();
    """.trimIndent()

    suspend fun isDue(
        totalProgression: Double?,
        inLastChapter: Boolean,
        positionCount: Int,
        nothingLeftInChapter: suspend () -> Boolean
    ): Boolean {
        if (totalProgression != null && totalProgression >= NEAR_END) return true
        return inLastChapter && positionCount > 1 && nothingLeftInChapter()
    }
}
