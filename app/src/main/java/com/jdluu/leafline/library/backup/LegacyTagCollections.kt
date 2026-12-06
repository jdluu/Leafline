package com.jdluu.leafline.library.backup

/**
 * Backups written before tags became collections carry a tag list on each book.
 * Restoring one turns every tag into a collection, the same way the database
 * migration did: a tag joins the collection of the same name, ignoring case and a
 * leading `#`, and otherwise becomes a collection named as first spelled.
 */
internal object LegacyTagCollections {

    fun merge(collections: List<CollectionBackup>, books: List<BookBackup>): List<CollectionBackup> {
        val merged = LinkedHashMap<String, CollectionBackup>()
        collections.forEach { collection ->
            val key = key(collection.name)
            val existing = merged[key]
            merged[key] = existing?.copy(bookStableIds = (existing.bookStableIds + collection.bookStableIds).distinct())
                ?: collection
        }
        books.forEach { book ->
            book.tags.forEach { raw ->
                val name = clean(raw)
                if (name.isEmpty()) return@forEach
                val key = key(name)
                val existing = merged[key] ?: CollectionBackup(name = name)
                if (book.stableId !in existing.bookStableIds) {
                    merged[key] = existing.copy(bookStableIds = existing.bookStableIds + book.stableId)
                }
            }
        }
        return merged.values.toList()
    }

    fun key(name: String): String = clean(name).lowercase()

    private fun clean(name: String): String = name.trim().removePrefix("#").trim()
}
