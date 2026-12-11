package com.jdluu.leafline.reader.ui

import com.jdluu.leafline.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.library.data.Annotation
import com.jdluu.leafline.library.data.LocatorIdentity
import com.jdluu.leafline.theme.HIGHLIGHT_TINTS
import com.jdluu.leafline.theme.HighlightTint
import com.jdluu.leafline.theme.LeaflinePillShape
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.sheetBelowStatusBar
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal fun formatCreatedAt(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(Locale.getDefault())
    return formatter.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
}

internal fun annotationExcerpt(annotation: Annotation): String = annotationExcerptParts(annotation).text

/**
 * A highlight's excerpt for the list, with [highlight] marking where the highlighted words
 * sit inside [text] when the excerpt also quotes their context. Null when [text] is the
 * highlight alone or no highlighted words survived the trim.
 */
internal data class AnnotationExcerpt(val text: String, val highlight: IntRange? = null)

internal fun annotationExcerptParts(annotation: Annotation): AnnotationExcerpt {
    val text = runCatching {
        org.json.JSONObject(annotation.locatorJson).optJSONObject("text")
    }.getOrNull()
    val exact = text?.optString("exact")?.takeIf { it.isNotBlank() }
    val highlight = text?.optString("highlight")?.takeIf { it.isNotBlank() }
    return when {
        exact != null -> AnnotationExcerpt(collapseWhitespace(exact))
        text != null && highlight != null -> excerptAround(
            before = text.optString("before"),
            highlight = highlight,
            after = text.optString("after")
        )
        else -> AnnotationExcerpt(LocatorIdentity.displayTitle(annotation.locatorJson) ?: "Highlight")
    }
}

/** Readium omits `text.exact` for some locators, so quote the highlight with its context. */
private fun excerptAround(before: String, highlight: String, after: String): AnnotationExcerpt {
    // Slice raw text first and collapse whitespace only after joining, otherwise the
    // boundary spaces around the highlight are lost ("monopolisingthebusiness").
    // Cut on word boundaries, but only when the slice was actually truncated: a short
    // context starts and ends on real word boundaries already.
    val leadSlice = before.takeLast(EXCERPT_LEAD_CHARS)
    val trailSlice = after.take(EXCERPT_CONTEXT_CHARS)
    val lead = if (before.length > EXCERPT_LEAD_CHARS) trimToLastWord(leadSlice) else leadSlice
    val trail = if (after.length > EXCERPT_CONTEXT_CHARS) trimToFirstWord(trailSlice) else trailSlice
    // Markers around the highlighted words, which collapsing leaves alone, show where they
    // end up. The highlight's own edge spaces go to the context so no marker splits a run
    // of spaces.
    val words = highlight.trim()
    val leadSpace = highlight.takeWhile { it.isWhitespace() }
    val trailSpace = highlight.takeLastWhile { it.isWhitespace() }
    val marked = collapseWhitespace(lead + leadSpace + HIGHLIGHT_START + words + HIGHLIGHT_END + trailSpace + trail)
    val start = marked.indexOf(HIGHLIGHT_START)
    val end = marked.indexOf(HIGHLIGHT_END) - 1
    val body = marked.replace(HIGHLIGHT_START.toString(), "").replace(HIGHLIGHT_END.toString(), "")
        .take(EXCERPT_MAX_CHARS).trimEnd()
    val prefix = if (lead.isNotBlank()) "…" else ""
    val range = if (start in 0 until end && start < body.length) {
        (start + prefix.length)..(minOf(end, body.length) - 1 + prefix.length)
    } else {
        null
    }
    return AnnotationExcerpt(
        text = prefix + body + if (trail.isNotBlank()) "…" else "",
        highlight = range?.takeIf { lead.isNotBlank() || trail.isNotBlank() }
    )
}

/** Drops a partial leading word left by a mid-sentence slice. */
private fun trimToLastWord(text: String): String =
    text.indexOf(' ').let { if (it >= 0) text.substring(it + 1) else text }

/** Drops a partial trailing word left by a mid-sentence slice. */
private fun trimToFirstWord(text: String): String =
    text.lastIndexOf(' ').let { if (it >= 0) text.substring(0, it) else text }

private fun collapseWhitespace(value: String): String =
    value.replace(Regex("\\s+"), " ").trim()

private const val EXCERPT_CONTEXT_CHARS = 60

// Shorter before than after: the list shows three lines, and at large text sizes a longer
// lead pushed the highlighted words themselves past the cut.
private const val EXCERPT_LEAD_CHARS = 30
private const val EXCERPT_MAX_CHARS = 90
private const val HIGHLIGHT_START = '\uE000'
private const val HIGHLIGHT_END = '\uE001'

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HighlightTintPickerSheet(
    onDismiss: () -> Unit,
    onTintSelected: (HighlightTint) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowStatusBar(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(modifier = Modifier.padding(Padding.screen)) {
            Text(
                stringResource(R.string.bookmark_annotation_choose_highlight_color),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HIGHLIGHT_TINTS.forEach { tint ->
                    FilterChip(
                        selected = false,
                        onClick = { onTintSelected(tint) },
                        label = { Text(stringResource(tint.labelRes)) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(16.dp) // touch-target-ok: decorative color swatch in leading icon
                                    .background(
                                        tint.swatchColor,
                                        LeaflinePillShape
                                    )
                            )
                        }
                    )
                }
            }
        }
    }
}
