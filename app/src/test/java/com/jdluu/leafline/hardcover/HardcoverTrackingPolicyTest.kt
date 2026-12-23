package com.jdluu.leafline.hardcover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTrackingStore(
    private val preferences: MutableMap<String, HardcoverBookPreference> = mutableMapOf()
) : HardcoverTrackingStore {
    override fun preferenceFor(stableId: String) = preferences[stableId]
    override fun setPreference(stableId: String, preference: HardcoverBookPreference) {
        preferences[stableId] = preference
    }
    private val missing = mutableSetOf<String>()
    override fun isEditionMissing(stableId: String) = stableId in missing
    override fun setEditionMissing(stableId: String, missing: Boolean) {
        if (missing) this.missing += stableId else this.missing -= stableId
    }
}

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
    fun `a book Hardcover lacks is remembered until a send works`() {
        val resolver = HardcoverTrackingResolver(FakeTrackingStore())
        resolver.rememberOutcome("book-1", HardcoverPushOutcome.NoMatchingEdition)
        assertTrue(resolver.isEditionMissing("book-1"))
        assertFalse(resolver.isEditionMissing("book-2"))

        resolver.rememberOutcome("book-1", HardcoverPushOutcome.Failure("offline"))
        assertTrue("a failed send says nothing about the edition", resolver.isEditionMissing("book-1"))

        resolver.rememberOutcome("book-1", HardcoverPushOutcome.Pushed)
        assertFalse(resolver.isEditionMissing("book-1"))
    }

    @Test
    fun `the resolver recognises a book with no isbn`() {
        val resolver = HardcoverTrackingResolver(FakeTrackingStore())

        assertEquals(HardcoverTrackingDecision.Skip, resolver.decide("b", noIsbn))
        assertEquals(HardcoverTrackingDecision.Skip, resolver.decide("b", null))
    }
}
