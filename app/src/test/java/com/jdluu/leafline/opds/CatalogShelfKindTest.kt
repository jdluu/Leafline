package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsNavigationLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogShelfKindTest {

    private fun link(title: String, subtitle: String? = null) = OpdsNavigationLink(title, "https://a.test/$title", subtitle)

    @Test
    fun `common shelves are recognised by name`() {
        val kinds = listOf(
            "All Books", "Recently Added", "Libraries", "Shelves", "Magic Shelves", "Authors", "Series", "Surprise Me"
        ).map { CatalogShelfKind.of(link(it)) }
        assertEquals(
            listOf(
                CatalogShelfKind.ALL, CatalogShelfKind.NEWEST, CatalogShelfKind.LIBRARIES, CatalogShelfKind.SHELVES,
                CatalogShelfKind.SMART, CatalogShelfKind.AUTHORS, CatalogShelfKind.SERIES, CatalogShelfKind.RANDOM
            ),
            kinds
        )
    }

    @Test
    fun `a long title is not guessed at`() {
        assertEquals(CatalogShelfKind.OTHER, CatalogShelfKind.of(link("A New Hope and other stories")))
    }

    @Test
    fun `a subtitle that repeats the title is dropped and one that explains is kept`() {
        assertNull(CatalogShelfKind.usefulSubtitle(link("All Books", "Browse all available books")))
        assertNull(CatalogShelfKind.usefulSubtitle(link("Libraries", "Browse books by library")))
        assertNull(CatalogShelfKind.usefulSubtitle(link("Recently Added", "Recently added books")))
        assertEquals("25 random books from the catalog", CatalogShelfKind.usefulSubtitle(link("Surprise Me", "25 random books from the catalog")))
        assertEquals("Browse your smart, dynamic shelves", CatalogShelfKind.usefulSubtitle(link("Magic Shelves", "Browse your smart, dynamic shelves")))
        assertEquals("Jane Austen", CatalogShelfKind.usefulSubtitle(link("Emma", "Jane Austen")))
    }
}
