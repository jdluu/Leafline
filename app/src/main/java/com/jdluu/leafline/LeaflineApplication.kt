package com.jdluu.leafline

import android.app.Application
import android.util.Log
import com.jdluu.leafline.di.AppContainer
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.library.StagingFileSweep
import com.jdluu.leafline.library.cover.BitmapMemoryCache
import com.jdluu.leafline.sync.KoreaderSyncConfigStore
import com.jdluu.leafline.sync.SyncWorker
import com.jdluu.leafline.sync.isBackgroundSyncNeeded
import com.jdluu.leafline.shortcut.ContinueReading
import com.jdluu.leafline.shortcut.ContinueReadingShortcut
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class LeaflineApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        val app = this
        CoroutineScope(Dispatchers.Default).launch {
            try {
                app.appContainer.restoreSyncConfig()
                if (isBackgroundSyncNeeded(KoreaderSyncConfigStore.config, HardcoverConfigStore.config)) {
                    SyncWorker.schedule(app)
                }
            } catch (e: Exception) {
                Log.w("LeaflineApp", "Failed to schedule background sync", e)
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { StagingFileSweep.sweep(app.filesDir, System.currentTimeMillis()) }
                .onFailure { Log.w("LeaflineApp", "Could not sweep abandoned imports", it) }
        }
        app.appContainer.applicationScope.launch {
            app.appContainer.libraryRepository.getRecentlyReadBooks(1)
                .map { books -> ContinueReading.from(books.firstOrNull()) }
                .distinctUntilChanged()
                .collect { book ->
                    runCatching { ContinueReadingShortcut.publish(app, book) }
                        .onFailure { Log.w("LeaflineApp", "Could not update the shortcut", it) }
                }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        BitmapMemoryCache.onTrimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        BitmapMemoryCache.clear()
    }
}
