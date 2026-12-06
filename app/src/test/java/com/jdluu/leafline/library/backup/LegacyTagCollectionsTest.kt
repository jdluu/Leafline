package com.jdluu.leafline.library.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class LegacyTagCollectionsTest {

    private fun book(id: String, vararg tags: String) =
        BookBackup(stableId = id, title = id, authors = emptyList(), tags = tags.toList())

    @Test
    fun `a backup without tags keeps its collections as they are`() {
        val collections = listOf(CollectionBackup("Favorites", listOf("a")))

        assertEquals(collections, LegacyTagCollections.merge(collections, listOf(book("a"))))
    }

    @Test
    fun `a tag joins the collection of the same name ignoring case and hash`() {
        val merged = LegacyTagCollections.merge(
            collections = listOf(CollectionBackup("Favorites", listOf("a"))),
            books = listOf(book("a", "favorites"), book("b", "#Favorites"))
        )

        assertEquals(listOf(CollectionBackup("Favorites", listOf("a", "b"))), merged)
    }

    @Test
    fun `other tags become collections named as first spelled, blanks skipped`() {
        val merged = LegacyTagCollections.merge(
            collections = emptyList(),
            books = listOf(book("a", "Sci-Fi", "  "), book("b", "sci-fi", "Classic"))
        )

        assertEquals(
            listOf(
                CollectionBackup("Sci-Fi", listOf("a", "b")),
                CollectionBackup("Classic", listOf("b"))
            ),
            merged
        )
    }
}
