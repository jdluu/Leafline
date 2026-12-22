package com.jdluu.leafline.export

import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ReadingListCsvTest {

    private val zone: ZoneId = ZoneId.of("America/Los_Angeles")

    private fun entry(
        title: String = "Frankenstein",
        authors: List<String> = listOf("Mary Shelley"),
        isbn13: String? = "9780141439471",
        rating: Int? = 4,
        status: ReadingStatus = ReadingStatus.FINISHED,
        dateRead: LocalDate? = LocalDate.of(2026, 12, 1),
    ) = ReadingListEntry(
        title = title,
        authors = authors,
        isbn13 = isbn13,
        rating = rating,
        publisher = "Penguin",
        yearPublished = 2003,
        status = status,
        dateRead = dateRead,
        dateAdded = LocalDate.of(2026, 11, 20),
    )

    private fun rows(csv: String) = csv.split("\r\n").filter { it.isNotEmpty() }

    @Test
    fun headerMatchesGoodreadsExportLayout() {
        val header = rows(ReadingListCsv.format(emptyList())).single()
        assertEquals(24, header.split(",").size)
        assertEquals(
            "Book Id,Title,Author,Author l-f,Additional Authors,ISBN,ISBN13,My Rating,Average Rating," +
                "Publisher,Binding,Number of Pages,Year Published,Original Publication Year,Date Read," +
                "Date Added,Bookshelves,Bookshelves with positions,Exclusive Shelf,My Review,Spoiler," +
                "Private Notes,Read Count,Owned Copies",
            header,
        )
    }

    @Test
    fun finishedBookWritesShelfDatesRatingAndIsbns() {
        val row = rows(ReadingListCsv.format(listOf(entry())))[1]
        assertEquals(
            ",Frankenstein,Mary Shelley,\"Shelley, Mary\",,\"=\"\"0141439475\"\"\",\"=\"\"9780141439471\"\"\"," +
                "4,,Penguin,ebook,,2003,,2026/12/01,2026/11/20,read,,read,,,,1,0",
            row,
        )
    }

    @Test
    fun unratedUnreadBookWithoutIsbnKeepsEveryColumn() {
        val row = rows(
            ReadingListCsv.format(
                listOf(entry(isbn13 = null, rating = null, status = ReadingStatus.UNREAD, dateRead = null))
            )
        )[1]
        assertEquals(
            ",Frankenstein,Mary Shelley,\"Shelley, Mary\",,\"=\"\"\"\"\",\"=\"\"\"\"\",0,,Penguin,ebook,,2003,,," +
                "2026/11/20,to-read,,to-read,,,,0,0",
            row,
        )
    }

    @Test
    fun titlesWithCommasAndQuotesAreQuoted() {
        val row = rows(ReadingListCsv.format(listOf(entry(title = "Moby Dick; Or, \"The Whale\""))))[1]
        assert(row.startsWith(",\"Moby Dick; Or, \"\"The Whale\"\"\",Mary Shelley,")) { row }
    }

    @Test
    fun additionalAuthorsJoinAfterTheFirst() {
        val row = rows(ReadingListCsv.format(listOf(entry(authors = listOf("Neil Gaiman", "Terry Pratchett", "Ann Other")))))[1]
        assert(row.contains(",Neil Gaiman,\"Gaiman, Neil\",\"Terry Pratchett, Ann Other\",")) { row }
    }

    @Test
    fun readingBookIsCurrentlyReadingWithoutReadDate() {
        val row = rows(ReadingListCsv.format(listOf(entry(status = ReadingStatus.READING, dateRead = null))))[1]
        assert(row.contains(",,2026/11/20,currently-reading,,currently-reading,,,,0,0")) { row }
    }

    @Test
    fun ratingOutsideOneToFiveIsUnrated() {
        val row = rows(ReadingListCsv.format(listOf(entry(rating = 9))))[1]
        assert(row.contains("\"=\"\"9780141439471\"\"\",0,")) { row }
    }

    @Test
    fun isbn10OnlyForNineSevenEightPrefix() {
        assertEquals("0141439475", ReadingListCsv.isbn10From("9780141439471"))
        assertEquals("080442957X", ReadingListCsv.isbn10From("9780804429573"))
        assertNull(ReadingListCsv.isbn10From("9791032305690"))
    }

    @Test
    fun lastFirstHandlesSingleAndMultiPartNames() {
        assertEquals("Austen, Jane", ReadingListCsv.lastFirst("Jane Austen"))
        assertEquals("Fitzgerald, F. Scott", ReadingListCsv.lastFirst("F. Scott Fitzgerald"))
        assertEquals("Homer", ReadingListCsv.lastFirst("Homer"))
        assertEquals("", ReadingListCsv.lastFirst(" "))
    }

    @Test
    fun entryForUsesIdentifierIsbnAndLocalDates() {
        val book = LibraryBook(
            stableId = BookIdentity.from("urn:isbn:9780141439471", "abc"),
            title = "Frankenstein",
            authors = listOf("Mary Shelley"),
            publishedAtEpochMillis = LocalDate.of(1818, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            addedAtEpochMillis = LocalDate.of(2026, 11, 21).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            readingStatus = ReadingStatus.FINISHED,
            rating = 5,
        )
        val finishedAt = LocalDate.of(2026, 12, 2).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val entry = ReadingListCsv.entryFor(book, finishedAt, zone)
        assertEquals("9780141439471", entry.isbn13)
        assertEquals(1818, entry.yearPublished)
        assertEquals(LocalDate.of(2026, 12, 1), entry.dateRead)
        assertEquals(LocalDate.of(2026, 11, 20), entry.dateAdded)
    }

    @Test
    fun entryForDropsReadDateUnlessFinished() {
        val book = LibraryBook(stableId = BookIdentity.from(null, "abc"), title = "T", readingStatus = ReadingStatus.READING)
        val entry = ReadingListCsv.entryFor(book, 1_000L, zone)
        assertNull(entry.dateRead)
        assertNull(entry.isbn13)
    }
}
