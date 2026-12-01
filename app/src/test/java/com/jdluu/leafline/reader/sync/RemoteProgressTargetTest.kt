package com.jdluu.leafline.reader.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteProgressTargetTest {

    private data class Position(val label: String, val progression: Double?)

    @Test
    fun percentageBecomesClampedProgression() {
        assertEquals(0.42, RemoteProgressTarget.progressionFromPercentage(42.0)!!, 1e-9)
        assertEquals(1.0, RemoteProgressTarget.progressionFromPercentage(130.0)!!, 1e-9)
        assertEquals(0.0, RemoteProgressTarget.progressionFromPercentage(-5.0)!!, 1e-9)
        assertNull(RemoteProgressTarget.progressionFromPercentage(null))
        assertNull(RemoteProgressTarget.progressionFromPercentage(Double.NaN))
    }

    @Test
    fun picksThePositionClosestToTheTarget() {
        val positions = listOf(
            Position("a", 0.0),
            Position("b", 0.25),
            Position("c", 0.5),
            Position("d", 0.75),
        )
        val closest = RemoteProgressTarget.closestToProgression(positions, 0.58) { it.progression }
        assertEquals("c", closest?.label)
    }

    @Test
    fun skipsPositionsWithoutProgressionAndPrefersTheEarlierOnATie() {
        val positions = listOf(
            Position("none", null),
            Position("early", 0.2),
            Position("late", 0.4),
        )
        val closest = RemoteProgressTarget.closestToProgression(positions, 0.3) { it.progression }
        assertEquals("early", closest?.label)
    }

    @Test
    fun noPositionsMeansNoTarget() {
        assertNull(RemoteProgressTarget.closestToProgression(emptyList<Position>(), 0.5) { it.progression })
        assertNull(
            RemoteProgressTarget.closestToProgression(listOf(Position("x", null)), 0.5) { it.progression }
        )
    }
}
