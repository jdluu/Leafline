package com.jdluu.leafline.export

import com.jdluu.leafline.hardcover.HardcoverIsbn
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.ReadingStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class ReadingListEntry(
    val title: String,
    val authors: List<String>,
    val isbn13: String?,
    val rating: Int?,
    val publisher: String?,
    val yearPublished: Int?,
    val status: ReadingStatus,
    val dateRead: LocalDate?,
    val dateAdded: LocalDate?,
)

object ReadingListCsv {

    // Goodreads' own export layout, column for column: Goodreads, StoryGraph and other
    // trackers import a file in this shape, so blank columns stay rather than being dropped.
    val HEADER = listOf(
        "Book Id", "Title", "Author", "Author l-f", "Additional Authors", "ISBN", "ISBN13",
        "My Rating", "Average Rating", "Publisher", "Binding", "Number of Pages", "Year Published",
        "Original Publication Year", "Date Read", "Date Added", "Bookshelves",
        "Bookshelves with positions", "Exclusive Shelf", "My Review", "Spoiler", "Private Notes",
        "Read Count", "Owned Copies",
    )

    private val DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd")

    fun entryFor(book: LibraryBook, finishedAtEpochMillis: Long?, zone: ZoneId): ReadingListEntry {
        fun dateOf(millis: Long?): LocalDate? = millis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        return ReadingListEntry(
            title = book.title,
            authors = book.authors,
            isbn13 = HardcoverIsbn.isbn13From(BookIdentity.publicationOf(book.stableId)),
            rating = book.rating,
            publisher = book.publisher,
            yearPublished = book.publishedAtEpochMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).year },
            status = book.readingStatus,
            dateRead = if (book.readingStatus == ReadingStatus.FINISHED) dateOf(finishedAtEpochMillis) else null,
            dateAdded = dateOf(book.addedAtEpochMillis),
        )
    }

    fun format(entries: List<ReadingListEntry>): String = buildString {
        appendRow(HEADER)
        entries.forEach { appendRow(row(it)) }
    }

    private fun row(entry: ReadingListEntry): List<String> {
        val author = entry.authors.firstOrNull()?.trim().orEmpty()
        val shelf = shelfOf(entry.status)
        return listOf(
            "",
            entry.title.trim(),
            author,
            lastFirst(author),
            entry.authors.drop(1).joinToString(", ") { it.trim() },
            textCell(entry.isbn13?.let(::isbn10From)),
            textCell(entry.isbn13),
            (entry.rating?.takeIf { it in 1..5 } ?: 0).toString(),
            "",
            entry.publisher?.trim().orEmpty(),
            "ebook",
            "",
            entry.yearPublished?.toString().orEmpty(),
            "",
            entry.dateRead?.format(DATE).orEmpty(),
            entry.dateAdded?.format(DATE).orEmpty(),
            shelf,
            "",
            shelf,
            "",
            "",
            "",
            if (entry.status == ReadingStatus.FINISHED) "1" else "0",
            "0",
        )
    }

    fun shelfOf(status: ReadingStatus): String = when (status) {
        ReadingStatus.FINISHED -> "read"
        ReadingStatus.READING -> "currently-reading"
        ReadingStatus.UNREAD -> "to-read"
    }

    fun lastFirst(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size < 2) return parts.firstOrNull().orEmpty()
        return parts.last() + ", " + parts.dropLast(1).joinToString(" ")
    }

    fun isbn10From(isbn13: String): String? {
        if (isbn13.length != 13 || !isbn13.startsWith("978")) return null
        val core = isbn13.substring(3, 12)
        if (!core.all { it.isDigit() }) return null
        val sum = core.withIndex().sumOf { (index, char) -> (10 - index) * char.digitToInt() }
        val check = (11 - sum % 11) % 11
        return core + if (check == 10) "X" else check.toString()
    }

    // Goodreads writes ISBNs as ="…" so spreadsheet apps keep leading zeros; its importer expects the same.
    private fun textCell(value: String?): String = "=\"" + value.orEmpty() + "\""

    private fun StringBuilder.appendRow(cells: List<String>) {
        append(cells.joinToString(",") { NotesExportFormatter.escapeCsvField(it) })
        append("\r\n")
    }
}
