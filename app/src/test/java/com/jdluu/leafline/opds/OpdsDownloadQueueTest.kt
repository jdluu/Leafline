package com.jdluu.leafline.opds

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.jdluu.leafline.EpubImporter
import com.jdluu.leafline.library.BookIdentity
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.library.data.LibraryRepositoryImpl
import com.jdluu.leafline.library.data.local.RoomBookDataSource
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class OpdsDownloadQueueTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val database = inMemoryDatabase()
    private val repository = LibraryRepositoryImpl(RoomBookDataSource(database), database.collectionDao())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = ScriptedClient()
    private val starts = AtomicInteger()
    private var online = true
    private var importGate: CompletableDeferred<Unit>? = null

    @Volatile
    private var importing = false

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun `every queued book reaches the library, three at a time`() = runTimed {
        val queue = queue()
        queue.add(books(10), "home").join()
        client.gate = CompletableDeferred()

        val run = scope.async { queue.run() }
        client.awaitRunning(3)
        assertEquals(7, queue.downloads.first().count { it.status == DownloadStatus.Waiting })
        client.gate!!.complete(Unit)

        assertFalse("Nothing is left to retry", run.await())
        assertEquals(10, repository.getAllBooks().first().size)
        assertTrue(queue.downloads.first().all { it.status is DownloadStatus.Success })
        assertEquals(3, client.mostAtOnce.get())
    }

    @Test
    fun `a long queue asks for each book once`() = runTimed {
        val queue = queue()
        queue.add(books(200), "home").join()

        assertFalse(queue.run())

        assertEquals(200, client.asked.size)
        assertEquals(200, repository.getAllBooks().first().size)
    }

    @Test
    fun `a book added while others download joins the same run`() = runTimed {
        val queue = queue()
        queue.add(books(1), "home").join()
        client.gate = CompletableDeferred()
        val run = scope.async { queue.run() }
        client.awaitRunning(1)

        queue.add(listOf(book(2)), "home").join()
        client.awaitRunning(2)
        client.gate!!.complete(Unit)

        run.await()
        assertEquals(2, repository.getAllBooks().first().size)
        assertEquals("Work must not restart while it runs", 1, starts.get())
    }

    @Test
    fun `a dropped connection is tried again`() = runTimed {
        val queue = queue()
        client.failures[url(1)] = mutableListOf(IOException("reset"), IOException("reset"))
        queue.add(books(1), "home").join()

        assertFalse(queue.run())

        assertEquals(1, repository.getAllBooks().first().size)
        assertEquals(3, client.asked.size)
    }

    @Test
    fun `going offline keeps every book waiting without using up its tries`() = runTimed {
        val queue = queue()
        queue.add(books(5), "home").join()
        online = false

        repeat(OpdsDownloadQueue.MAX_ATTEMPTS + 1) {
            books(5).forEach { book -> client.failures[book.downloadUrl!!] = mutableListOf(IOException("unreachable")) }
            assertTrue(queue.run())
        }
        assertTrue(queue.downloads.first().all { it.status == DownloadStatus.Waiting })

        online = true
        client.failures.clear()
        assertFalse(queue.run())
        assertEquals(5, repository.getAllBooks().first().size)
    }

    @Test
    fun `an unreachable catalog is left alone after a few books and finally reported`() = runTimed {
        val queue = queue()
        client.alwaysFail = { it.contains("/home/") }
        queue.add(books(50), "home").join()
        queue.add(listOf(OpdsBook(id = "z", title = "Other", downloadUrl = "https://books.test/other/z.epub")), "other").join()

        assertTrue(queue.run())
        assertTrue("${client.asked.size} requests", client.asked.size < 30)
        assertEquals("Another catalog still downloads", 1, repository.getAllBooks().first().size)

        repeat(OpdsDownloadQueue.MAX_ATTEMPTS - 2) { assertTrue(queue.run()) }
        assertFalse(queue.run())
        assertEquals(50, queue.downloads.first().count { it.status is DownloadStatus.Error })
    }

    @Test
    fun `retrying failed books downloads them`() = runTimed {
        val queue = queue()
        client.failures[url(1)] = mutableListOf(OpdsHttpException(404, "gone"))
        queue.add(books(2), "home").join()
        assertFalse(queue.run())
        assertEquals(1, queue.downloads.first().count { it.status is DownloadStatus.Error })

        queue.retryFailed().join()
        assertFalse(queue.run())

        assertEquals(2, repository.getAllBooks().first().size)
        assertEquals(2, starts.get())
    }

    @Test
    fun `a stopped run picks up again in a new process`() = runTimed {
        val first = queue()
        first.add(books(4), "home").join()
        client.gate = CompletableDeferred()
        val run = scope.launch { first.run() }
        client.awaitRunning(3)
        run.cancelAndJoin()
        client.gate = null

        val second = queue()
        assertEquals(4, second.downloads.first().size)
        assertFalse(second.run())

        assertEquals(4, repository.getAllBooks().first().size)
    }

    @Test
    fun `a run stopped during an import doesn't download that book twice`() = runTimed {
        val queue = queue()
        importGate = CompletableDeferred()
        queue.add(books(1), "home").join()
        val run = scope.launch { queue.run() }
        while (!importing) kotlinx.coroutines.delay(5)

        run.cancel()
        importGate!!.complete(Unit)
        run.join()

        assertTrue(queue.downloads.first().single().status is DownloadStatus.Success)
        assertFalse(queue.run())
        assertEquals(1, client.asked.size)
    }

    @Test
    fun `cancelling stops the running books and forgets the rest`() = runTimed {
        val queue = queue()
        queue.add(books(6), "home").join()
        client.gate = CompletableDeferred()
        val run = scope.async { queue.run() }
        client.awaitRunning(3)

        queue.cancelAll().join()

        assertFalse(run.await())
        assertTrue(queue.downloads.first().isEmpty())
        assertTrue(repository.getAllBooks().first().isEmpty())
    }

    @Test
    fun `removing a catalog drops only its unfinished books`() = runTimed {
        val queue = queue()
        queue.add(books(2), "home").join()
        queue.add(listOf(OpdsBook(id = "z", title = "Other", downloadUrl = "https://books.test/other/z.epub")), "other").join()

        queue.cancelCatalog("home").join()

        assertEquals(listOf("Other"), queue.downloads.first().map { it.title })
    }

    @Test
    fun `sign-in goes only to the catalog's own server`() = runTimed {
        val queue = queue()
        queue.add(
            listOf(book(1), OpdsBook(id = "m", title = "Mirror", downloadUrl = "https://mirror.test/home/m.epub")),
            "home"
        ).join()

        queue.run()

        assertTrue(client.auth[url(1)]!!.startsWith("Basic "))
        assertEquals("", client.auth["https://mirror.test/home/m.epub"])
    }

    @Test
    fun `a finished book deleted from the library can be downloaded again`() = runTimed {
        val queue = queue()
        queue.add(books(1), "home").join()
        queue.run()

        repository.deleteBook(repository.getAllBooks().first().single().stableId)
        assertTrue(queue.downloads.first().isEmpty())

        queue.add(books(1), "home").join()
        queue.run()
        assertEquals(1, repository.getAllBooks().first().size)
    }

    private fun runTimed(block: suspend () -> Unit) = runBlocking { withTimeout(20_000) { block() } }

    private fun url(n: Int) = "https://books.test/home/$n.epub"
    private fun book(n: Int) = OpdsBook(id = "$n", title = "Book $n", downloadUrl = url(n))
    private fun books(count: Int) = (1..count).map(::book)

    private fun queue() = OpdsDownloadQueue(
        dao = database.catalogDownloadDao(),
        downloader = OpdsBookDownloader(
            context = context,
            opdsClient = client,
            importer = object : EpubImporter {
                override suspend fun importEpub(file: File, fileHash: String): LibraryBook {
                    importing = true
                    importGate?.await()
                    return LibraryBook(
                        stableId = BookIdentity.from(null, fileHash),
                        title = file.readText(),
                        filePath = file.absolutePath,
                        fileHash = fileHash
                    )
                }
            },
            importReconciler = LibraryImportReconciler(repository) { File(it).delete() },
            freeBytes = { Long.MAX_VALUE }
        ),
        scope = scope,
        catalog = { id ->
            OpdsFeedSource(id = id, title = id, url = "https://books.test/$id", username = "reader", password = "secret")
        },
        isOnline = { online },
        startWork = { starts.incrementAndGet() },
        pause = {}
    )

    private class ScriptedClient : OpdsClient() {
        val failures = ConcurrentHashMap<String, MutableList<Exception>>()
        val asked = CopyOnWriteArrayList<String>()
        val auth = ConcurrentHashMap<String, String>()
        val mostAtOnce = AtomicInteger()
        private val running = AtomicInteger()

        @Volatile
        var gate: CompletableDeferred<Unit>? = null

        @Volatile
        var alwaysFail: (String) -> Boolean = { false }

        suspend fun awaitRunning(count: Int) {
            while (running.get() < count) kotlinx.coroutines.delay(5)
        }

        override suspend fun downloadEpubFile(
            downloadUrl: String,
            destinationFile: File,
            authHeader: String?,
            maxBytes: Long,
            partialFile: File,
            onProgress: (Float) -> Unit
        ): Result<File> {
            asked += downloadUrl
            auth[downloadUrl] = authHeader.orEmpty()
            val now = running.incrementAndGet()
            mostAtOnce.updateAndGet { maxOf(it, now) }
            try {
                gate?.await()
                if (alwaysFail(downloadUrl)) return Result.failure(IOException("unreachable"))
                failures[downloadUrl]?.removeFirstOrNull()?.let { return Result.failure(it) }
                destinationFile.writeText("contents of $downloadUrl")
                return Result.success(destinationFile)
            } finally {
                running.decrementAndGet()
            }
        }
    }
}
