package com.jdluu.leafline

import android.net.Uri
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.jdluu.leafline.library.LibraryImportReconciler
import com.jdluu.leafline.library.LibraryImportRunner
import com.jdluu.leafline.library.SafEpubStager
import com.jdluu.leafline.library.data.LibraryRepositoryImpl
import com.jdluu.leafline.library.data.local.BookEntity
import com.jdluu.leafline.library.data.local.LeaflineDatabase
import com.jdluu.leafline.library.data.local.RoomBookDataSource
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Times importing 100 books into a library that already holds [EXISTING] books, and
 * logs where the time goes. The timings are printed, not asserted, because they depend
 * on the phone; the count of books added is asserted.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
@RequiresPhysicalDevice
class ImportBenchmarkTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: LeaflineDatabase
    private lateinit var workDir: File
    private lateinit var sources: List<File>
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, LeaflineDatabase::class.java).build()
        workDir = File(context.filesDir, "import-benchmark").apply { deleteRecursively(); mkdirs() }
        val sourceDir = File(context.cacheDir, "import-benchmark-sources").apply { deleteRecursively(); mkdirs() }
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        sources = assets.list("benchmark-books")!!.filter { it.endsWith(".epub") }.map { name ->
            File(sourceDir, name).also { file ->
                assets.open("benchmark-books/$name").use { input -> file.outputStream().use { input.copyTo(it) } }
            }
        }
        repeat(EXISTING) { index ->
            db.bookDao().insert(
                BookEntity(
                    stableId = "identifier:urn:uuid:existing-$index:hash:${"%064d".format(index)}",
                    title = "Existing $index",
                    authors = listOf("Someone"),
                    language = "en",
                    description = "A book already in the library. ".repeat(10),
                    publisher = null,
                    publishedAtEpochMillis = null,
                    filePath = File(workDir, "existing-$index.epub").absolutePath,
                    fileHash = "%064d".format(index),
                    addedAtEpochMillis = index.toLong(),
                    pageCount = null
                )
            )
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
        workDir.deleteRecursively()
        File(context.cacheDir, "import-benchmark-sources").deleteRecursively()
    }

    @Test
    fun importsOneHundredBooksIntoALargeLibrary() = runBlocking {
        val repository = LibraryRepositoryImpl(RoomBookDataSource(db), db.collectionDao())
        val reconciler = LibraryImportReconciler(repository) { }
        val importer = ReadiumEpubImporter(context)
        var stageNanos = 0L
        var addNanos = 0L
        val runner = LibraryImportRunner(
            scope = scope,
            seedOccupied = {
                repository.getAllBooks().first().associate { it.filePath to it.fileHash }.toMutableMap()
            },
            scanFolder = { emptyList() },
            stage = { document, occupied ->
                val start = System.nanoTime()
                val file = File(Uri.parse(document).path!!)
                SafEpubStager.stageAndImport(workDir, file.name, { file.inputStream() }, importer, occupied)
                    .also { stageNanos += System.nanoTime() - start }
            },
            addToLibrary = { book ->
                val start = System.nanoTime()
                val isNew = repository.getBookByFileHash(book.fileHash) == null
                reconciler.addOrReconcile(book)
                addNanos += System.nanoTime() - start
                isNew
            }
        )

        val start = System.nanoTime()
        runner.importFiles(sources.map { Uri.fromFile(it).toString() })
        val summary = withTimeout(10 * 60_000L) { runner.messages.first() }
        val totalMillis = (System.nanoTime() - start) / 1_000_000

        Log.i(TAG, "summary: $summary")
        Log.i(TAG, "total ${totalMillis}ms, stage ${stageNanos / 1_000_000}ms, add ${addNanos / 1_000_000}ms")
        println("IMPORT_BENCHMARK total=${totalMillis}ms stage=${stageNanos / 1_000_000}ms add=${addNanos / 1_000_000}ms")
        assertEquals(EXISTING + sources.size, repository.getAllBooks().first().size)
    }

    private companion object {
        const val TAG = "ImportBenchmark"
        const val EXISTING = 2000
    }
}
