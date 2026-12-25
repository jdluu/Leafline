package com.jdluu.leafline.library.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.JsonParseException

@Database(
    entities = [
        BookEntity::class,
        BookmarkEntity::class,
        AnnotationEntity::class,
        CollectionEntity::class,
        BookCollectionCrossRef::class,
        ReadingSessionEntity::class,
        BookTextSettingsEntity::class,
        CatalogDownloadEntity::class
    ],
    version = 16,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class LeaflineDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun collectionDao(): CollectionDao
    abstract fun readingSessionDao(): ReadingSessionDao
    abstract fun bookTextSettingsDao(): BookTextSettingsDao
    abstract fun catalogDownloadDao(): CatalogDownloadDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN lastLocatorJson TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN coverPath TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bookId` TEXT NOT NULL, " +
                        "`locatorJson` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`label` TEXT)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` ON `bookmarks` (`bookId`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `annotations` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bookId` TEXT NOT NULL, " +
                        "`locatorJson` TEXT NOT NULL, " +
                        "`colorHex` TEXT NOT NULL, " +
                        "`note` TEXT, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_annotations_bookId` ON `annotations` (`bookId`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN koreaderHash TEXT")
                db.execSQL("ALTER TABLE books ADD COLUMN lastReadAtEpochMillis INTEGER")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collections` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAtEpochMillis` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_collection_cross_ref` (" +
                        "`collectionId` INTEGER NOT NULL, " +
                        "`bookStableId` TEXT NOT NULL, " +
                        "PRIMARY KEY(`collectionId`, `bookStableId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bcc_bookStableId` " +
                        "ON `book_collection_cross_ref` (`bookStableId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_collections_name` " +
                        "ON `collections` (`name`)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN readingStatus TEXT NOT NULL DEFAULT 'unread'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bookId` TEXT NOT NULL, " +
                        "`startTimeEpochMillis` INTEGER NOT NULL, " +
                        "`endTimeEpochMillis` INTEGER NOT NULL, " +
                        "`activeDurationMillis` INTEGER NOT NULL, " +
                        "`startProgression` REAL, " +
                        "`endProgression` REAL, " +
                        "`startLocatorJson` TEXT, " +
                        "`endLocatorJson` TEXT)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_sessions_bookId` " +
                        "ON `reading_sessions` (`bookId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_sessions_startTimeEpochMillis` " +
                        "ON `reading_sessions` (`startTimeEpochMillis`)"
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN rating INTEGER")
                db.execSQL("ALTER TABLE books ADD COLUMN tags TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN series TEXT")
                db.execSQL("ALTER TABLE books ADD COLUMN seriesIndex REAL")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_books_fileHash` " +
                        "ON `books` (`fileHash`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_books_lastReadAtEpochMillis` " +
                        "ON `books` (`lastReadAtEpochMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_books_readingStatus` " +
                        "ON `books` (`readingStatus`)"
                )
            }
        }

        fun tagsToCollectionsMigration(now: () -> Long = System::currentTimeMillis) = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val collectionIds = mutableMapOf<String, Long>()
                db.query("SELECT id, name FROM collections ORDER BY id").use { cursor ->
                    while (cursor.moveToNext()) {
                        collectionIds.putIfAbsent(tagKey(cursor.getString(1)), cursor.getLong(0))
                    }
                }
                val converters = Converters()
                val createdAt = now()
                db.query("SELECT stableId, tags FROM books WHERE tags != '[]' ORDER BY stableId").use { cursor ->
                    while (cursor.moveToNext()) {
                        val stableId = cursor.getString(0)
                        val tags = try {
                            (converters.toAuthors(cursor.getString(1) ?: "") as List<String>?).orEmpty()
                        } catch (_: JsonParseException) {
                            emptyList()
                        }
                        for (raw in tags) {
                            val name = raw.trim().removePrefix("#").trim()
                            if (name.isEmpty()) continue
                            val id = collectionIds.getOrPut(tagKey(name)) {
                                db.execSQL(
                                    "INSERT INTO collections (name, createdAtEpochMillis) VALUES (?, ?)",
                                    arrayOf<Any>(name, createdAt)
                                )
                                db.query("SELECT last_insert_rowid()").use { it.moveToFirst(); it.getLong(0) }
                            }
                            db.execSQL(
                                "INSERT OR IGNORE INTO book_collection_cross_ref (collectionId, bookStableId) VALUES (?, ?)",
                                arrayOf<Any>(id, stableId)
                            )
                        }
                    }
                }
                db.execSQL("UPDATE books SET tags = '[]'")
            }

            private fun tagKey(name: String) = name.trim().removePrefix("#").trim().lowercase()
        }

        val MIGRATION_12_13 = tagsToCollectionsMigration()

        /**
         * Drops the `tags` column that version 13 emptied. SQLite before Android 14
         * cannot drop a column, so the table is rebuilt with the same columns, key,
         * and indexes, minus `tags`.
         */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_text_settings` (`bookStableId` TEXT NOT NULL, " +
                        "`fontFamily` TEXT, `fontSize` REAL, `lineHeight` REAL, `pageMargins` REAL, " +
                        "`publisherStyles` INTEGER, `scroll` INTEGER, `hyphens` INTEGER, `columnCount` TEXT, " +
                        "PRIMARY KEY(`bookStableId`))"
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = "`stableId`, `title`, `authors`, `language`, `description`, `publisher`, " +
                    "`publishedAtEpochMillis`, `filePath`, `fileHash`, `addedAtEpochMillis`, `pageCount`, " +
                    "`lastLocatorJson`, `coverPath`, `koreaderHash`, `lastReadAtEpochMillis`, " +
                    "`readingStatus`, `rating`, `series`, `seriesIndex`"
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `books_new` (`stableId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`authors` TEXT NOT NULL, `language` TEXT, `description` TEXT, `publisher` TEXT, " +
                        "`publishedAtEpochMillis` INTEGER, `filePath` TEXT NOT NULL, `fileHash` TEXT NOT NULL, " +
                        "`addedAtEpochMillis` INTEGER, `pageCount` INTEGER, `lastLocatorJson` TEXT, " +
                        "`coverPath` TEXT, `koreaderHash` TEXT, `lastReadAtEpochMillis` INTEGER, " +
                        "`readingStatus` TEXT NOT NULL, `rating` INTEGER, `series` TEXT, `seriesIndex` REAL, " +
                        "PRIMARY KEY(`stableId`))"
                )
                db.execSQL("INSERT INTO `books_new` ($columns) SELECT $columns FROM `books`")
                db.execSQL("DROP TABLE `books`")
                db.execSQL("ALTER TABLE `books_new` RENAME TO `books`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_fileHash` ON `books` (`fileHash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_lastReadAtEpochMillis` ON `books` (`lastReadAtEpochMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_readingStatus` ON `books` (`readingStatus`)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_downloads` (`downloadUrl` TEXT NOT NULL, " +
                        "`catalogId` TEXT, `title` TEXT NOT NULL, `author` TEXT, `coverUrl` TEXT, " +
                        "`queuedAt` INTEGER NOT NULL, `state` TEXT NOT NULL, `attempts` INTEGER NOT NULL, " +
                        "`failure` TEXT, `failureMessage` TEXT, `bookStableId` TEXT, " +
                        "PRIMARY KEY(`downloadUrl`))"
                )
            }
        }

        val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16
        )

        fun build(context: Context): LeaflineDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LeaflineDatabase::class.java,
                "leafline-database"
            )
                .addMigrations(*ALL_MIGRATIONS)
                .build()
        }
    }
}
