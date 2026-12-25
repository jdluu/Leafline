package com.jdluu.leafline.opds

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.library.data.local.LeaflineDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File

internal fun inMemoryDatabase(): LeaflineDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), LeaflineDatabase::class.java)
        .allowMainThreadQueries()
        .build()

internal fun idleDownloadQueue(client: OpdsClient, repository: LibraryRepository) = OpdsDownloadQueue(
    dao = inMemoryDatabase().catalogDownloadDao(),
    downloader = OpdsBookDownloader(
        context = ApplicationProvider.getApplicationContext<Application>(),
        opdsClient = client,
        importer = object : EpubImporter {
            override suspend fun importEpub(file: File, fileHash: String) = null
        },
        importReconciler = LibraryImportReconciler(repository) {}
    ),
    scope = CoroutineScope(Dispatchers.IO),
    catalog = { null },
    isOnline = { true },
    startWork = {}
)
