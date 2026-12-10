package com.jdluu.leafline.library

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What an import is doing; the screen names each stage. */
enum class ImportStage { IMPORTING_BOOKS, IMPORTING_FOLDER, SCANNING_FOLDER }

data class ImportProgress(
    val stage: ImportStage,
    val processed: Int = 0,
    val total: Int? = null
)

/** How many books an import added, found already in the library, or could not read. */
data class ImportCounts(val added: Int = 0, val alreadyThere: Int = 0, val failed: Int = 0)

data class ImportReport(val counts: ImportCounts, val failures: List<SafStageResult.Failed>)

/** The result of an import that needs no list of problems. */
sealed interface ImportMessage {
    data class Finished(val counts: ImportCounts) : ImportMessage
    /** The import stopped before it finished; [detail] is the system's own message. */
    data class Stopped(val detail: String?) : ImportMessage
}

/**
 * Imports picked files and folders in a scope that outlives the screen, so rotating or
 * leaving the app cannot stop an import halfway. Each book joins the library as soon as
 * its file is copied; an import the system kills keeps everything finished before that.
 *
 * Documents and folders are content URIs in string form, which keeps this free of Android.
 */
class LibraryImportRunner(
    private val scope: CoroutineScope,
    private val seedOccupied: suspend () -> MutableMap<String, String>,
    private val scanFolder: suspend (folderUri: String) -> List<String>,
    private val stage: suspend (documentUri: String, occupied: MutableMap<String, String>) -> SafStageResult,
    /** Returns false when the library already had this exact file. */
    private val addToLibrary: suspend (LibraryBook) -> Boolean
) {
    private val mutex = Mutex()

    private val _progress = MutableStateFlow<ImportProgress?>(null)
    val progress: StateFlow<ImportProgress?> = _progress.asStateFlow()

    private val _messages = Channel<ImportMessage>(Channel.BUFFERED)

    /** The result of an import with nothing to explain, held until a screen shows it. */
    val messages: Flow<ImportMessage> = _messages.receiveAsFlow()

    private val _problems = MutableStateFlow<List<ImportReport>>(emptyList())

    /** Imports where files failed, oldest first, kept until the reader dismisses them. */
    val problems: StateFlow<List<ImportReport>> = _problems.asStateFlow()

    fun dismissProblem() = _problems.update { it.drop(1) }

    private val _toOpen = Channel<String>(Channel.BUFFERED)

    /**
     * The file hash of a book handed to [importAndOpen] once it is in the library, held
     * until a screen opens it. The hash finds the stored book whether it was new or merged
     * into one already there.
     */
    val toOpen: Flow<String> = _toOpen.receiveAsFlow()

    fun importFiles(documentUris: List<String>) = run(ImportStage.IMPORTING_BOOKS) { documentUris }

    /** Imports one document another app handed over, then asks for it to be opened. */
    fun importAndOpen(documentUri: String) =
        run(ImportStage.IMPORTING_BOOKS, onImported = { _toOpen.trySend(it.fileHash) }) { listOf(documentUri) }

    fun importFolder(folderUri: String) = run(ImportStage.IMPORTING_FOLDER) {
        _progress.value = ImportProgress(ImportStage.SCANNING_FOLDER)
        scanFolder(folderUri)
    }

    private fun run(
        stage: ImportStage,
        onImported: (LibraryBook) -> Unit = {},
        documents: suspend () -> List<String>
    ) {
        scope.launch {
            mutex.withLock {
                try {
                    val report = importAll(stage, documents(), onImported)
                    if (report.failures.isEmpty()) {
                        _messages.trySend(ImportMessage.Finished(report.counts))
                    } else {
                        _problems.update { it + report }
                    }
                } catch (e: Exception) {
                    _messages.trySend(ImportMessage.Stopped(com.jdluu.leafline.knownStorageFailure(e)))
                } finally {
                    _progress.value = null
                }
            }
        }
    }

    private suspend fun importAll(
        stage: ImportStage,
        documents: List<String>,
        onImported: (LibraryBook) -> Unit
    ): ImportReport {
        val occupied = seedOccupied()
        var added = 0
        var alreadyThere = 0
        val failures = mutableListOf<SafStageResult.Failed>()
        _progress.value = ImportProgress(stage, 0, documents.size.takeIf { it > 0 })
        documents.forEachIndexed { index, document ->
            when (val result = stage(document, occupied)) {
                is SafStageResult.Imported -> {
                    if (addToLibrary(result.book)) added++ else alreadyThere++
                    onImported(result.book)
                }
                is SafStageResult.Failed -> failures += result
            }
            _progress.value = ImportProgress(stage, index + 1, documents.size)
        }
        return ImportReport(ImportCounts(added, alreadyThere, failures.size), failures)
    }
}
