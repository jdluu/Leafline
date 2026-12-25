package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsNavigationLink

enum class CatalogShelfKind(private vararg val names: String) {
    NEWEST("recent", "recently", "new", "newest", "latest"),
    RANDOM("random", "surprise"),
    POPULAR("popular", "hot", "top", "rated", "trending"),
    AUTHORS("author", "authors"),
    SERIES("series"),
    GENRES("category", "categories", "genre", "genres", "tag", "tags", "subject", "subjects"),
    LANGUAGES("language", "languages"),
    PUBLISHERS("publisher", "publishers"),
    SMART("magic", "smart"),
    SHELVES("shelf", "shelves", "collection", "collections"),
    LIBRARIES("library", "libraries"),
    ALL("all", "alphabetical", "books"),
    OTHER;

    companion object {
        fun of(link: OpdsNavigationLink): CatalogShelfKind {
            val words = words(link.title)
            if (words.size > MAX_TITLE_WORDS) return OTHER
            return entries.firstOrNull { kind -> kind.names.any { it in words } } ?: OTHER
        }

        /** A catalog's own description of a shelf, unless it only repeats the title. */
        fun usefulSubtitle(link: OpdsNavigationLink): String? {
            val subtitle = link.subtitle?.trim()?.ifEmpty { null } ?: return null
            val titleStems = words(link.title).map(::stem).toSet()
            val adds = words(subtitle).any { it !in FILLER && stem(it) !in titleStems }
            return subtitle.takeIf { adds }
        }

        private const val MAX_TITLE_WORDS = 3
        private val FILLER = setOf(
            "a", "all", "an", "and", "available", "book", "books", "browse", "by", "catalog", "from",
            "in", "of", "on", "personal", "sorted", "the", "this", "to", "view", "your"
        )

        private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        private fun stem(word: String) = word.take(5)
    }
}
