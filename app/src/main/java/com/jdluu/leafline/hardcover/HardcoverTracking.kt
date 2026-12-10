package com.jdluu.leafline.hardcover

/** A reader's answer for one book, set from the book's details. */
enum class HardcoverBookPreference {
    TRACK,
    IGNORE
}

/** Whether a particular book's progress may be sent right now. */
sealed interface HardcoverTrackingDecision {
    data object Track : HardcoverTrackingDecision
    data object Skip : HardcoverTrackingDecision
}

/**
 * Resolves the tracking decision for one book, once the integration is switched on.
 *
 * Switching Hardcover on is the consent, so every book it can match is sent unless the
 * reader turned that book off. A book with no usable ISBN is never sent: Hardcover
 * matches by ISBN, so there would be nothing to send it to.
 *
 * Pure and free of Android so the rules can be pinned by tests.
 */
object HardcoverTrackingPolicy {

    fun decide(
        preference: HardcoverBookPreference?,
        hasIsbn: Boolean
    ): HardcoverTrackingDecision = when {
        !hasIsbn -> HardcoverTrackingDecision.Skip
        preference == HardcoverBookPreference.IGNORE -> HardcoverTrackingDecision.Skip
        else -> HardcoverTrackingDecision.Track
    }
}

/**
 * Applies [HardcoverTrackingPolicy] to the stored per-book answers.
 *
 * Callers ask this before pushing instead of the syncer asking, so the syncer keeps
 * its single responsibility: given a book that should be tracked, send it.
 */
class HardcoverTrackingResolver(
    private val store: HardcoverTrackingStore
) : HardcoverTrackingStore by store {

    fun decide(stableId: String, identifier: String?): HardcoverTrackingDecision =
        HardcoverTrackingPolicy.decide(
            preference = store.preferenceFor(stableId),
            hasIsbn = HardcoverIsbn.isbn13From(identifier) != null
        )

    /** Records the reader's answer for one book. */
    fun remember(stableId: String, preference: HardcoverBookPreference) {
        store.setPreference(stableId, preference)
    }
}
