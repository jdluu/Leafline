package com.jdluu.leafline.opds

import android.util.Xml
import java.io.ByteArrayInputStream
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.xmlpull.v1.XmlPullParser

/**
 * Entry descriptions Readium leaves out of an Atom feed. Readium reads a description only
 * from plain text, so one written as xhtml `<content>` (Project Gutenberg describes every
 * edition that way) arrives empty. Each description is keyed by the entry's id and by
 * every acquisition link, so a publication can find its own whether or not it has an id.
 * A shelf's description is keyed by the address it opens; Readium keeps none for shelves.
 *
 * Covers are kept the same way. Readium drops a relative link whose query holds a colon,
 * and Grimmory and BookLore stamp every cover address with a time such as
 * `cover?2026-12-13T04:50:12Z`, so without this none of their covers would show.
 */
internal class OpdsAtomDescriptions private constructor(
    private val byKey: Map<String, String>,
    private val coversByKey: Map<String, String> = emptyMap(),
    private val seriesByKey: Map<String, Pair<String, Double?>> = emptyMap(),
    private val categoriesByKey: Map<String, List<String>> = emptyMap(),
    private val sizesByHref: Map<String, Long> = emptyMap(),
    /**
     * The feed's `opensearch:totalResults`. Readium looks for `TotalResults`, which no
     * catalog writes, so it never has the count.
     */
    val totalResults: Int? = null
) {

    fun find(identifier: String?, downloadUrl: String?, feedUrl: String): String? =
        identifier?.let { byKey[idKey(it)] } ?: downloadUrl?.let { byKey[hrefKey(it, feedUrl)] }

    /**
     * The entry's series and its number there. Grimmory and BookLore write them the way an
     * EPUB package does, `<meta property="belongs-to-collection">` refined by
     * `group-position`, which Readium does not read from a feed.
     */
    fun findSeries(identifier: String?, downloadUrl: String?, feedUrl: String): Pair<String, Double?>? =
        identifier?.let { seriesByKey[idKey(it)] } ?: downloadUrl?.let { seriesByKey[hrefKey(it, feedUrl)] }

    /** The entry's categories, label or else term. Readium drops a category with no label. */
    fun findCategories(identifier: String?, downloadUrl: String?, feedUrl: String): List<String> =
        identifier?.let { categoriesByKey[idKey(it)] } ?: downloadUrl?.let { categoriesByKey[hrefKey(it, feedUrl)] } ?: emptyList()

    fun findCover(identifier: String?, downloadUrl: String?, feedUrl: String): String? =
        identifier?.let { coversByKey[idKey(it)] } ?: downloadUrl?.let { coversByKey[hrefKey(it, feedUrl)] }

    fun findSize(downloadUrl: String?, feedUrl: String): Long? =
        downloadUrl?.let { sizesByHref[hrefKey(it, feedUrl)] }

    fun findShelf(href: String, feedUrl: String): String? = byKey[shelfKey(href, feedUrl)]

    companion object {
        private const val ATOM = "http://www.w3.org/2005/Atom"
        private const val OPENSEARCH = "http://a9.com/-/spec/opensearch/1.1/"
        private val BLOCKS = setOf("p", "div", "br", "li", "ul", "ol", "h1", "h2", "h3", "h4", "h5", "h6", "tr")
        private const val BREAK = '\u0000'
        private val SPACES = Regex("\\s+")

        private const val REL_IMAGE = "http://opds-spec.org/image"
        private const val REL_THUMBNAIL = "http://opds-spec.org/image/thumbnail"

        val EMPTY = OpdsAtomDescriptions(emptyMap())

        private fun idKey(id: String) = "id:${id.trim()}"

        private fun resolve(href: String, feedUrl: String): String =
            feedUrl.toHttpUrlOrNull()?.resolve(href.trim())?.toString() ?: href.trim()

        private fun hrefKey(href: String, feedUrl: String) = "href:${resolve(href, feedUrl)}"

        private fun shelfKey(href: String, feedUrl: String) = "shelf:${resolve(href, feedUrl)}"

        fun fromAtomFeed(xml: ByteArray, feedUrl: String): OpdsAtomDescriptions {
            val byKey = mutableMapOf<String, String>()
            val coversByKey = mutableMapOf<String, String>()
            val seriesByKey = mutableMapOf<String, Pair<String, Double?>>()
            val categoriesByKey = mutableMapOf<String, List<String>>()
            val sizesByHref = mutableMapOf<String, Long>()
            var totalResults: Int? = null
            runCatching {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                parser.setInput(ByteArrayInputStream(xml), null)
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType != XmlPullParser.START_TAG) continue
                    if (isAtom(parser, "entry")) {
                        readEntry(parser, feedUrl, byKey, coversByKey, seriesByKey, categoriesByKey, sizesByHref)
                    } else if (parser.depth == 2 && parser.name == "totalResults" && parser.namespace == OPENSEARCH) {
                        totalResults = parser.nextText().trim().toIntOrNull()
                    }
                }
            }
            return OpdsAtomDescriptions(byKey, coversByKey, seriesByKey, categoriesByKey, sizesByHref, totalResults)
        }

        private fun isAtom(parser: XmlPullParser, name: String) =
            parser.name == name && (parser.namespace.isNullOrEmpty() || parser.namespace == ATOM)

        private fun readEntry(
            parser: XmlPullParser,
            feedUrl: String,
            byKey: MutableMap<String, String>,
            coversByKey: MutableMap<String, String>,
            seriesByKey: MutableMap<String, Pair<String, Double?>>,
            categoriesByKey: MutableMap<String, List<String>>,
            sizesByHref: MutableMap<String, Long>
        ) {
            val entryDepth = parser.depth
            var id: String? = null
            val hrefs = mutableListOf<String>()
            val shelfHrefs = mutableListOf<String>()
            var summary: String? = null
            var content: String? = null
            var image: String? = null
            var thumbnail: String? = null
            val collections = mutableListOf<Pair<String?, String>>()
            val positions = mutableMapOf<String, Double>()
            val categories = mutableListOf<String>()
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.END_TAG && parser.depth == entryDepth) break
                if (parser.eventType != XmlPullParser.START_TAG || parser.depth != entryDepth + 1) continue
                when {
                    isAtom(parser, "id") -> id = parser.nextText()
                    isAtom(parser, "link") -> {
                        val rel = parser.getAttributeValue(null, "rel").orEmpty()
                        val href = parser.getAttributeValue(null, "href")
                        val type = parser.getAttributeValue(null, "type").orEmpty()
                        if (!href.isNullOrBlank()) {
                            if ("acquisition" in rel) {
                                hrefs += href
                                parser.getAttributeValue(null, "length")?.trim()?.toLongOrNull()?.takeIf { it > 0 }
                                    ?.let { sizesByHref[hrefKey(href, feedUrl)] = it }
                            }
                            if ("subsection" in rel || "opds-catalog" in type) shelfHrefs += href
                            if (rel == REL_IMAGE && image == null) image = href
                            if (rel == REL_THUMBNAIL && thumbnail == null) thumbnail = href
                        }
                    }
                    isAtom(parser, "category") -> {
                        val name = parser.getAttributeValue(null, "label")?.trim()?.ifEmpty { null }
                            ?: parser.getAttributeValue(null, "term")?.trim()?.ifEmpty { null }
                        if (name != null) categories += name
                    }
                    parser.name == "meta" -> {
                        val property = parser.getAttributeValue(null, "property")
                        val metaId = parser.getAttributeValue(null, "id")
                        val refines = parser.getAttributeValue(null, "refines")?.removePrefix("#")
                        val text = readText(parser)
                        when {
                            text.isEmpty() -> Unit
                            property == "belongs-to-collection" -> collections += metaId to text
                            property == "group-position" && refines != null ->
                                text.toDoubleOrNull()?.let { positions[refines] = it }
                        }
                    }
                    isAtom(parser, "summary") -> summary = readText(parser)
                    isAtom(parser, "content") -> content = readText(parser)
                }
            }
            categories.distinctBy { it.lowercase() }.takeIf { it.isNotEmpty() }?.let { names ->
                id?.takeIf { it.isNotBlank() }?.let { categoriesByKey[idKey(it)] = names }
                hrefs.forEach { categoriesByKey[hrefKey(it, feedUrl)] = names }
            }
            collections.firstOrNull()?.let { (metaId, name) ->
                val series = name to metaId?.let { positions[it] }
                id?.takeIf { it.isNotBlank() }?.let { seriesByKey[idKey(it)] = series }
                hrefs.forEach { seriesByKey[hrefKey(it, feedUrl)] = series }
            }
            (image ?: thumbnail)?.let { resolve(it, feedUrl) }?.let { cover ->
                id?.takeIf { it.isNotBlank() }?.let { coversByKey[idKey(it)] = cover }
                hrefs.forEach { coversByKey[hrefKey(it, feedUrl)] = cover }
            }
            val description = content?.takeIf { it.isNotBlank() } ?: summary?.takeIf { it.isNotBlank() } ?: return
            id?.takeIf { it.isNotBlank() }?.let { byKey[idKey(it)] = description }
            hrefs.forEach { byKey[hrefKey(it, feedUrl)] = description }
            shelfHrefs.forEach { byKey[shelfKey(it, feedUrl)] = description }
        }

        private fun readText(parser: XmlPullParser): String {
            val depth = parser.depth
            val text = StringBuilder()
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.END_TAG -> if (parser.depth == depth) break else if (parser.name in BLOCKS) text.append(BREAK)
                    XmlPullParser.START_TAG -> if (parser.name in BLOCKS) text.append(BREAK)
                    XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> text.append(parser.text)
                }
            }
            return text.split(BREAK)
                .map { it.replace(SPACES, " ").trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n\n")
        }
    }
}
