package com.jdluu.leafline.library.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface BookTextSettingsDao {
    @Query("SELECT * FROM book_text_settings WHERE bookStableId = :bookStableId")
    suspend fun get(bookStableId: String): BookTextSettingsEntity?

    @Query("SELECT * FROM book_text_settings")
    suspend fun getAll(): List<BookTextSettingsEntity>

    @Upsert
    suspend fun upsert(entity: BookTextSettingsEntity)

    @Query("DELETE FROM book_text_settings WHERE bookStableId = :bookStableId")
    suspend fun deleteForBook(bookStableId: String): Int
}
