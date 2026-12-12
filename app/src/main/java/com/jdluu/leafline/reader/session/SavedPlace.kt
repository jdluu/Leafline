package com.jdluu.leafline.reader.session

/**
 * Finds a saved place (the reading position, a bookmark, a highlight) in this copy of the
 * book. A place can name a chapter this copy does not have, as after importing a newer
 * edition that dropped or renamed one. Readium cannot go there: opening the book at such a
 * place starts it at the beginning with a reading position that no longer updates, and
 * jumping to one goes nowhere. Instead the place maps to as far through this copy as it was
 * through the last, or to nothing when it says nothing about that.
 */
internal object SavedPlace {

    suspend fun <L> resolve(
        saved: L?,
        isInBook: (L) -> Boolean,
        progressionOf: (L) -> Double?,
        locate: suspend (Double) -> L?
    ): L? {
        if (saved == null || isInBook(saved)) return saved
        val progression = progressionOf(saved)?.takeIf { it.isFinite() } ?: return null
        return locate(progression.coerceIn(0.0, 1.0))
    }
}
