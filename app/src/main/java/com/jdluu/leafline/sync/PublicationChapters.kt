package com.jdluu.leafline.sync

import android.util.Xml
import com.jdluu.leafline.XmlEntityGuard
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.xmlpull.v1.XmlPullParser

/**
 * Numbers chapters the way KOReader does: by place in the EPUB's spine, counting the
 * items marked `linear="no"` that Readium leaves out of its reading order. Only the
 * package file's spine is read, so this works the same for an open book and a closed one.
 */
object PublicationChapters {

    suspend fun chapterIndexOf(file: File, locatorJson: String): Int? = withContext(Dispatchers.IO) {
        val href = runCatching { Locator.fromJSON(JSONObject(locatorJson))?.href }.getOrNull()
            ?: return@withContext null
        val spine = spineOf(file) ?: return@withContext null
        spine.indexOfFirst { it.isEquivalent(href) }.takeIf { it >= 0 }
    }

    /** The place to send KOReader: the element at the top of the page, or the chapter's start. */
    suspend fun koreaderPositionOf(file: File, locatorJson: String): String? = withContext(Dispatchers.IO) {
        val index = chapterIndexOf(file, locatorJson) ?: return@withContext null
        val path = KoreaderPosition.pathFromLocator(locatorJson)
        val chapter = path?.let { spineOf(file)?.getOrNull(index) }?.let { chapterBytes(file, it) }
        if (path != null && chapter != null && KoreaderPosition.exists(path, chapter)) {
            KoreaderPosition.inChapter(index, path)
        } else {
            KoreaderPosition.chapterStart(index)
        }
    }

    private fun chapterBytes(file: File, chapter: Url): ByteArray? = try {
        ZipFile(file).use { zip ->
            val entry = chapter.path?.let(zip::getEntry)
            if (entry == null || entry.size > MAX_CHAPTER_BYTES) return null
            zip.getInputStream(entry).use { it.readBytes() }.takeUnless(XmlEntityGuard::declaresEntities)
        }
    } catch (e: Exception) {
        null
    }

    private const val MAX_CHAPTER_BYTES = 4L * 1024 * 1024

    fun spineOf(file: File): List<Url>? = try {
        ZipFile(file).use { zip ->
            val packagePath = zip.elements("META-INF/container.xml")
                ?.firstOrNull { it.name == "rootfile" }?.attributes?.get("full-path") ?: return null
            val packageElements = zip.elements(packagePath) ?: return null
            val packageUrl = Url.fromDecodedPath(packagePath) ?: return null
            val manifest = packageElements.filter { it.name == "item" }
                .mapNotNull { item -> item.attributes["id"]?.let { id -> item.attributes["href"]?.let { id to it } } }
                .toMap()
            packageElements.filter { it.name == "itemref" }.mapNotNull { itemref ->
                val href = itemref.attributes["idref"]?.let(manifest::get) ?: return@mapNotNull null
                (Url(href) ?: Url.fromDecodedPath(href))?.let(packageUrl::resolve)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private class Element(val name: String, val attributes: Map<String, String>)

    private fun ZipFile.elements(path: String): List<Element>? {
        val entry = getEntry(path) ?: return null
        val xml = getInputStream(entry).use { it.readBytes() }
        // An expanded entity bomb throws OutOfMemoryError, which no caller here catches.
        if (XmlEntityGuard.declaresEntities(xml)) return null
        return xml.inputStream().use { input ->
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                setInput(input, null)
            }
            buildList {
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType != XmlPullParser.START_TAG) continue
                    val attributes = (0 until parser.attributeCount).associate {
                        parser.getAttributeName(it) to parser.getAttributeValue(it)
                    }
                    add(Element(parser.name, attributes))
                }
            }
        }
    }
}
