package com.jdluu.leafline

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.util.zip.ZipFile

/**
 * Spots an EPUB whose container, package, or table of contents nests deeper than any real
 * book. Readium builds those documents into trees and walks them with one call per level,
 * so a contents page of a few kilobytes nested ten thousand deep overflows the stack and
 * takes the app down. Chapters are left alone: the WebView renders them, not that parser.
 */
internal object EpubXmlNesting {

    /** Enough of each document to hold any real one; nesting has to appear early to matter. */
    private const val MAX_SCAN_BYTES = 4 * 1024 * 1024

    fun tooDeep(epub: File): Boolean = runCatching {
        ZipFile(epub).use { zip ->
            val structural = zip.entries().asSequence()
                .map { it.name }
                .filter { name ->
                    val lower = name.lowercase()
                    lower.endsWith(".opf") || lower.endsWith(".ncx") || lower.endsWith(".xml")
                }
                .toList()
            if (structural.any { XmlEntityGuard.nestsTooDeep(read(zip, it) ?: return@any false) }) {
                return@use true
            }
            structural.filter { it.lowercase().endsWith(".opf") }
                .flatMap { opf -> navigationDocuments(opf, read(zip, opf) ?: return@flatMap emptyList()) }
                .any { XmlEntityGuard.nestsTooDeep(read(zip, it) ?: return@any false) }
        }
    }.getOrDefault(false)

    private fun read(zip: ZipFile, name: String): ByteArray? {
        val entry = zip.getEntry(name) ?: return null
        return zip.getInputStream(entry).use { input ->
            val buffer = ByteArray(MAX_SCAN_BYTES)
            var total = 0
            while (total < buffer.size) {
                val count = input.read(buffer, total, buffer.size - total)
                if (count < 0) break
                total += count
            }
            buffer.copyOf(total)
        }
    }

    /** Zip paths of the package's EPUB 3 navigation document and any NCX it lists. */
    private fun navigationDocuments(opfPath: String, opf: ByteArray): List<String> {
        if (XmlEntityGuard.declaresEntities(opf)) return emptyList()
        val found = mutableListOf<String>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(ByteArrayInputStream(opf), null)
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
                val href = parser.getAttributeValue(null, "href") ?: continue
                val properties = parser.getAttributeValue(null, "properties").orEmpty()
                val mediaType = parser.getAttributeValue(null, "media-type").orEmpty()
                if ("nav" in properties.split(' ') || mediaType == "application/x-dtbncx+xml") {
                    resolve(opfPath, href)?.let(found::add)
                }
            }
        }
        return found
    }

    private fun resolve(opfPath: String, href: String): String? = runCatching {
        URI("zip:///").resolve(URI(null, null, opfPath, null)).resolve(URI(href)).path?.removePrefix("/")
    }.getOrNull()
}
