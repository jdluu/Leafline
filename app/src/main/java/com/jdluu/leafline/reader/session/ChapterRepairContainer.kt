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
 *  - HTML named entities such as `&nbsp;` in a chapter without an XHTML 1.x doctype,
 *    a bare `&`, or a `<` that starts no tag: the XML parser stops at the first one,
 *    and nothing after it is shown.
 *
 * A chapter that cannot be read at all, such as one whose compressed data is damaged,
 * shows [unreadableMessage] instead of the WebView's "Webpage not available".
 *
 * Only the HTML chapters in [htmlReadingOrder] are touched; every other lookup goes to
 * [inner] unchanged.
 */
internal class ChapterRepairContainer(
    private val inner: Container<Resource>,
    htmlReadingOrder: Collection<Url>,
    unreadableMessage: String
) : Container<Resource> by inner {

    private val unreadablePage = chapterNoticePage(unreadableMessage).encodeToByteArray()

    private val chapters: Set<Url> = htmlReadingOrder.map { it.removeFragment() }.toSet()

    override fun get(url: Url): Resource? {
        val resource = inner[url] ?: return null
        if (url.removeFragment() !in chapters) return resource
        return RepairingResource(resource, unreadablePage)
    }
}

/**
 * Reads the chapter once, on first use. When nothing needed repairing, which is nearly
 * always, the copy is dropped and reads go to the original resource; only a repaired
 * chapter is kept in memory.
 */
private class RepairingResource(
    private val inner: Resource,
    private val unreadablePage: ByteArray
) : Resource by inner {

    private val lock = Mutex()
    private var chosen: Readable? = null

    private suspend fun target(): Readable = lock.withLock {
        chosen ?: run {
            val original = inner.read().getOrElse { return@run BytesReadable(unreadablePage) }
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
    fun repair(bytes: ByteArray): ByteArray = ensureHead(strayCharacters(bytes))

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
     * Makes every `&`, and every `<` that starts no markup, something an XML parser
     * accepts:
     *
     *  - an HTML 4 named entity such as `&nbsp;` becomes a numeric reference (`&#160;`);
     *  - a bare `&`, as in `Fish & chips` or a link's `?a=1&b=2`, becomes `&amp;`;
     *  - a `<` that cannot start a tag, comment or declaration, as in `a < b`, `<3` or
     *    `x <= 5`, becomes `&lt;`. An unclosed tag is still an error: telling it apart
     *    would need a parser.
     *
     * The XML entities, numeric references and names this does not know (which a
     * doctype may define) are left as they are, and so is anything inside a CDATA
     * section, where `&` is legal and a script's `&&` must survive.
     *
     * Works on bytes and copies only once a change is needed, so a well-formed chapter
     * costs a single scan.
     */
    fun strayCharacters(bytes: ByteArray): ByteArray {
        var out: java.io.ByteArrayOutputStream? = null
        var copiedUpTo = 0

        fun replace(from: Int, until: Int, with: String) {
            val target = out ?: java.io.ByteArrayOutputStream(bytes.size + 64).also { out = it }
            target.write(bytes, copiedUpTo, from - copiedUpTo)
            target.write(with.toByteArray(Charsets.US_ASCII))
            copiedUpTo = until
        }

        var i = 0
        while (i < bytes.size) {
            when {
                bytes.startsWith(CDATA_OPEN, i) -> {
                    val close = bytes.indexOf(CDATA_CLOSE, i + CDATA_OPEN.size)
                    i = if (close < 0) bytes.size else close + CDATA_CLOSE.size
                }
                bytes[i] == LESS_THAN -> {
                    if (!startsMarkup(bytes, i + 1)) replace(i, i + 1, "&lt;")
                    i++
                }
                bytes[i] != AMPERSAND -> i++
                else -> {
                    val end = referenceEnd(bytes, i)
                    when {
                        end < 0 -> replace(i, i + 1, "&amp;")
                        bytes[i + 1] != HASH -> {
                            val name = String(bytes, i + 1, end - i - 1, Charsets.US_ASCII)
                            HtmlEntities.codepoint(name)?.let { replace(i, end + 1, "&#$it;") }
                        }
                    }
                    i = if (end < 0) i + 1 else end + 1
                }
            }
        }
        val result = out ?: return bytes
        result.write(bytes, copiedUpTo, bytes.size - copiedUpTo)
        return result.toByteArray()
    }

    /**
     * The index of the `;` closing a well-formed reference that starts at [amp]
     * (`&name;`, `&#123;` or `&#x1F;`), or -1 when the `&` starts none.
     */
    private fun referenceEnd(bytes: ByteArray, amp: Int): Int {
        var i = amp + 1
        if (i >= bytes.size) return -1
        val numeric = bytes[i] == HASH
        val hex = numeric && i + 1 < bytes.size && (bytes[i + 1] == 'x'.code.toByte() || bytes[i + 1] == 'X'.code.toByte())
        if (numeric) i += if (hex) 2 else 1
        val start = i
        while (i < bytes.size && i - start < MAX_REFERENCE) {
            val c = bytes[i].toInt().toChar()
            val ok = when {
                hex -> c.isDigit() || c in 'a'..'f' || c in 'A'..'F'
                numeric -> c.isDigit()
                i == start -> c.isAsciiLetter() || c == '_'
                else -> c.isAsciiLetter() || c.isDigit() || c == '_' || c == '-' || c == '.'
            }
            if (!ok) break
            i++
        }
        return if (i > start && i < bytes.size && bytes[i] == SEMICOLON) i else -1
    }

    /**
     * Whether the byte after a `<` can begin markup: a name (an ASCII letter, `_`, `:`,
     * or any non-ASCII byte, since XML names allow those), or `/`, `!` or `?`.
     */
    private fun startsMarkup(bytes: ByteArray, at: Int): Boolean {
        if (at >= bytes.size) return false
        val b = bytes[at].toInt()
        if (b < 0) return true
        val c = b.toChar()
        return c.isAsciiLetter() || c == '_' || c == ':' || c == '/' || c == '!' || c == '?'
    }

    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

    private fun ByteArray.startsWith(prefix: ByteArray, at: Int): Boolean {
        if (at + prefix.size > size) return false
        for (k in prefix.indices) if (this[at + k] != prefix[k]) return false
        return true
    }

    private fun ByteArray.indexOf(needle: ByteArray, from: Int): Int {
        var k = from
        while (k <= size - needle.size) {
            if (startsWith(needle, k)) return k
            k++
        }
        return -1
    }

    private const val AMPERSAND = '&'.code.toByte()
    private const val SEMICOLON = ';'.code.toByte()
    private const val HASH = '#'.code.toByte()
    private const val LESS_THAN = '<'.code.toByte()
    private val CDATA_OPEN = "<![CDATA[".toByteArray(Charsets.US_ASCII)
    private val CDATA_CLOSE = "]]>".toByteArray(Charsets.US_ASCII)

    /** Longer than any entity name or code point a real reference uses. */
    private const val MAX_REFERENCE = 32

    private const val EMPTY_HEAD = "<head></head>"
}
