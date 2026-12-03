package com.jdluu.leafline.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.hardcover.HardcoverPushOutcome
import com.jdluu.leafline.hardcover.HardcoverTrackingDecision
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.data.LibraryRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Background worker that pushes reading positions to whichever destinations the
 * reader has turned on.
 *
 * KOReader and Hardcover are independent: each is skipped when it is disabled, and
 * the worker does nothing at all when neither is enabled, so an unconfigured
 * install makes no network call.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // WorkManager can start this process cold, before any screen has loaded the
        // saved sync settings, so restore them here rather than relying on the UI.
        applicationContext.appContainer.restoreSyncConfig()
        val watermarks = SyncPushWatermarks.fromContext(applicationContext)
        val koreader = KoreaderSyncConfigStore.config?.takeIf { it.enabled }
        val hardcover = HardcoverConfigStore.config?.takeIf { it.enabled }
        if (koreader == null && hardcover == null) {
            Log.d(TAG, "No sync destination enabled - skipping")
            return Result.success()
        }

        val repository = try {
            applicationContext.appContainer.libraryRepository
        } catch (e: Exception) {
            Log.w(TAG, "Could not get repository", e)
            return Result.retry()
        }

        val allBooks = try {
            repository.getAllBooks().first()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read books", e)
            return Result.retry()
        }

        var pushed = 0
        var failed = 0

        if (koreader != null) {
            val koreaderResult = pushKoreader(repository, watermarks.booksToPush(SyncDestination.KOREADER, allBooks), watermarks)
            pushed += koreaderResult.first
            failed += koreaderResult.second
        }

        if (hardcover != null) {
            val hardcoverResult = pushHardcover(watermarks.booksToPush(SyncDestination.HARDCOVER, allBooks), watermarks)
            pushed += hardcoverResult.first
            failed += hardcoverResult.second
        }

        Log.d(TAG, "Background sync complete: $pushed pushed, $failed failed")
        return if (failed > 0 && pushed == 0) Result.retry() else Result.success()
    }

    private suspend fun pushKoreader(
        repository: LibraryRepository,
        books: List<com.jdluu.leafline.library.LibraryBook>,
        watermarks: SyncPushWatermarks
    ): Pair<Int, Int> {
        if (books.isEmpty()) return 0 to 0

        val chapters = ClosedBookChapters(applicationContext)
        val syncer = ProgressSyncer(
            api = applicationContext.appContainer.koreaderSyncApi,
            configSource = { KoreaderSyncConfigStore.config },
            repository = repository,
            deviceName = android.os.Build.MODEL ?: "Leafline",
            deviceId = SyncDeviceId.get(applicationContext),
            chapterIndexOf = { book, locatorJson -> chapters.chapterIndexOf(book.filePath, locatorJson) }
        )
        var pushed = 0
        var failed = 0

        for (book in books) {
            val readAt = book.lastReadAtEpochMillis ?: continue
            // When the page was read, not when this job ran: a stale push must not look
            // newer than another device's progress.
            when (val outcome = syncer.push(BookRef(book), book.lastLocatorJson, readAt)) {
                PushOutcome.Pushed -> {
                    watermarks.markPushed(SyncDestination.KOREADER, book.stableId, readAt)
                    pushed++
                }
                is PushOutcome.Failure -> {
                    Log.w(TAG, "Failed to push progress for ${book.title}: ${outcome.message}")
                    failed++
                }
                PushOutcome.Disabled, PushOutcome.Skipped -> Unit
            }
        }
        return pushed to failed
    }

    /**
     * Pushes reading state for every book read or finished since its last push. Books without an ISBN
     * cost no request: the syncer rejects them before touching the network.
     */
    private suspend fun pushHardcover(
        allBooks: List<com.jdluu.leafline.library.LibraryBook>,
        watermarks: SyncPushWatermarks
    ): Pair<Int, Int> {
        val syncer = applicationContext.appContainer.hardcoverSyncer
        val tracking = applicationContext.appContainer.hardcoverTracking
        var pushed = 0
        var failed = 0

        for (book in allBooks) {
            val changedAt = watermarks.changedAt(SyncDestination.HARDCOVER, book) ?: continue
            val percentage = book.lastLocatorJson?.let(ReadingProgressMath::percentageFromLocator)
            // A finished book needs no position: its status is the whole message.
            if (percentage == null && book.readingStatus != ReadingStatus.FINISHED) continue

            // The reader may have declined this book, or asked to be prompted about
            // it and not answered yet; in both cases nothing is sent.
            val decision = tracking.decide(book.stableId, BookIdentity.publicationOf(book.stableId))
            if (decision != HardcoverTrackingDecision.Track) continue

            val outcome = syncer.push(
                identifier = BookIdentity.publicationOf(book.stableId),
                status = book.readingStatus,
                progression = percentage?.div(100.0)
            )
            when (outcome) {
                HardcoverPushOutcome.Pushed,
                HardcoverPushOutcome.StatusOnly,
                HardcoverPushOutcome.FinishedRemote,
                HardcoverPushOutcome.KeptRead -> {
                    watermarks.markPushed(SyncDestination.HARDCOVER, book.stableId, changedAt)
                    pushed++
                }
                HardcoverPushOutcome.Unauthorized -> {
                    // Stop, and do not count this as a retryable failure: a rejected
                    // token stays rejected until the reader replaces it, so asking
                    // WorkManager to retry would loop forever. The settings row is
                    // where they can fix it.
                    Log.w(TAG, "Hardcover rejected the token - replace it in Settings")
                    break
                }
                HardcoverPushOutcome.RateLimited -> {
                    // The next scheduled run is an hour away; no backoff storm.
                    Log.d(TAG, "Hardcover rate limited; resuming next run")
                    break
                }
                is HardcoverPushOutcome.Failure -> {
                    Log.w(TAG, "Hardcover push failed for ${book.title}: $outcome")
                    failed++
                }
                HardcoverPushOutcome.Disabled,
                HardcoverPushOutcome.SkippedNoIsbn,
                HardcoverPushOutcome.NoMatchingEdition -> Unit
            }
        }
        return pushed to failed
    }


    companion object {
        private const val TAG = "SyncWorker"
        private const val WORK_NAME = "bg_progress_sync"

        /**
         * Schedules or cancels the job to match the settings in
         * [KoreaderSyncConfigStore] and [HardcoverConfigStore].
         */
        fun updateSchedule(context: Context) {
            if (isBackgroundSyncNeeded(KoreaderSyncConfigStore.config, HardcoverConfigStore.config)) {
                schedule(context)
            } else {
                cancel(context)
            }
        }

        /** Schedule the periodic sync job (once per hour, network required). */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SyncWorker>(
                1, TimeUnit.HOURS,
                15, TimeUnit.MINUTES // 15-min flex interval
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    1, TimeUnit.MINUTES
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
            Log.d(TAG, "Background sync scheduled (hourly)")
        }

        /** Cancel the periodic sync. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.d(TAG, "Background sync cancelled")
        }
    }
}
