package com.jdluu.leafline.library

import com.jdluu.leafline.library.data.Collection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionNamesTest {

    private val collections = listOf(Collection(1, "Sci-Fi", 0), Collection(2, "Poetry", 0))

    @Test
    fun `a name another collection has is taken, ignoring case and spaces`() {
        assertTrue(collectionNameTaken("sci-fi", collections))
        assertTrue(collectionNameTaken("  Poetry ", collections))
    }

    @Test
    fun `a new name is free`() {
        assertFalse(collectionNameTaken("Mysteries", collections))
    }

    @Test
    fun `renaming a collection may keep its own name in a different case`() {
        assertFalse(collectionNameTaken("SCI-FI", collections, excludingId = 1))
        assertTrue(collectionNameTaken("poetry", collections, excludingId = 1))
    }

    @Test
    fun `a blank name is not reported as taken`() {
        assertFalse(collectionNameTaken("   ", collections))
    }
}
