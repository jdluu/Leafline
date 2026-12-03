package com.jdluu.leafline.reader.navigation

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Finds which contents entry the visible page belongs to when a book keeps several
 * chapters in one file. The locator names only the file, so the page itself is asked
 * which of the entries' anchors come at or before it.
 */
object ActiveTocFragment {

    /** The anchors of the contents entries in [currentHref]'s file, in contents order. */
    fun candidates(tocHrefs: List<String>, currentHref: String): List<String> {
        val file = currentHref.substringBefore('#')
        return tocHrefs
            .filter { it.substringBefore('#') == file }
            .mapNotNull { it.substringAfter('#', "").ifEmpty { null } }
    }

    /**
     * A script for the page: the last of [fragments] that starts on or before the visible
     * page, an empty string when none does, or null while the page is still loading.
     * When several chapters start on the visible page, [chosen], the one the reader went
     * to, wins over the last of them.
     * In right-to-left and vertical text the pages still to come lie to the left.
     */
    fun script(fragments: List<String>, chosen: String? = null): String = """
        (function(ids, chosen) {
            if (document.readyState !== 'complete') return null;
            var style = getComputedStyle(document.body);
            var leftward = style.direction === 'rtl' || style.writingMode === 'vertical-rl' ||
                getComputedStyle(document.documentElement).direction === 'rtl' ||
                getComputedStyle(document.documentElement).writingMode === 'vertical-rl';
            var active = '';
            var chosenOnPage = false;
            ids.forEach(function(id) {
                var element = document.getElementById(id);
                try { element = element || document.getElementById(decodeURIComponent(id)); } catch (e) {}
                if (!element) return;
                var box = element.getBoundingClientRect();
                var across = leftward ? box.right > 1 : box.left < window.innerWidth - 1;
                if (!across || box.top >= window.innerHeight - 1) return;
                active = id;
                var notBefore = leftward ? box.right <= window.innerWidth + 1 : box.left >= -1;
                if (id === chosen && notBefore && box.bottom > 0) chosenOnPage = true;
            });
            return chosenOnPage ? chosen : active;
        })(${JSONArray(fragments)}, ${JSONObject.quote(chosen ?: "")});
    """.trimIndent()

    /** Reads the script's JSON result: null means the page was not ready to answer. */
    fun parse(result: String?): String? =
        result?.let { runCatching { JSONTokener(it).nextValue() as? String }.getOrNull() }
}
