package com.jdluu.leafline.library

import kotlin.time.ExperimentalTime
import org.readium.r2.shared.publication.Metadata
import java.time.Instant

object BookMetadataMapper {

    /** What a book is called when neither its metadata nor its file name gives a title. */
    const val UNTITLED = "Untitled"

    @OptIn(ExperimentalTime::class)
    fun map(
        metadata: Metadata,
        filePath: String,
        fileHash: String,
        addedAt: Instant,
        koreaderHash: String? = null
    ): LibraryBook {
        val stableId = BookIdentity.from(
            identifier = metadata.identifier,
            fileHash = fileHash
        )

        val title = run {
            val t = metadata.title?.trim()
            if (t.isNullOrBlank()) UNTITLED else t
        }

        // A book can name one person twice, as author and again as illustrator, and
        // Readium reports both as authors; the library lists each name once.
        val authors = metadata.authors
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        val language = metadata.language?.code

        val description = PlainDescription.of(metadata.description)

        val publisher = run {
            val names = metadata.publishers
                .map { it.name.trim() }
                .filter { it.isNotBlank() }
            if (names.isEmpty()) null else names.joinToString("; ")
        }

        val publishedAtEpochMillis = metadata.published?.let { inst ->
            java.time.Instant.ofEpochSecond(
                inst.epochSeconds,
                inst.nanosecondsOfSecond.toLong()
            ).toEpochMilli()
        }

        val addedAtEpochMillis = addedAt.toEpochMilli()

        val pageCount = metadata.numberOfPages

        val seriesInfo = metadata.belongsToSeries.firstOrNull()
        val series = seriesInfo?.name?.trim()?.takeIf { it.isNotBlank() }
            ?: (metadata.get("calibre:series") as? String)?.trim()?.takeIf { it.isNotBlank() }

        val seriesIndex = seriesInfo?.position?.toFloat()
            ?: (metadata.get("calibre:series_index") as? Number)?.toFloat()
            ?: (metadata.get("calibre:series_index") as? String)?.toFloatOrNull()

        return LibraryBook(
            stableId = stableId,
            title = title,
            authors = authors,
            language = language,
            description = description,
            publisher = publisher,
            publishedAtEpochMillis = publishedAtEpochMillis,
            filePath = filePath,
            fileHash = fileHash,
            addedAtEpochMillis = addedAt.toEpochMilli(),
            pageCount = pageCount,
            koreaderHash = koreaderHash,
            series = series,
            seriesIndex = seriesIndex
        )
    }

    /**
     * A book whose metadata has no title takes the name it arrived under: the picked
     * file's name ("my_family_recipes.epub" tells a reader far more than "Untitled"),
     * or the catalog entry's title for a download. Import stages every file under a
     * temporary name, so the importer cannot see either; callers that know it apply it here.
     */
    fun withFileNameTitle(book: LibraryBook, fileName: String): LibraryBook {
        if (book.title != UNTITLED) return book
        val stem = fileName.trim().let { name ->
            if (name.endsWith(".epub", ignoreCase = true)) name.dropLast(".epub".length) else name
        }.replace('_', ' ').trim()
        return if (stem.isBlank()) book else book.copy(title = stem)
    }
}
