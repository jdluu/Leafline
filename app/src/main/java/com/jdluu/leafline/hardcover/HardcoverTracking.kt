package com.jdluu.leafline.hardcover

enum class HardcoverBookPreference {
    TRACK,
    IGNORE
}

sealed interface HardcoverTrackingDecision {
    data object Track : HardcoverTrackingDecision
    data object Skip : HardcoverTrackingDecision
}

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

class HardcoverTrackingResolver(
    private val store: HardcoverTrackingStore
) : HardcoverTrackingStore by store {

    fun decide(stableId: String, identifier: String?): HardcoverTrackingDecision =
        HardcoverTrackingPolicy.decide(
            preference = store.preferenceFor(stableId),
            hasIsbn = HardcoverIsbn.isbn13From(identifier) != null
        )

    fun remember(stableId: String, preference: HardcoverBookPreference) {
        store.setPreference(stableId, preference)
    }

    fun rememberOutcome(stableId: String, outcome: HardcoverPushOutcome) {
        when {
            outcome == HardcoverPushOutcome.NoMatchingEdition -> store.setEditionMissing(stableId, true)
            outcome.isSettled -> store.setEditionMissing(stableId, false)
        }
    }
}
