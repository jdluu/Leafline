package com.jdluu.leafline.reader.sync

import android.app.AlertDialog
import android.content.Context
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.LifecycleCoroutineScope
import com.jdluu.leafline.library.ReadingStatus
import com.jdluu.leafline.library.data.LibraryRepository
import com.jdluu.leafline.sync.BookRef
import com.jdluu.leafline.sync.KoreaderSyncApi
import com.jdluu.leafline.sync.KoreaderSyncConfigStore
import com.jdluu.leafline.di.appContainer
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
import com.jdluu.leafline.hardcover.HardcoverPushOutcome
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
            is PullOutcome.Failure -> onSnackbar("Progress sync failed: ${outcome.message}")
            else -> Unit
        }
    }

    private fun presentRemoteProgress(outcome: PullOutcome.RemoteAhead) {
        val remote = outcome.remote
        val localProgress = currentLocatorProvider()?.let { locator ->
            ReadingProgressMath.percentageFromLocator(locator.toJSON().toString())
        }
        val target = remote.progress?.let { json ->
            try {
                Locator.fromJSON(org.json.JSONObject(json))
            } catch (e: Exception) {
                null
            }
        }
        if (target == null) {
            onConflictState(
                SyncConflictState(
                    localPercentage = localProgress,
                    remotePercentage = outcome.remotePercentage,
                    remoteDevice = remote.device,
                    remoteTimestamp = remote.timestamp,
                    onJump = {}
                )
            )
            return
        }
        onConflictState(
            SyncConflictState(
                localPercentage = localProgress,
                remotePercentage = outcome.remotePercentage,
                remoteDevice = remote.device,
                remoteTimestamp = remote.timestamp,
                onJump = { goToLocator(target) }
            )
        )
    }

    fun pushProgressOnExit(onMarkFinishedPrompt: (LibraryBook, Double) -> Unit) {
        val book = currentBookProvider() ?: return
        val locator = currentLocatorProvider() ?: return
        val locatorJson = locator.toJSON().toString()
        scope.launch {
            val outcome = try {
                withContext(NonCancellable) { progressSyncer.push(BookRef(book), locatorJson) }
            } catch (e: Exception) {
                PushOutcome.Failure(e.message ?: "Pushing progress failed")
            }
            if (outcome is PushOutcome.Pushed) {
                watermarks.markPushed(SyncDestination.KOREADER, book.stableId, System.currentTimeMillis())
            }
            if (outcome is PushOutcome.Failure) {
                Toast.makeText(
                    context,
                    "Progress sync failed: ${outcome.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }

            // Hardcover is a separate destination with its own opt-in; a failure
            // there must not change what the KOReader path just reported.
            // Teardown push: the reader is closing, so this must not be cancelled with it.
            withContext(NonCancellable) { runCatching {
                val config = context.appContainer.hardcoverConfigStore
                val tracking = context.appContainer.hardcoverTracking
                val decision = tracking.decide(
                    book.stableId,
                    BookIdentity.publicationOf(book.stableId)
                )
                if (config.load()?.enabled == true &&
                    decision == com.jdluu.leafline.hardcover.HardcoverTrackingDecision.Track
                ) {
                    val progress = ReadingProgressMath.percentageFromLocator(locatorJson)
                    val hardcoverOutcome = context.appContainer.hardcoverSyncer.push(
                        identifier = BookIdentity.publicationOf(book.stableId),
                        status = book.readingStatus,
                        progression = progress?.div(100.0)
                    )
                    if (hardcoverOutcome == HardcoverPushOutcome.Pushed ||
                        hardcoverOutcome == HardcoverPushOutcome.StatusOnly ||
                        hardcoverOutcome == HardcoverPushOutcome.FinishedRemote
                    ) {
                        watermarks.markPushed(SyncDestination.HARDCOVER, book.stableId, System.currentTimeMillis())
                    }
                }
            } }
        }

        // Auto-suggest FINISHED status when progress >= 98%
        val progress = ReadingProgressMath.percentageFromLocator(locatorJson)
        if (progress != null && progress >= 98.0 && book.readingStatus == ReadingStatus.READING) {
            onMarkFinishedPrompt(book, progress)
        }
    }

    fun showMarkFinishedDialog(book: LibraryBook, progress: Double) {
        scope.launch {
            val nextBook = runCatching {
                book.nextInSeries(libraryRepository.getAllBooks().first())
            }.getOrNull()
            val message = buildString {
                append("You're at ${progress.toInt()}% — looks like you've finished this book.")
                if (nextBook != null) {
                    val seriesLabel = nextBook.formattedSeries()?.let { " ($it)" }.orEmpty()
                    append("\n\nNext in series: ${nextBook.title}$seriesLabel")
                }
            }
            val builder = AlertDialog.Builder(context)
                .setTitle("Mark as finished?")
                .setMessage(message)
                .setPositiveButton("Mark finished") { _, _ ->
                    scope.launch {
                        libraryRepository.setReadingStatus(book.stableId, ReadingStatus.FINISHED)
                    }
                }
                .setNegativeButton("Keep reading") { _, _ -> }
            if (nextBook != null && onOpenNextBook != null) {
                builder.setNeutralButton("Finish & read next") { _, _ ->
                    scope.launch {
                        libraryRepository.setReadingStatus(book.stableId, ReadingStatus.FINISHED)
                        onOpenNextBook.invoke(nextBook)
                    }
                }
            }
            builder.show()
        }
    }

    companion object {
        private const val TAG = "ReaderSyncManager"
    }
}
