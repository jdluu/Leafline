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

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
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

        val syncer = ProgressSyncer(
            api = applicationContext.appContainer.koreaderSyncApi,
            configSource = { KoreaderSyncConfigStore.config },
            repository = repository,
            deviceName = android.os.Build.MODEL ?: "Leafline",
            deviceId = SyncDeviceId.get(applicationContext)
        )
        var pushed = 0
        var failed = 0

        for (book in books) {
            val readAt = book.lastReadAtEpochMillis ?: continue
            when (val outcome = syncer.push(BookRef(book), book.lastLocatorJson, readAt)) {
                PushOutcome.Pushed -> {
                    watermarks.markPushed(SyncDestination.KOREADER, book.stableId, readAt)
                    pushed++
                }
                is PushOutcome.Failure -> {
                    Log.w(TAG, "Failed to push progress for ${book.title}: ${outcome.message}")
                    failed++
                }
                PushOutcome.Disabled, PushOutcome.Skipped, PushOutcome.NotOnServer -> Unit
            }
        }
        return pushed to failed
    }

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
            if (percentage == null && book.readingStatus != ReadingStatus.FINISHED) continue

            val decision = tracking.decide(book.stableId, BookIdentity.publicationOf(book.stableId))
            if (decision != HardcoverTrackingDecision.Track) continue

            val outcome = syncer.push(
                identifier = BookIdentity.publicationOf(book.stableId),
                status = book.readingStatus,
                progression = percentage?.div(100.0)
            )
            tracking.rememberOutcome(book.stableId, outcome)
            when (outcome) {
                HardcoverPushOutcome.Pushed,
                HardcoverPushOutcome.StatusOnly,
                HardcoverPushOutcome.FinishedRemote,
                HardcoverPushOutcome.KeptRead -> {
                    watermarks.markPushed(SyncDestination.HARDCOVER, book.stableId, changedAt)
                    pushed++
                }
                HardcoverPushOutcome.Unauthorized -> {
                    Log.w(TAG, "Hardcover rejected the token - replace it in Settings")
                    break
                }
                HardcoverPushOutcome.RateLimited -> {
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

        fun updateSchedule(context: Context) {
            if (isBackgroundSyncNeeded(KoreaderSyncConfigStore.config, HardcoverConfigStore.config)) {
                schedule(context)
            } else {
                cancel(context)
            }
        }

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SyncWorker>(
                1, TimeUnit.HOURS,
                15, TimeUnit.MINUTES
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

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Log.d(TAG, "Background sync cancelled")
        }
    }
}
