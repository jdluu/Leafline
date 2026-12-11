package com.jdluu.leafline.reader.session

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.data.Readable
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.resource.Resource

/**
 * A book's resources, with two common markup slips in HTML chapters repaired before the
 * WebView sees them. Each one otherwise left the reader with an error page instead of
 * the chapter:
 *
 *  - No `<head>`: the navigator injects its styles and scripts there and refuses the
 *    chapter, so the WebView showed "Webpage not available".
 *  - HTML named entities such as `&nbsp;` in a chapter without an XHTML 1.x doctype:
 *    the XML parser stops at the first one, and nothing after it is shown.
 *
 * Only the HTML chapters in [htmlReadingOrder] are touched; every other lookup goes to
 * [inner] unchanged.
 */
internal class ChapterRepairContainer(
    private val inner: Container<Resource>,
    htmlReadingOrder: Collection<Url>
) : Container<Resource> by inner {

    private val chapters: Set<Url> = htmlReadingOrder.map { it.removeFragment() }.toSet()

    override fun get(url: Url): Resource? {
        val resource = inner[url] ?: return null
        if (url.removeFragment() !in chapters) return resource
        return RepairingResource(resource)
    }
}

/**
 * Reads the chapter once, on first use. When nothing needed repairing, which is nearly
 * always, the copy is dropped and reads go to the original resource; only a repaired
 * chapter is kept in memory.
 */
private class RepairingResource(private val inner: Resource) : Resource by inner {

    private val lock = Mutex()
    private var chosen: Readable? = null

    private suspend fun target(): Readable = lock.withLock {
        chosen ?: run {
            val original = inner.read().getOrElse { return@run inner }
            val repaired = ChapterMarkup.repair(original)
            if (repaired === original) inner else BytesReadable(repaired)
        }.also { chosen = it }
    }

    override suspend fun length(): Try<Long, ReadError> = target().length()

    override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> = target().read(range)
}

private class BytesReadable(private val bytes: ByteArray) : Readable {
    override suspend fun length(): Try<Long, ReadError> = Try.success(bytes.size.toLong())

    override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> {
        if (range == null) return Try.success(bytes)
        val start = range.first.coerceIn(0L, bytes.size.toLong()).toInt()
        val end = (range.last + 1).coerceIn(start.toLong(), bytes.size.toLong()).toInt()
        return Try.success(bytes.copyOfRange(start, end))
    }

    override fun close() {}
}

/** Pure, so the repairs can be tested without Readium. */
internal object ChapterMarkup {

    private val head = Regex("<head[\\s>/]", RegexOption.IGNORE_CASE)
    private val htmlOpen = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE)

    /** Returns [bytes] itself when nothing needed repairing. */
    fun repair(bytes: ByteArray): ByteArray = ensureHead(numericEntities(bytes))

    /**
     * Adds an empty `<head>` after the opening `<html>` tag, or at the start when there
     * is none.
     *
     * Read as Latin-1 so every byte maps to one character and back: the tags are ASCII,
     * so a UTF-8 chapter's text passes through untouched.
     */
    fun ensureHead(bytes: ByteArray): ByteArray {
        val text = String(bytes, Charsets.ISO_8859_1)
        if (head.containsMatchIn(text)) return bytes
        val insertAt = htmlOpen.find(text)?.range?.last?.plus(1) ?: 0
        val repaired = text.substring(0, insertAt) + EMPTY_HEAD + text.substring(insertAt)
        return repaired.toByteArray(Charsets.ISO_8859_1)
    }

    /**
     * Rewrites each HTML 4 named entity, such as `&nbsp;`, as a numeric reference such
     * as `&#160;`, which every XML parser reads. The five XML entities and any name this
     * does not know are left as they are.
     *
     * Works on bytes and copies only once a replacement is found, so a chapter without
     * one costs a single scan.
     */
    fun numericEntities(bytes: ByteArray): ByteArray {
        var out: java.io.ByteArrayOutputStream? = null
        var copiedUpTo = 0
        var i = 0
        while (i < bytes.size) {
            if (bytes[i] != AMPERSAND) {
                i++
                continue
            }
            val nameStart = i + 1
            var end = nameStart
            while (end < bytes.size && end - nameStart <= MAX_NAME && bytes[end].isAsciiAlphanumeric()) end++
            if (end == nameStart || end >= bytes.size || bytes[end] != SEMICOLON) {
                i = nameStart
                continue
            }
            val codepoint = HtmlEntities.codepoint(String(bytes, nameStart, end - nameStart, Charsets.US_ASCII))
            if (codepoint == null) {
                i = end + 1
                continue
            }
            val target = out ?: java.io.ByteArrayOutputStream(bytes.size + 64).also { out = it }
            target.write(bytes, copiedUpTo, i - copiedUpTo)
            target.write("&#$codepoint;".toByteArray(Charsets.US_ASCII))
            copiedUpTo = end + 1
            i = end + 1
        }
        val result = out ?: return bytes
        result.write(bytes, copiedUpTo, bytes.size - copiedUpTo)
        return result.toByteArray()
    }

    private fun Byte.isAsciiAlphanumeric(): Boolean {
        val c = toInt()
        return c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code
    }

    private const val AMPERSAND = '&'.code.toByte()
    private const val SEMICOLON = ';'.code.toByte()

    /** The longest HTML 4 entity name is eight characters (`thetasym`). */
    private const val MAX_NAME = 8

    private const val EMPTY_HEAD = "<head></head>"
}
