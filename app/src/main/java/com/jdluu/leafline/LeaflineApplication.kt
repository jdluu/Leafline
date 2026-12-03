package com.jdluu.leafline

import android.app.Application
import android.util.Log
import com.jdluu.leafline.di.AppContainer
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.library.cover.BitmapMemoryCache
import com.jdluu.leafline.sync.KoreaderSyncConfigStore
import com.jdluu.leafline.sync.SyncWorker
import com.jdluu.leafline.sync.isBackgroundSyncNeeded
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Application entry point.
 *
 * Startup-time policy (#26): Application.onCreate runs on the main thread
 * before the first frame, so everything here must be cheap. WorkManager's
 * initialization and the periodic-sync enqueue are deferred to a background
 * coroutine; they are not needed until after first frame, and the sync is
 * hourly anyway.
 */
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
                // Only ever schedules: if the settings could not be read this time,
                // a job that is already there must survive.
                if (isBackgroundSyncNeeded(KoreaderSyncConfigStore.config, HardcoverConfigStore.config)) {
                    SyncWorker.schedule(app)
                }
            } catch (e: Exception) {
                Log.w("LeaflineApp", "Failed to schedule background sync", e)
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
