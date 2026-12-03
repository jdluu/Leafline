package com.jdluu.leafline.reader.search

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Names the contents entry a search match falls under. Readium titles every match in a
 * file after the file's first contents entry, which is wrong for books that keep several
 * chapters in one file, so those files are measured: each entry's anchor gets its place in
 * the file's text, and a match takes the last entry that starts at or before it.
 *
 * @param entries each contents entry's href and title, in contents order.
 * @param anchorProgressions where each anchor of a file starts in its text, from 0 to 1,
 *   or null when the file cannot be read.
 */
class SearchSectionTitles(
    private val entries: List<Pair<String, String?>>,
    private val anchorProgressions: suspend (file: String, fragments: List<String>) -> Map<String, Double>?
) {
    private val mutex = Mutex()
    private val measured = mutableMapOf<String, Map<String, Double>?>()

    /** The title for a match in [href] at [progression] in that file, else [fallback]. */
    suspend fun titleFor(href: String, progression: Double?, fallback: String?): String? {
        val file = href.substringBefore('#')
        val inFile = entries.filter { (entryHref, _) -> entryHref.substringBefore('#') == file }
        if (inFile.size < 2 || progression == null) return fallback
        val fragments = inFile.mapNotNull { (entryHref, _) -> entryHref.substringAfter('#', "").ifEmpty { null } }
        val positions = mutex.withLock {
            if (file !in measured) measured[file] = anchorProgressions(file, fragments)
            measured[file]
        } ?: return fallback
        val reached = inFile.lastOrNull { (entryHref, _) ->
            val fragment = entryHref.substringAfter('#', "")
            val start = if (fragment.isEmpty()) 0.0 else positions[fragment] ?: return@lastOrNull false
            start <= progression + EPSILON
        }
        return reached?.second?.takeIf { it.isNotBlank() } ?: fallback
    }

    private companion object {
        const val EPSILON = 1e-6
    }
}

/**
 * Finds where anchors start in the text a page's HTML turns into. A marker is put before
 * each anchor's tag, the HTML goes through [extractText], the same extraction search uses,
 * and each marker's place, less the markers before it, is that anchor's position.
 */
object AnchorTextPositions {

    suspend fun progressions(
        html: String,
        fragments: List<String>,
        extractText: suspend (String) -> String?
    ): Map<String, Double>? {
        val markers = mutableMapOf<String, String>()
        var marked = html
        fragments.distinct().forEachIndexed { index, fragment ->
            val tag = Regex("<[^<>]*\\sid\\s*=\\s*[\"']${Regex.escape(fragment)}[\"']").find(marked)
                ?: return@forEachIndexed
            val marker = "$MARKER_PREFIX$index$MARKER_SUFFIX"
            markers[marker] = fragment
            marked = marked.substring(0, tag.range.first) + " $marker " + marked.substring(tag.range.first)
        }
        if (markers.isEmpty()) return emptyMap()
        val text = extractText(marked) ?: return null
        val found = markers.keys.mapNotNull { marker -> text.indexOf(marker).takeIf { it >= 0 }?.let { marker to it } }
            .sortedBy { it.second }
        val textLength = text.length - found.sumOf { it.first.length }
        if (textLength <= 0) return null
        var removed = 0
        return found.associate { (marker, at) ->
            val offset = at - removed
            removed += marker.length
            markers.getValue(marker) to (offset.toDouble() / textLength).coerceIn(0.0, 1.0)
        }
    }

    private const val MARKER_PREFIX = "qqleaflineanchor"
    private const val MARKER_SUFFIX = "qq"
}
