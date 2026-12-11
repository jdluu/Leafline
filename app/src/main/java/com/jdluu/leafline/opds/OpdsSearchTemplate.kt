package com.jdluu.leafline.opds

import com.jdluu.leafline.XmlEntityGuard
import android.util.Xml
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.xmlpull.v1.XmlPullParser

/**
 * Search addresses as catalogs publish them: OpenSearch templates (`?q={searchTerms}`) in
 * OPDS 1, URI templates (`{?query,title}`) in OPDS 2, or an OpenSearch description file
 * that names the template.
 */
internal object OpdsSearchTemplate {

    /** Names catalogs use for the words being searched, best first. */
    private val TERM_NAMES = listOf("searchTerms", "query", "q", "search", "term", "terms", "keyword", "title")
    private val QUERY_EXPRESSION = Regex("""\{([?&])([^}]*)\}""")
    private val SIMPLE_EXPRESSION = Regex("""\{([^}]*)\}""")

    fun isTemplate(url: String): Boolean = '{' in url

    /** Fills [template] with [query]. Parameters Leafline has no value for are left out. */
    fun expand(template: String, query: String): String {
        // A plus sign means a space only after the question mark, so always use %20.
        val encoded = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        var placed = false
        val withQuery = QUERY_EXPRESSION.replace(template) { match ->
            val names = match.groupValues[2].split(',').map { it.trim().removeSuffix("*") }
            val name = TERM_NAMES.firstOrNull { it in names }
            if (name == null || placed) {
                ""
            } else {
                placed = true
                "${match.groupValues[1]}$name=$encoded"
            }
        }
        val url = SIMPLE_EXPRESSION.replace(withQuery) { match ->
            when (match.groupValues[1].removeSuffix("?")) {
                in TERM_NAMES -> encoded.also { placed = true }
                "startPage", "startIndex" -> "1"
                else -> ""
            }
        }
        if (placed) return url
        return url + (if ('?' in url) "&" else "?") + "q=" + encoded
    }

    /**
     * Resolves [template] against [baseUrl]. Only the part before the first placeholder is
     * parsed, because a URL parser would encode the braces or reject them.
     */
    fun resolve(template: String, baseUrl: String): String {
        val start = template.indexOf('{').takeIf { it >= 0 } ?: template.length
        val resolved = baseUrl.toHttpUrlOrNull()?.resolve(template.substring(0, start)) ?: return template
        return resolved.toString() + template.substring(start)
    }

    /**
     * The template in an OpenSearch description, preferring catalog results over a web page.
     * Null when [xml] is not a description.
     */
    fun fromDescription(xml: ByteArray, descriptionUrl: String): String? {
        val templates = elements(xml, "Url").mapNotNull { attributes ->
            attributes["template"]?.let { attributes["type"].orEmpty() to it }
        }
        val best = templates.firstOrNull { (type, _) -> "atom" in type || "opds" in type }
            ?: templates.firstOrNull { (type, _) -> "html" !in type }
            ?: templates.firstOrNull()
        return best?.let { resolve(it.second, descriptionUrl) }
    }

    /** The first templated search link of an Atom feed, which Readium leaves out. */
    fun fromAtomFeed(xml: ByteArray, feedUrl: String): String? =
        elements(xml, "link")
            .filter { it["rel"] == "search" }
            .firstNotNullOfOrNull { it["href"] }
            ?.let { resolve(it, feedUrl) }

    /** Attributes of every [name] element, up to the first place [xml] stops being well formed. */
    private fun elements(xml: ByteArray, name: String): List<Map<String, String>> {
        val found = mutableListOf<Map<String, String>>()
        if (XmlEntityGuard.declaresEntities(xml)) return found
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(ByteArrayInputStream(xml), null)
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == name) {
                    found += (0 until parser.attributeCount).associate {
                        parser.getAttributeName(it) to parser.getAttributeValue(it)
                    }
                }
            }
        }
        return found
    }
}
