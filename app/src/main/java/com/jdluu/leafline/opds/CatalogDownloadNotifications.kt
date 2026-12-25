package com.jdluu.leafline.opds

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import com.jdluu.leafline.MainActivity
import com.jdluu.leafline.R

class CatalogDownloadNotifications(private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.download_channel_description)
                setShowBadge(false)
            }
        )
    }

    fun progress(batch: DownloadBatch): Notification {
        val cancel = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, CatalogDownloadCancelReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return base()
            .setContentTitle(
                context.resources.getQuantityString(
                    R.plurals.download_notification_progress, batch.total, batch.finished, batch.total
                )
            )
            .setContentText(batch.currentTitle)
            .setProgress(batch.total, batch.finished, batch.finished == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
                    context.getString(R.string.download_cancel_all),
                    cancel
                ).build()
            )
            .build()
    }

    fun showProgress(batch: DownloadBatch) = manager.notify(PROGRESS_ID, progress(batch))

    fun clearProgress() = manager.cancel(PROGRESS_ID)

    fun showSummary(batch: DownloadBatch) {
        if (batch.finished + batch.failed < 2) return
        val resources = context.resources
        val added = resources.getQuantityString(R.plurals.download_notification_added, batch.finished, batch.finished)
        val failed = resources.getQuantityString(R.plurals.download_notification_failed, batch.failed, batch.failed)
        manager.notify(
            SUMMARY_ID,
            base()
                .setContentTitle(if (batch.finished > 0) added else failed)
                .setContentText(if (batch.finished > 0 && batch.failed > 0) failed else null)
                .setAutoCancel(true)
                .build()
        )
    }

    private fun base() = Notification.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_leaf)
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                0,
                MainActivity.downloadsIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

    companion object {
        const val PROGRESS_ID = 7301
        private const val SUMMARY_ID = 7302
        private const val CHANNEL_ID = "leafline_catalog_downloads"
    }
}
