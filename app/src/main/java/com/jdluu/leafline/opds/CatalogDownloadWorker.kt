package com.jdluu.leafline.opds

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jdluu.leafline.di.appContainer
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class CatalogDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = coroutineScope {
        val queue = applicationContext.appContainer.downloadQueue
        val notifications = CatalogDownloadNotifications(applicationContext)
        if (queue.downloads.first().none { it.status.isActive }) return@coroutineScope Result.success()

        holdForeground(notifications, DownloadBatch.of(queue.downloads.first()))
        val updates = launch {
            val batches = queue.downloads.map(DownloadBatch::of).stateIn(this)
            var shown: DownloadBatch? = null
            var ticks = 0
            while (true) {
                val batch = batches.value
                // Reposted unchanged now and then: Android drops it while notifications are off.
                if (batch.remaining > 0 && (batch != shown || ticks % REPOST_EVERY_TICKS == 0)) {
                    notifications.showProgress(batch)
                    shown = batch
                }
                ticks++
                delay(NOTIFICATION_INTERVAL_MILLIS)
            }
        }
        val tryAgainLater = try {
            queue.run()
        } finally {
            updates.cancel()
            notifications.clearProgress()
        }

        if (tryAgainLater) {
            Result.retry()
        } else {
            notifications.showSummary(DownloadBatch.of(queue.downloads.first()))
            Result.success()
        }
    }

    private suspend fun holdForeground(notifications: CatalogDownloadNotifications, batch: DownloadBatch) {
        val notification = notifications.progress(batch)
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(CatalogDownloadNotifications.PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(CatalogDownloadNotifications.PROGRESS_ID, notification)
        }
        try {
            setForeground(info)
        } catch (e: IllegalStateException) {
            // Android 12+ refuses this when the job restarts in the background; it then runs as an ordinary job.
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.i(TAG, "Downloading without a foreground service", e)
        }
    }

    companion object {
        private const val TAG = "CatalogDownloadWorker"
        private const val WORK_NAME = "catalog_downloads"
        private const val NOTIFICATION_INTERVAL_MILLIS = 1_000L
        private const val REPOST_EVERY_TICKS = 3

        fun start(context: Context, wifiOnly: Boolean) {
            val network = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request = OneTimeWorkRequestBuilder<CatalogDownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

class CatalogDownloadCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        context.appContainer.downloadQueue.cancelAll().invokeOnCompletion { pending.finish() }
    }
}
