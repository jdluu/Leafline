package com.jdluu.leafline.reader.session

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedPlaceTest {

    private data class Place(val chapter: String, val progression: Double?)

    private val chapters = setOf("c1", "c2")
    private val located = mutableListOf<Double>()

    private suspend fun resolve(saved: Place?): Place? = SavedPlace.resolve(
        saved = saved,
        isInBook = { it.chapter in chapters },
        progressionOf = { it.progression },
        locate = { progression ->
            located += progression
            Place(if (progression < 0.5) "c1" else "c2", progression)
        }
    )

    @Test
    fun aPlaceInThisCopyOpensAsSaved() = runTest {
        val saved = Place("c2", 0.75)
        assertEquals(saved, resolve(saved))
        assertEquals(emptyList<Double>(), located)
    }

    @Test
    fun aPlaceInAChapterThisCopyLacksOpensAsFarThroughTheBook() = runTest {
        assertEquals(Place("c2", 0.75), resolve(Place("c4", 0.75)))
    }

    @Test
    fun aMissingChapterWithoutProgressionOpensAtTheStart() = runTest {
        assertNull(resolve(Place("c4", null)))
        assertNull(resolve(Place("c4", Double.NaN)))
        assertEquals(emptyList<Double>(), located)
    }

    @Test
    fun progressionOutsideTheBookIsClamped() = runTest {
        resolve(Place("c4", 1.7))
        resolve(Place("c4", -0.2))
        assertEquals(listOf(1.0, 0.0), located)
    }

    @Test
    fun noSavedPlaceOpensAtTheStart() = runTest {
        assertNull(resolve(null))
    }
}
