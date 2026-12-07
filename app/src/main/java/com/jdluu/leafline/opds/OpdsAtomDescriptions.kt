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
 */
internal class OpdsAtomDescriptions private constructor(private val byKey: Map<String, String>) {

    fun find(identifier: String?, downloadUrl: String?, feedUrl: String): String? =
        identifier?.let { byKey[idKey(it)] } ?: downloadUrl?.let { byKey[hrefKey(it, feedUrl)] }

    /** The description of the shelf that opens [href], such as its author on Gutenberg. */
    fun findShelf(href: String, feedUrl: String): String? = byKey[shelfKey(href, feedUrl)]

    companion object {
        private const val ATOM = "http://www.w3.org/2005/Atom"
        private val BLOCKS = setOf("p", "div", "br", "li", "ul", "ol", "h1", "h2", "h3", "h4", "h5", "h6", "tr")
        private const val BREAK = '\u0000'
        private val SPACES = Regex("\\s+")

        val EMPTY = OpdsAtomDescriptions(emptyMap())

        private fun idKey(id: String) = "id:${id.trim()}"

        private fun resolve(href: String, feedUrl: String): String =
            feedUrl.toHttpUrlOrNull()?.resolve(href.trim())?.toString() ?: href.trim()

        private fun hrefKey(href: String, feedUrl: String) = "href:${resolve(href, feedUrl)}"

        private fun shelfKey(href: String, feedUrl: String) = "shelf:${resolve(href, feedUrl)}"

        /** Reads [xml] up to the first place it stops being well formed. */
        fun fromAtomFeed(xml: ByteArray, feedUrl: String): OpdsAtomDescriptions {
            val byKey = mutableMapOf<String, String>()
            runCatching {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                parser.setInput(ByteArrayInputStream(xml), null)
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType == XmlPullParser.START_TAG && isAtom(parser, "entry")) {
                        readEntry(parser, feedUrl, byKey)
                    }
                }
            }
            return OpdsAtomDescriptions(byKey)
        }

        private fun isAtom(parser: XmlPullParser, name: String) =
            parser.name == name && (parser.namespace.isNullOrEmpty() || parser.namespace == ATOM)

        private fun readEntry(parser: XmlPullParser, feedUrl: String, byKey: MutableMap<String, String>) {
            val entryDepth = parser.depth
            var id: String? = null
            val hrefs = mutableListOf<String>()
            val shelfHrefs = mutableListOf<String>()
            var summary: String? = null
            var content: String? = null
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
                            if ("acquisition" in rel) hrefs += href
                            if ("subsection" in rel || "opds-catalog" in type) shelfHrefs += href
                        }
                    }
                    isAtom(parser, "summary") -> summary = readText(parser)
                    isAtom(parser, "content") -> content = readText(parser)
                }
            }
            val description = content?.takeIf { it.isNotBlank() } ?: summary?.takeIf { it.isNotBlank() } ?: return
            id?.takeIf { it.isNotBlank() }?.let { byKey[idKey(it)] = description }
            hrefs.forEach { byKey[hrefKey(it, feedUrl)] = description }
            shelfHrefs.forEach { byKey[shelfKey(it, feedUrl)] = description }
        }

        /** The text inside the current element, one paragraph per block element. */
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
