package com.jdluu.leafline.reader.sync

import com.jdluu.leafline.runCatchingUnlessCancelled
import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.LifecycleCoroutineScope
import com.jdluu.leafline.R
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.sync.BookRef
import com.jdluu.leafline.sync.KoreaderSyncApi
import com.jdluu.leafline.sync.KoreaderSyncConfigStore
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.reader.ui.SyncConflictState
import com.jdluu.leafline.sync.ProgressSyncer
import com.jdluu.leafline.sync.PullOutcome
import com.jdluu.leafline.sync.PushOutcome
import com.jdluu.leafline.sync.ReadingProgressMath
import com.jdluu.leafline.sync.SyncDestination
import com.jdluu.leafline.sync.SyncDeviceId
import com.jdluu.leafline.sync.SyncPushWatermarks
import com.jdluu.leafline.sync.normalizeTimestampToMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Locator

/**
 * Owns the reader-side KOReader progress sync flow: creating the syncer,
 * pulling remote progress on book open, presenting conflict sheets, and
 * pushing progress when the reader closes.
 *
 * The activity supplies lambdas for navigator access and UI effects so this
 * class stays free of Activity references where possible.
 */
class ReaderSyncManager(
    private val context: Context,
    private val scope: LifecycleCoroutineScope,
    private val libraryRepository: LibraryRepository,
    private val syncApi: KoreaderSyncApi,
    private val currentBookProvider: () -> LibraryBook?,
    private val currentLocatorProvider: () -> Locator?,
    private val goToLocator: (Locator) -> Unit,
    private val locatorForProgression: suspend (Double) -> Locator? = { null },
    private val onConflictState: (SyncConflictState?) -> Unit,
    private val onSnackbar: (String) -> Unit = {},
    private val onOpenNextBook: ((LibraryBook) -> Unit)? = null,
) {
    lateinit var progressSyncer: ProgressSyncer
        private set

    private val watermarks by lazy { SyncPushWatermarks.fromContext(context) }

    fun initialize() {
        progressSyncer = createProgressSyncer()
    }

    private fun createProgressSyncer(): ProgressSyncer {
        val deviceId = SyncDeviceId.get(context)
        return ProgressSyncer(
            api = syncApi,
            configSource = { KoreaderSyncConfigStore.config },
            repository = libraryRepository,
            deviceName = Build.MODEL ?: "Leafline",
            deviceId = deviceId
        )
    }

    suspend fun pullRemoteProgress() {
        // Opening a book from a notification or a restored task can precede the
        // application's own restore, so make sure the saved settings are loaded.
        withContext(Dispatchers.IO) { context.appContainer.restoreSyncConfig() }
        val book = currentBookProvider() ?: return
        when (val outcome = progressSyncer.pull(BookRef(book))) {
            is PullOutcome.RemoteAhead -> presentRemoteProgress(outcome)
            is PullOutcome.Failure -> onSnackbar(context.getString(R.string.sync_progress_failed, outcome.message))
            else -> Unit
        }
    }

    private fun presentRemoteProgress(outcome: PullOutcome.RemoteAhead) {
        val remote = outcome.remote
        val localProgress = currentLocatorProvider()?.let { locator ->
            ReadingProgressMath.percentageFromLocator(locator.toJSON().toString())
        }
        // The exact position belongs to the other device's layout, so jump by percentage.
        val progression = RemoteProgressTarget.progressionFromPercentage(outcome.remotePercentage)
        onConflictState(
            SyncConflictState(
                localPercentage = localProgress,
                remotePercentage = outcome.remotePercentage,
                remoteDevice = remote.device,
                remoteTimestamp = remote.timestamp?.let(::normalizeTimestampToMillis),
                onJump = {
                    if (progression == null) {
                        onSnackbar(context.getString(R.string.sync_no_remote_position))
                    } else {
                        scope.launch {
                            val locator = runCatching { locatorForProgression(progression) }.getOrNull()
                            if (locator != null) {
                                goToLocator(locator)
                            } else {
                                onSnackbar(context.getString(R.string.sync_position_not_found))
                            }
                        }
                    }
                }
            )
        )
    }

    fun pushProgressOnExit() {
        val book = currentBookProvider() ?: return
        val locator = currentLocatorProvider() ?: return
        val locatorJson = locator.toJSON().toString()
        scope.launch {
            val outcome = try {
                withContext(NonCancellable) { progressSyncer.push(BookRef(book), locatorJson) }
            } catch (e: Exception) {
                PushOutcome.Failure(com.jdluu.leafline.sync.koreaderSyncFailure(e))
            }
            if (outcome is PushOutcome.Pushed) {
                watermarks.markPushed(SyncDestination.KOREADER, book.stableId, System.currentTimeMillis())
            }
            // The book is closing, and a toast stops at two lines, so it says only what
            // happened; the reader's own sync message carries the reason.
            val closingNote = when (outcome) {
                is PushOutcome.Failure -> R.string.sync_progress_not_synced
                PushOutcome.NotOnServer -> R.string.sync_progress_book_not_on_server
                else -> null
            }
            if (closingNote != null) {
                Toast.makeText(context, context.getString(closingNote), Toast.LENGTH_SHORT).show()
            }

            // Hardcover is a separate destination with its own opt-in; a failure
            // there must not change what the KOReader path just reported. With it off,
            // closing a book does no Hardcover work at all: the in-memory switch is read
            // before any of its storage is built or read.
            if (HardcoverConfigStore.config?.enabled != true) return@launch
            // Teardown push: the reader is closing, so this must not be cancelled with it.
            withContext(NonCancellable + Dispatchers.IO) { runCatching {
                val tracking = context.appContainer.hardcoverTracking
                val decision = tracking.decide(
                    book.stableId,
                    BookIdentity.publicationOf(book.stableId)
                )
                if (decision == com.jdluu.leafline.hardcover.HardcoverTrackingDecision.Track) {
                    val progress = ReadingProgressMath.percentageFromLocator(locatorJson)
                    val hardcoverOutcome = context.appContainer.hardcoverSyncer.push(
                        identifier = BookIdentity.publicationOf(book.stableId),
                        status = book.readingStatus,
                        progression = progress?.div(100.0)
                    )
                    if (hardcoverOutcome.isSettled) {
                        watermarks.markPushed(SyncDestination.HARDCOVER, book.stableId, System.currentTimeMillis())
                    }
                }
            } }
        }
    }

    /** The next unread book in [book]'s series, if the library has one. */
    suspend fun nextInSeries(book: LibraryBook): LibraryBook? = runCatchingUnlessCancelled {
        book.nextInSeries(libraryRepository.getAllBooks().first())
    }.getOrNull()

    /** Marks [book] finished and, when given, opens [next] in place of this reader. */
    fun markFinished(book: LibraryBook, next: LibraryBook? = null) {
        scope.launch {
            withContext(NonCancellable) {
                libraryRepository.setReadingStatus(book.stableId, ReadingStatus.FINISHED)
            }
            if (next != null) onOpenNextBook?.invoke(next)
        }
    }

    companion object {
        private const val TAG = "ReaderSyncManager"
    }
}
