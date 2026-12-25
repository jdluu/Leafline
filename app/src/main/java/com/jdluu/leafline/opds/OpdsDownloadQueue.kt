package com.jdluu.leafline.opds

import com.jdluu.leafline.library.data.local.CatalogDownloadDao
import com.jdluu.leafline.library.data.local.CatalogDownloadEntity
import com.jdluu.leafline.opds.model.DownloadFailure
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class QueuedDownload(
    val url: String,
    val title: String,
    val author: String?,
    val status: DownloadStatus
)

class OpdsDownloadQueue(
    private val dao: CatalogDownloadDao,
    private val downloader: OpdsBookDownloader,
    private val scope: CoroutineScope,
    private val catalog: (id: String) -> OpdsFeedSource?,
    private val isOnline: () -> Boolean,
    private val startWork: () -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { delay(it) }
) {

    private val live = MutableStateFlow<Map<String, DownloadStatus>>(emptyMap())

    val downloads: Flow<List<QueuedDownload>> = combine(dao.observeAll(), live) { rows, active ->
        rows.map { QueuedDownload(it.downloadUrl, it.title, it.author, statusOf(it, active)) }
    }.conflate().distinctUntilChanged()

    private val runMutex = Mutex()
    private val stateMutex = Mutex()
    private var running = false
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val deferred = ConcurrentHashMap.newKeySet<String>()
    private val strikes = ConcurrentHashMap<String, Int>()

    @Volatile
    private var offline = false

    fun add(books: List<OpdsBook>, catalogId: String?): Job = scope.launch {
        val queuedAt = now()
        val rows = books.mapNotNull { book ->
            val url = book.downloadUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CatalogDownloadEntity(
                downloadUrl = url,
                catalogId = catalogId,
                title = book.title,
                author = book.author,
                coverUrl = book.coverUrl,
                queuedAt = queuedAt
            )
        }
        if (rows.isEmpty()) return@launch
        dao.enqueue(rows)
        rows.forEach { deferred.remove(it.downloadUrl) }
        catalogId?.let(strikes::remove)
        resume()
    }

    fun retryFailed(): Job = scope.launch {
        dao.retryFailed()
        deferred.clear()
        strikes.clear()
        resume()
    }

    fun cancel(url: String): Job = scope.launch { drop(listOf(url)) }

    fun cancelAll(): Job = scope.launch {
        val urls = dao.waiting().map { it.downloadUrl }
        dao.deleteWaiting()
        drop(urls)
    }

    fun cancelCatalog(catalogId: String): Job = scope.launch { drop(dao.unfinishedUrls(catalogId)) }

    fun networkRuleChanged(): Job = scope.launch {
        if (dao.waiting().isNotEmpty()) startWork()
    }

    fun clearSettled(): Job = scope.launch { dao.deleteSettled() }

    private suspend fun drop(urls: List<String>) {
        urls.forEach { url ->
            dao.delete(url)
            jobs[url]?.cancelAndJoin()
            downloader.discardPartial(url)
        }
    }

    private suspend fun resume() = stateMutex.withLock {
        if (running) wake.trySend(Unit) else startWork()
    }

    /** Downloads until nothing is left to try now. Returns whether some books should be tried again later. */
    suspend fun run(): Boolean = runMutex.withLock {
        deferred.clear()
        strikes.clear()
        offline = false
        stateMutex.withLock { running = true }
        try {
            downloader.discardPartialsExcept(dao.urls())
            coroutineScope {
                while (true) {
                    while (jobs.size < PARALLEL_DOWNLOADS) {
                        val next = nextReady() ?: break
                        val job = launch(start = CoroutineStart.LAZY) { download(next) }
                        jobs[next.downloadUrl] = job
                        job.invokeOnCompletion {
                            live.update { it - next.downloadUrl }
                            jobs.remove(next.downloadUrl)
                            wake.trySend(Unit)
                        }
                        job.start()
                    }
                    if (jobs.isEmpty() && finishIfIdle()) break
                    wake.receive()
                }
            }
            dao.waiting().isNotEmpty()
        } finally {
            withContext(NonCancellable) { stateMutex.withLock { running = false } }
        }
    }

    private suspend fun finishIfIdle(): Boolean = stateMutex.withLock {
        if (nextReady() != null) {
            wake.trySend(Unit)
            false
        } else {
            running = false
            true
        }
    }

    private suspend fun nextReady(): CatalogDownloadEntity? {
        // Read before the query: a book that settles during it is still listed as waiting.
        val started = jobs.keys.toSet()
        val waiting = dao.waiting()
        if (offline) return null
        return waiting.firstOrNull {
            it.downloadUrl !in started &&
                it.downloadUrl !in deferred &&
                (strikes[it.catalogId.orEmpty()] ?: 0) < STRIKES_BEFORE_PAUSE
        }
    }

    private suspend fun download(row: CatalogDownloadEntity) {
        val url = row.downloadUrl
        val source = row.catalogId?.let(catalog)
        val request = BookDownload(url = url, title = row.title, coverUrl = row.coverUrl, queuedAt = row.queuedAt)
        var message: String? = null
        for (wait in WAITS_BEFORE_TRIES) {
            if (wait > 0) pause(wait)
            setLive(url, DownloadStatus.Downloading(0f))
            val outcome = downloader.download(
                request = request,
                authHeader = OpdsAuthScope.headerFor(url, source?.url, source?.authHeader()),
                coverAuthHeader = OpdsAuthScope.headerFor(row.coverUrl, source?.url, source?.authHeader()),
                onProgress = { setLive(url, DownloadStatus.Downloading(it)) },
                onImporting = { setLive(url, DownloadStatus.Importing) },
                onAdded = { dao.markDone(url, it.stableId) }
            )
            when (outcome) {
                is DownloadOutcome.Added -> {
                    strikes.remove(row.catalogId.orEmpty())
                    return
                }
                is DownloadOutcome.Failed -> {
                    withContext(NonCancellable) { dao.markFailed(url, outcome.reason.name, outcome.message) }
                    return
                }
                is DownloadOutcome.Interrupted -> {
                    if (!isOnline()) {
                        offline = true
                        return
                    }
                    message = outcome.message
                }
            }
        }
        giveUpForNow(row, message)
    }

    private suspend fun giveUpForNow(row: CatalogDownloadEntity, message: String?) {
        deferred += row.downloadUrl
        val attempts = row.attempts + 1
        dao.setAttempts(row.downloadUrl, attempts)
        val catalogStrikes = strikes.merge(row.catalogId.orEmpty(), 1, Int::plus) ?: 1
        if (catalogStrikes >= STRIKES_BEFORE_PAUSE) dao.raiseAttempts(row.catalogId, attempts)
        dao.failExhausted(row.catalogId, MAX_ATTEMPTS, DownloadFailure.FAILED.name, message)
    }

    private fun setLive(url: String, status: DownloadStatus) = live.update { it + (url to status) }

    private fun statusOf(row: CatalogDownloadEntity, active: Map<String, DownloadStatus>): DownloadStatus =
        when (row.state) {
            CatalogDownloadEntity.STATE_DONE -> DownloadStatus.Success(row.bookStableId.orEmpty())
            CatalogDownloadEntity.STATE_FAILED -> DownloadStatus.Error(
                DownloadFailure.entries.firstOrNull { it.name == row.failure } ?: DownloadFailure.FAILED,
                row.failureMessage
            )
            else -> active[row.downloadUrl] ?: DownloadStatus.Waiting
        }

    companion object {
        internal const val PARALLEL_DOWNLOADS = 3
        internal const val MAX_ATTEMPTS = 6
        private const val STRIKES_BEFORE_PAUSE = 3
        private val WAITS_BEFORE_TRIES = listOf(0L, 1_000L, 5_000L)
    }
}
