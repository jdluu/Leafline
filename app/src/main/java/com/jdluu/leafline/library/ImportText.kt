package com.jdluu.leafline.library

import android.content.res.Resources
import com.jdluu.leafline.R

/** One line for an import's result, such as "2 books imported, 1 book already in your library". */
internal fun Resources.importSummary(counts: ImportCounts): String = listOfNotNull(
    getQuantityString(R.plurals.import_books_imported, counts.added, counts.added).takeIf { counts.added > 0 },
    getQuantityString(R.plurals.import_books_already_there, counts.alreadyThere, counts.alreadyThere)
        .takeIf { counts.alreadyThere > 0 },
    getQuantityString(R.plurals.import_files_failed, counts.failed, counts.failed).takeIf { counts.failed > 0 }
).joinToString(getString(R.string.list_separator)).ifEmpty { getString(R.string.import_no_epub_found) }

internal fun Resources.importMessage(message: ImportMessage): String = when (message) {
    is ImportMessage.Finished -> importSummary(message.counts)
    is ImportMessage.Stopped -> message.detail?.let { getString(R.string.import_failed, it) }
        ?: getString(R.string.import_stopped)
}

internal fun Resources.importStage(stage: ImportStage): String = getString(
    when (stage) {
        ImportStage.IMPORTING_BOOKS -> R.string.import_stage_books
        ImportStage.IMPORTING_FOLDER -> R.string.import_stage_folder
        ImportStage.SCANNING_FOLDER -> R.string.import_stage_scanning
    }
)

/** Why one file was not added, with the cause when it is one the reader can act on. */
internal fun Resources.stageFailure(failure: SafStageResult.Failed): String = when (failure.reason) {
    StageFailure.COPY_FAILED -> failure.detail?.let { getString(R.string.import_copy_failed, it) }
        ?: getString(R.string.import_copy_failed_plain)
    StageFailure.CANNOT_OPEN -> getString(R.string.import_cannot_open)
    StageFailure.EMPTY -> getString(R.string.import_file_empty)
    StageFailure.NOT_EPUB -> getString(R.string.import_not_epub)
    StageFailure.DRM_PROTECTED -> getString(R.string.import_drm_protected)
    StageFailure.SAVE_FAILED -> getString(R.string.import_save_failed)
    StageFailure.IMPORT_FAILED -> failure.detail?.let { getString(R.string.import_could_not_import, it) }
        ?: getString(R.string.import_could_not_import_plain)
}
