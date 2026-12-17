package com.jdluu.leafline.reader.annotations

import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBoxValue
import com.jdluu.leafline.library.data.Annotation

fun confirmEndToStartDismiss(value: SwipeToDismissBoxValue): Boolean {
    return value == SwipeToDismissBoxValue.EndToStart
}

internal fun confirmHighlightDismiss(value: SwipeToDismissBoxValue): Boolean =
    confirmEndToStartDismiss(value)

open class UndoCoordinator<T>(
    private val execute: suspend (T) -> Unit,
    private val undo: suspend (T) -> Unit,
    private val showUndoSnackbar: suspend () -> SnackbarResult
) {
    suspend fun executeWithUndo(item: T) {
        execute(item)
        if (showUndoSnackbar() == SnackbarResult.ActionPerformed) {
            undo(item)
        }
    }
}

internal class HighlightUndoCoordinator(
    delete: suspend (Annotation) -> Unit,
    restore: suspend (Annotation) -> Unit,
    showUndoSnackbar: suspend () -> SnackbarResult
) : UndoCoordinator<Annotation>(delete, restore, showUndoSnackbar) {
    suspend fun deleteWithUndo(annotation: Annotation) = executeWithUndo(annotation)
}
