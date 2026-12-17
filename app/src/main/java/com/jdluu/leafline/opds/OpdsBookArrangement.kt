package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsBook
import java.text.Collator
import java.util.Locale

enum class OpdsBookSort { CATALOG, TITLE, AUTHOR, SERIES }

data class OpdsBookArrangement(
    val sort: OpdsBookSort = OpdsBookSort.CATALOG,
    val author: String? = null,
    val series: String? = null
) {
    val isFiltered: Boolean get() = author != null || series != null

    fun apply(books: List<OpdsBook>, locale: Locale = Locale.getDefault()): List<OpdsBook> {
        val kept = books.filter { book ->
            (author == null || authorsOf(book).any { it.equals(author, ignoreCase = true) }) &&
                (series == null || book.series.equals(series, ignoreCase = true))
        }
        val collator = collator(locale)
        val byTitle = Comparator<OpdsBook> { a, b -> collator.compare(a.title, b.title) }
        return when (sort) {
            OpdsBookSort.CATALOG -> kept
            OpdsBookSort.TITLE -> kept.sortedWith(byTitle)
            OpdsBookSort.AUTHOR -> kept.sortedWith(
                compareBy<OpdsBook> { authorsOf(it).isEmpty() }
                    .thenComparator { a, b -> collator.compare(authorsOf(a).firstOrNull().orEmpty(), authorsOf(b).firstOrNull().orEmpty()) }
                    .then(byTitle)
            )
            OpdsBookSort.SERIES -> kept.sortedWith(
                compareBy<OpdsBook> { it.series == null }
                    .thenComparator { a, b -> collator.compare(a.series.orEmpty(), b.series.orEmpty()) }
                    .thenBy { it.seriesPosition ?: Double.MAX_VALUE }
                    .then(byTitle)
            )
        }
    }

    companion object {
        fun authors(books: List<OpdsBook>, locale: Locale = Locale.getDefault()): List<String> =
            distinctSorted(books.flatMap(::authorsOf), locale)

        fun series(books: List<OpdsBook>, locale: Locale = Locale.getDefault()): List<String> =
            distinctSorted(books.mapNotNull { it.series }, locale)

        private fun authorsOf(book: OpdsBook): List<String> =
            book.authors.ifEmpty { listOfNotNull(book.author) }

        private fun distinctSorted(names: List<String>, locale: Locale): List<String> =
            names.map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase(locale) }
                .sortedWith(collator(locale))

        private fun collator(locale: Locale): Collator =
            Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
    }
}
