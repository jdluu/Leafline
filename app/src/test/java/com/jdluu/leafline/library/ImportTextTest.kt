package com.jdluu.leafline.library

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.jdluu.leafline.fileFailureText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The words a reader sees after an import, built from its counts. */
@RunWith(RobolectricTestRunner::class)
class ImportTextTest {

    private val resources: Resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun countsReadAsOneLine() {
        assertEquals("1 book imported", resources.importSummary(ImportCounts(added = 1)))
        assertEquals(
            "2 books imported, 1 book already in your library",
            resources.importSummary(ImportCounts(added = 2, alreadyThere = 1))
        )
        assertEquals(
            "2 books imported, 1 file could not be imported",
            resources.importSummary(ImportCounts(added = 2, failed = 1))
        )
        assertEquals("2 files could not be imported", resources.importSummary(ImportCounts(failed = 2)))
    }

    @Test
    fun anImportThatFoundNothingSaysSo() {
        assertEquals("No EPUB files found", resources.importSummary(ImportCounts()))
    }

    @Test
    fun aStoppedImportGivesTheReason() {
        assertEquals("Import failed: no access", resources.importMessage(ImportMessage.Stopped("no access")))
        assertEquals("Import stopped before it finished. Try again.", resources.importMessage(ImportMessage.Stopped(null)))
    }

    @Test
    fun aFailedFileExplainsWhy() {
        assertEquals("The file is empty", resources.stageFailure(SafStageResult.Failed("a.epub", StageFailure.EMPTY)))
        assertEquals(
            "Could not be copied: disk full",
            resources.stageFailure(SafStageResult.Failed("a.epub", StageFailure.COPY_FAILED, "disk full"))
        )
        assertEquals(
            "Could not be copied. Try again.",
            resources.stageFailure(SafStageResult.Failed("a.epub", StageFailure.COPY_FAILED))
        )
        assertEquals(
            "Could not be imported. The file may be damaged.",
            resources.stageFailure(SafStageResult.Failed("a.epub", StageFailure.IMPORT_FAILED))
        )
    }

    @Test
    fun aFileFailureNeverShowsTheSystemMessage() {
        assertEquals(
            "Something went wrong with the file. Try again, or choose a different one.",
            resources.fileFailureText(java.io.IOException("write failed: EIO (I/O error) at android.os.Parcel"))
        )
        assertEquals(
            "That file or folder is no longer there. Choose it again.",
            resources.fileFailureText(java.io.FileNotFoundException("The chosen location could not be opened"))
        )
    }
}
