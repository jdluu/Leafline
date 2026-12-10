package com.jdluu.leafline.hardcover

import org.junit.Assert.assertEquals
import org.junit.Test

/** In-memory store so the resolver's rules can be tested without Android. */
private class FakeTrackingStore(
    private val preferences: MutableMap<String, HardcoverBookPreference> = mutableMapOf()
) : HardcoverTrackingStore {
    override fun preferenceFor(stableId: String) = preferences[stableId]
    override fun setPreference(stableId: String, preference: HardcoverBookPreference) {
        preferences[stableId] = preference
    }
}

/**
 * These rules decide which books leave the device once Hardcover is switched on, so
 * each one is pinned separately.
 */
class HardcoverTrackingPolicyTest {

    private val isbn = "urn:isbn:9780141439471"
    private val noIsbn = "http://www.gutenberg.org/1952"

    @Test
    fun `a matchable book with no answer is tracked`() {
        assertEquals(
            HardcoverTrackingDecision.Track,
            HardcoverTrackingPolicy.decide(preference = null, hasIsbn = true)
        )
    }

    @Test
    fun `a book with no isbn is never tracked, whatever the answer`() {
        listOf(null, HardcoverBookPreference.TRACK, HardcoverBookPreference.IGNORE).forEach {
            assertEquals(
                "answer $it should not send a book Hardcover cannot match",
                HardcoverTrackingDecision.Skip,
                HardcoverTrackingPolicy.decide(preference = it, hasIsbn = false)
            )
        }
    }

    @Test
    fun `a book turned off stays off`() {
        assertEquals(
            HardcoverTrackingDecision.Skip,
            HardcoverTrackingPolicy.decide(HardcoverBookPreference.IGNORE, hasIsbn = true)
        )
    }

    @Test
    fun `the resolver reads the answer for that book only`() {
        val resolver = HardcoverTrackingResolver(FakeTrackingStore())

        assertEquals(HardcoverTrackingDecision.Track, resolver.decide("book-1", isbn))

        resolver.remember("book-1", HardcoverBookPreference.IGNORE)
        assertEquals(HardcoverTrackingDecision.Skip, resolver.decide("book-1", isbn))
        assertEquals(
            "another book must not inherit the answer",
            HardcoverTrackingDecision.Track,
            resolver.decide("book-2", isbn)
        )

        resolver.remember("book-1", HardcoverBookPreference.TRACK)
        assertEquals(HardcoverTrackingDecision.Track, resolver.decide("book-1", isbn))
    }

    @Test
    fun `the resolver recognises a book with no isbn`() {
        val resolver = HardcoverTrackingResolver(FakeTrackingStore())

        assertEquals(HardcoverTrackingDecision.Skip, resolver.decide("b", noIsbn))
        assertEquals(HardcoverTrackingDecision.Skip, resolver.decide("b", null))
    }
}
