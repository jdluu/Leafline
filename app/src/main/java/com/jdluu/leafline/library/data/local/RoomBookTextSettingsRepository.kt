package com.jdluu.leafline.library.data.local

import com.jdluu.leafline.library.data.BookTextSettings
import com.jdluu.leafline.library.data.BookTextSettingsRepository

class RoomBookTextSettingsRepository(
    private val dao: BookTextSettingsDao
) : BookTextSettingsRepository {

    override suspend fun get(bookId: String): BookTextSettings? = dao.get(bookId)?.toDomain()

    override suspend fun set(bookId: String, settings: BookTextSettings?) {
        if (settings == null) {
            dao.deleteForBook(bookId)
        } else {
            dao.upsert(BookTextSettingsEntity.from(bookId, settings))
        }
    }

    override suspend fun getAll(): Map<String, BookTextSettings> =
        dao.getAll().associate { it.bookStableId to it.toDomain() }
}
