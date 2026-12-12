package com.jdluu.leafline.reader.annotations

import android.graphics.Color
import android.util.Log
import androidx.lifecycle.LifecycleCoroutineScope
import com.jdluu.leafline.R
import com.jdluu.leafline.library.data.Annotation
import com.jdluu.leafline.library.data.AnnotationRepository
import com.jdluu.leafline.theme.HighlightTint
import kotlinx.coroutines.launch
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.publication.Locator

/**
 * Owns highlight/annotation behavior in the reader: saving highlights with
 * a tint, rendering annotation decorations, and navigating to annotations.
 *
 * The activity supplies navigator access, repository, scope, and UI-effect
 * lambdas so this class holds no Activity reference.
 */
class AnnotationManager(
    private val scope: LifecycleCoroutineScope,
    private val repository: AnnotationRepository,
    private val navigatorProvider: () -> EpubNavigatorFragment?,
    /** The highlight's place in this copy of the book, or null when it has none. */
    private val placeInBook: suspend (Locator) -> Locator?,
    private val bookStableIdProvider: () -> String?,
    private val annotationsProvider: () -> List<Annotation>,
    private val onPendingHighlightChanged: (String?) -> Unit,
    private val onShowHighlightTintSheet: () -> Unit,
    private val onSnackbar: (messageRes: Int) -> Unit,
    private val onAnnotationNavigated: () -> Unit,
) {

    fun saveSelectionAsHighlight() {
        val stableId = bookStableIdProvider()
        if (stableId == null) {
            onSnackbar(R.string.highlight_needs_library_book)
            return
        }
        scope.launch {
            try {
                val selection = navigatorProvider()?.currentSelection()
                if (selection == null) {
                    onSnackbar(R.string.selection_no_text)
                    return@launch
                }
                // Capture the locator, clear selection, then show the tint picker
                onPendingHighlightChanged(selection.locator.toJSON().toString())
                navigatorProvider()?.clearSelection()
                onShowHighlightTintSheet()
            } catch (e: Exception) {
                Log.w(TAG, "Could not prepare highlight", e)
                runCatching { navigatorProvider()?.clearSelection() }
                onSnackbar(R.string.highlight_create_failed)
            }
        }
    }

    fun saveHighlightWithTint(tint: HighlightTint, pendingLocatorJson: String?) {
        val stableId = bookStableIdProvider() ?: return
        val locatorJson = pendingLocatorJson ?: return
        scope.launch {
            try {
                repository.addAnnotation(
                    bookId = stableId,
                    locatorJson = locatorJson,
                    colorHex = tint.hex
                )
                onPendingHighlightChanged(null)
                onSnackbar(R.string.highlight_added)
            } catch (e: Exception) {
                Log.w(TAG, "Could not save highlight", e)
                runCatching { navigatorProvider()?.clearSelection() }
                onSnackbar(R.string.highlight_save_failed)
            }
        }
    }

    fun applyDecorations() {
        val navigator = navigatorProvider() ?: return
        if (!navigator.supportsDecorationStyle(Decoration.Style.Highlight::class)) return
        scope.launch {
            try {
                val decorations = annotationsProvider().mapNotNull { annotation ->
                    val locator = parseLocator(annotation.locatorJson) ?: return@mapNotNull null
                    Decoration(
                        id = "$ANNOTATION_DECORATION_PREFIX${annotation.id}",
                        locator = locator,
                        style = Decoration.Style.Highlight(tint = annotationTint(annotation.colorHex))
                    )
                }
                navigator.applyDecorations(decorations, ANNOTATION_DECORATION_GROUP)
            } catch (e: Exception) {
                Log.w(TAG, "Could not apply annotation decorations", e)
            }
        }
    }

    fun delete(annotation: Annotation) {
        scope.launch {
            try {
                repository.removeAnnotation(annotation.id)
            } catch (e: Exception) {
                Log.w(TAG, "Could not delete annotation", e)
            }
        }
    }

    /** Restores a previously deleted annotation with its original id and fields. */
    fun restore(annotation: Annotation) {
        scope.launch {
            try {
                repository.restoreAnnotation(annotation)
            } catch (e: Exception) {
                Log.w(TAG, "Could not restore annotation", e)
            }
        }
    }

    fun navigateTo(annotation: Annotation) {
        val locator = parseLocator(annotation.locatorJson)
        if (locator == null) {
            onSnackbar(R.string.highlight_open_failed)
            return
        }
        scope.launch {
            val target = placeInBook(locator)
            if (target == null) {
                onSnackbar(R.string.highlight_open_failed)
                return@launch
            }
            navigatorProvider()?.go(target, false)
            onAnnotationNavigated()
        }
    }

    fun updateNote(annotation: Annotation, note: String?) {
        val trimmed = note?.trim()
        val normalized = if (trimmed?.isNotBlank() == true) trimmed else null
        scope.launch {
            try {
                repository.updateAnnotationNote(annotation.id, normalized)
            } catch (e: Exception) {
                Log.w(TAG, "Could not update note", e)
            }
        }
    }

    fun updateColor(annotation: Annotation, colorHex: String) {
        scope.launch {
            try {
                repository.updateAnnotationColor(annotation.id, colorHex)
            } catch (e: Exception) {
                Log.w(TAG, "Could not update highlight color", e)
            }
        }
    }

    companion object {
        private const val TAG = "AnnotationManager"
        internal const val ANNOTATION_DECORATION_GROUP = "leafline-annotations"
        internal const val ANNOTATION_DECORATION_PREFIX = "annotation-"
        private const val DEFAULT_ANNOTATION_TINT = 0x55E65100.toInt()

        fun annotationTint(colorHex: String): Int {
            return try {
                Color.parseColor(colorHex)
            } catch (e: IllegalArgumentException) {
                DEFAULT_ANNOTATION_TINT
            }
        }

        fun parseLocator(json: String): org.readium.r2.shared.publication.Locator? {
            return try {
                org.readium.r2.shared.publication.Locator.fromJSON(org.json.JSONObject(json))
            } catch (e: Exception) {
                Log.w(TAG, "Could not parse annotation locator", e)
                null
            }
        }
    }
}
