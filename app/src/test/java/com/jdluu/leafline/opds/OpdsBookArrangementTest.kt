package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsBook
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsBookArrangementTest {

    private fun book(
        id: String,
        title: String,
        authors: List<String> = emptyList(),
        series: String? = null,
        position: Double? = null
    ) = OpdsBook(
        id = id,
        title = title,
        author = authors.joinToString(", ").ifBlank { null },
        authors = authors,
        series = series,
        seriesPosition = position
    )

    private val shelf = listOf(
        book("1", "a Kingdom of Flesh and Fire", listOf("Jennifer L. Armentrout"), "Blood and Ash", 2.0),
        book("2", "The Novice", listOf("Taran Matharu"), "The Summoner Trilogy", 1.0),
        book("3", "From Blood and Ash", listOf("Jennifer L. Armentrout"), "Blood and Ash", 1.0),
        book("4", "Anonymous Tales"),
        book("5", "The Battlemage", listOf("Taran Matharu"), "The Summoner Trilogy", 3.0),
        book("6", "Rascal Vol. 3", listOf("Hajime Kamoshida", "Keji Mizoguchi"), "Rascal Does Not Dream", 3.0)
    )

    private fun ids(books: List<OpdsBook>) = books.map { it.id }

    @Test
    fun catalogOrderKeepsTheCatalogsOwnOrder() {
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), ids(OpdsBookArrangement().apply(shelf, Locale.US)))
    }

    @Test
    fun titleSortIgnoresCase() {
        val sorted = OpdsBookArrangement(sort = OpdsBookSort.TITLE).apply(shelf, Locale.US)
        assertEquals(listOf("1", "4", "3", "6", "5", "2"), ids(sorted))
    }

    @Test
    fun authorSortPutsBooksWithoutAnAuthorLast() {
        val sorted = OpdsBookArrangement(sort = OpdsBookSort.AUTHOR).apply(shelf, Locale.US)
        assertEquals(listOf("6", "1", "3", "5", "2", "4"), ids(sorted))
    }

    @Test
    fun seriesSortReadsEachSeriesInOrderThenTheRestByTitle() {
        val sorted = OpdsBookArrangement(sort = OpdsBookSort.SERIES).apply(shelf, Locale.US)
        assertEquals(listOf("3", "1", "6", "2", "5", "4"), ids(sorted))
    }

    @Test
    fun anAuthorFilterMatchesAnyOfABooksAuthors() {
        val kept = OpdsBookArrangement(author = "keji mizoguchi").apply(shelf, Locale.US)
        assertEquals(listOf("6"), ids(kept))
    }

    @Test
    fun filtersCombineAndThenSort() {
        val kept = OpdsBookArrangement(sort = OpdsBookSort.SERIES, author = "Jennifer L. Armentrout", series = "Blood and Ash")
            .apply(shelf, Locale.US)
        assertEquals(listOf("3", "1"), ids(kept))
    }

    @Test
    fun theChoicesListEachNameOnceAlphabetically() {
        val authors = OpdsBookArrangement.authors(shelf + book("7", "Again", listOf("taran matharu")), Locale.US)
        assertEquals(listOf("Hajime Kamoshida", "Jennifer L. Armentrout", "Keji Mizoguchi", "Taran Matharu"), authors)
        assertEquals(
            listOf("Blood and Ash", "Rascal Does Not Dream", "The Summoner Trilogy"),
            OpdsBookArrangement.series(shelf, Locale.US)
        )
    }

    @Test
    fun aBookWithOnlyAJoinedAuthorStillFilters() {
        val joined = listOf(OpdsBook(id = "x", title = "X", author = "Solo Writer"))
        assertEquals(listOf("Solo Writer"), OpdsBookArrangement.authors(joined, Locale.US))
        assertEquals(listOf("x"), ids(OpdsBookArrangement(author = "Solo Writer").apply(joined, Locale.US)))
    }

    @Test
    fun onlyAnAuthorOrSeriesCountsAsAFilter() {
        assertFalse(OpdsBookArrangement(sort = OpdsBookSort.TITLE).isFiltered)
        assertTrue(OpdsBookArrangement(series = "Blood and Ash").isFiltered)
    }

    @Test
    fun aSeriesLineReadsLikeTheLibrarys() {
        assertEquals("Blood and Ash #2", shelf[0].formattedSeries())
        assertEquals("Angel #8.5", book("8", "Angel", series = "Angel", position = 8.5).formattedSeries())
        assertEquals("Angel", book("9", "Angel", series = "Angel").formattedSeries())
        assertEquals(null, book("10", "Loose").formattedSeries())
    }
}
