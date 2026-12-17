package com.jdluu.leafline.reader.session

import com.jdluu.leafline.XmlEntityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.util.data.asInputStream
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
 * A book's resources, with common markup slips in HTML chapters repaired before the
 * WebView sees them. Most otherwise left the reader with an error page instead of
 * the chapter:
 *
 *  - No `<head>`: the navigator injects its styles and scripts there and refuses the
 *    chapter, so the WebView showed "Webpage not available".
 *  - HTML named entities such as `&nbsp;` in a chapter without an XHTML 1.x doctype,
 *    a bare `&`, a `<` that starts no tag, or an HTML empty element such as `<br>` or
 *    `<img src="a.png">` left open: the XML parser stops at the first one, and nothing
 *    after it is shown.
 *  - An element such as `<a id="ch1"/>` closed XHTML style: read aloud and search parse
 *    chapters as HTML, which leaves it open, so read aloud started at the chapter's top.
 *  - Any other markup the XML parser refuses, such as a `<p>` or `<div>` left open: the
 *    chapter is parsed as HTML, as a browser would, and written out again as XHTML.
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

private class RepairingResource(
    private val inner: Resource,
    private val unreadablePage: ByteArray
) : Resource by inner {

    private val lock = Mutex()
    private var chosen: Readable? = null

    private suspend fun target(): Readable = lock.withLock {
        chosen ?: run {
            // A repair holds the chapter, a copy, and for HTML a whole DOM in memory at once, so
            // a chapter this large is never repaired. One that is well-formed is served as it is;
            // any other would spin for minutes and can crash the page renderer, so it reads as
            // unreadable at once. Past the second limit Readium itself runs out of memory.
            val size = inner.length().getOrNull()
            if (size != null && size > MAX_REPAIR_BYTES) {
                val servable = size <= MAX_CHAPTER_BYTES && withContext(Dispatchers.IO) {
                    ChapterMarkup.streamsWellFormed(inner)
                }
                return@run if (servable) inner else BytesReadable(unreadablePage)
            }
            val original = inner.read().getOrElse { return@run BytesReadable(unreadablePage) }
            val repaired = try {
                ChapterMarkup.repair(original)
            } catch (_: OutOfMemoryError) {
                original
            }
            // Nested a few thousand deep, a chapter crashes the page renderer every time it
            // opens, and the reader gives up on the whole book; only this chapter is lost now.
            if (ChapterMarkup.nestsTooDeep(repaired)) return@run BytesReadable(unreadablePage)
            if (repaired === original) inner else BytesReadable(repaired)
        }.also { chosen = it }
    }

    override suspend fun length(): Try<Long, ReadError> = target().length()

    override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> = target().read(range)
}

internal const val MAX_REPAIR_BYTES = 4L * 1024 * 1024

/** Readium reads a chapter whole to add its styles; a 32 MB one ran a 256 MB heap out of memory. */
internal const val MAX_CHAPTER_BYTES = 16L * 1024 * 1024

/**
 * Elements a chapter may nest. The emulator's page renderer crashed at 4,500 and held at
 * 3,000; real chapters nest a few dozen, so this is well clear of both.
 */
internal const val MAX_CHAPTER_DEPTH = 1024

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

internal object ChapterMarkup {

    private val head = Regex("<head[\\s>/]", RegexOption.IGNORE_CASE)
    private val htmlOpen = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE)

    fun repair(bytes: ByteArray): ByteArray {
        val withoutEntities = if (XmlEntityGuard.declaresEntities(bytes)) withoutInternalSubset(bytes) else bytes
        val repaired = ensureHead(strayCharacters(withoutEntities))
        if (XmlEntityGuard.declaresEntities(repaired)) return reserialize(repaired) ?: repaired
        return if (isWellFormed(repaired)) repaired else reserialize(repaired) ?: repaired
    }

    private val internalSubset = Regex("<!DOCTYPE([^\\[>]*)\\[[\\s\\S]*?]\\s*>", RegexOption.IGNORE_CASE)

    internal fun withoutInternalSubset(bytes: ByteArray): ByteArray {
        val text = String(bytes, Charsets.ISO_8859_1)
        val match = internalSubset.find(text) ?: return bytes
        val doctype = "<!DOCTYPE ${match.groupValues[1].trim()}>"
        return text.replaceRange(match.range, doctype).toByteArray(Charsets.ISO_8859_1)
    }

    /**
     * Whether an XML parser accepts [bytes], namespaces included as the WebView checks
     * them: an `epub:type` with no `xmlns:epub` declared fails. A doctype's external DTD
     * resolves to nothing, so this never reaches the network.
     */
    fun isWellFormed(bytes: ByteArray): Boolean = isWellFormed(java.io.ByteArrayInputStream(bytes))

    fun nestsTooDeep(bytes: ByteArray): Boolean =
        XmlEntityGuard.nestsTooDeep(bytes, MAX_CHAPTER_DEPTH) &&
            !isWellFormed(java.io.ByteArrayInputStream(bytes), MAX_CHAPTER_DEPTH)

    private fun isWellFormed(input: java.io.InputStream, maxDepth: Int = Int.MAX_VALUE): Boolean = try {
        val factory = javax.xml.parsers.SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        val reader = factory.newSAXParser().xmlReader
        reader.setEntityResolver { _, _ -> org.xml.sax.InputSource(java.io.StringReader("")) }
        reader.contentHandler = object : org.xml.sax.helpers.DefaultHandler() {
            private var depth = 0
            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: org.xml.sax.Attributes?) {
                if (++depth > maxDepth) throw org.xml.sax.SAXException("nested too deep")
            }
            override fun endElement(uri: String?, localName: String?, qName: String?) {
                depth--
            }
        }
        reader.parse(org.xml.sax.InputSource(input))
        true
    } catch (_: org.xml.sax.SAXException) {
        false
    } catch (_: java.io.IOException) {
        false
    }

    suspend fun streamsWellFormed(resource: Readable): Boolean {
        val start = resource.read(0L until ENTITY_SCAN_BYTES).getOrNull() ?: return false
        if (XmlEntityGuard.declaresEntities(start)) return false
        // Closing Readium's stream closes what it reads, and the chapter is still to be served.
        val unclosable = object : Readable by resource {
            override fun close() {}
        }
        return java.io.BufferedInputStream(unclosable.asInputStream(), 64 * 1024).use { isWellFormed(it, MAX_CHAPTER_DEPTH) }
    }

    private const val ENTITY_SCAN_BYTES = 64L * 1024

    fun reserialize(bytes: ByteArray): ByteArray? = try {
        val parser = org.jsoup.parser.Parser.htmlParser().settings(org.jsoup.parser.ParseSettings.preserveCase)
        val document = org.jsoup.Jsoup.parse(java.io.ByteArrayInputStream(bytes), null, "", parser)
        document.childNodes()
            .filter { it is org.jsoup.nodes.XmlDeclaration || it is org.jsoup.nodes.Comment && it.isXmlDeclaration }
            .forEach { it.remove() }
        val html = document.selectFirst("html")
        if (html != null) {
            if (!html.hasAttr("xmlns")) html.attr("xmlns", XHTML_NAMESPACE)
            declarePrefixes(document, html)
        }
        document.outputSettings()
            .syntax(org.jsoup.nodes.Document.OutputSettings.Syntax.xml)
            .escapeMode(org.jsoup.nodes.Entities.EscapeMode.xhtml)
            .charset(Charsets.UTF_8)
            .prettyPrint(false)
        val text = XML_DECLARATION + document.outerHtml()
        text.toByteArray(Charsets.UTF_8).takeIf(::isWellFormed)
    } catch (_: Exception) {
        null
    }

    fun ensureHead(bytes: ByteArray): ByteArray {
        val text = String(bytes, Charsets.ISO_8859_1)
        if (head.containsMatchIn(text)) return bytes
        val insertAt = htmlOpen.find(text)?.range?.last?.plus(1) ?: 0
        val repaired = text.substring(0, insertAt) + EMPTY_HEAD + text.substring(insertAt)
        return repaired.toByteArray(Charsets.ISO_8859_1)
    }

    fun strayCharacters(bytes: ByteArray): ByteArray {
        var out: java.io.ByteArrayOutputStream? = null
        var copiedUpTo = 0

        fun replace(from: Int, until: Int, with: String) {
            val target = out ?: java.io.ByteArrayOutputStream(bytes.size + 64).also { out = it }
            target.write(bytes, copiedUpTo, from - copiedUpTo)
            target.write(with.toByteArray(Charsets.US_ASCII))
            copiedUpTo = until
        }

        var pendingAt = -1
        var pendingLength = 0
        var pendingText = ""
        var i = 0
        while (i < bytes.size) {
            when {
                i == pendingAt -> {
                    replace(i, i + pendingLength, pendingText)
                    i += pendingLength
                    pendingAt = -1
                }
                bytes.startsWith(CDATA_OPEN, i) -> {
                    val close = bytes.indexOf(CDATA_CLOSE, i + CDATA_OPEN.size)
                    i = if (close < 0) bytes.size else close + CDATA_CLOSE.size
                }
                bytes[i] == LESS_THAN -> {
                    if (!startsMarkup(bytes, i + 1)) {
                        replace(i, i + 1, "&lt;")
                        i++
                    } else if (pendingAt >= 0) {
                        i++
                    } else {
                        val endTagClose = emptyElementEndTag(bytes, i)
                        if (endTagClose >= 0) {
                            replace(i, endTagClose + 1, "")
                            i = endTagClose + 1
                        } else {
                            val nameEnd = tagNameEnd(bytes, i + 1)
                            val close = if (nameEnd < 0) -1 else startTagEnd(bytes, nameEnd)
                            if (close >= 0) {
                                val name = String(bytes, i + 1, nameEnd - i - 1, Charsets.US_ASCII)
                                val selfClosed = bytes[close - 1] == SLASH
                                if (name.lowercase() in EMPTY_ELEMENTS) {
                                    if (!selfClosed) {
                                        pendingAt = close
                                        pendingLength = 1
                                        pendingText = "/>"
                                    }
                                } else if (selfClosed && name.lowercase() !in IMPLIED_ELEMENTS) {
                                    pendingAt = close - 1
                                    pendingLength = 2
                                    pendingText = "></$name>"
                                }
                            }
                            i++
                        }
                    }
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

    private fun startTagEnd(bytes: ByteArray, nameEnd: Int): Int {
        var i = nameEnd
        var quote = 0.toByte()
        while (i < bytes.size) {
            val b = bytes[i]
            when {
                quote != 0.toByte() -> if (b == quote) quote = 0
                b == QUOTE || b == APOSTROPHE -> quote = b
                b == LESS_THAN -> return -1
                b == GREATER_THAN -> return i
            }
            i++
        }
        return -1
    }

    private fun declarePrefixes(document: org.jsoup.nodes.Document, html: org.jsoup.nodes.Element) {
        val declared = mutableSetOf("xml", "xmlns")
        val used = mutableSetOf<String>()
        for (element in document.getAllElements()) {
            element.tagName().substringBefore(':', "").takeIf { it.isNotEmpty() }?.let(used::add)
            for (attribute in element.attributes()) {
                val key = attribute.key
                if (key.startsWith("xmlns:")) {
                    declared += key.removePrefix("xmlns:")
                } else {
                    key.substringBefore(':', "").takeIf { it.isNotEmpty() }?.let(used::add)
                }
            }
        }
        for (prefix in used - declared) {
            html.attr("xmlns:$prefix", KNOWN_NAMESPACES[prefix] ?: "urn:leafline:undeclared:$prefix")
        }
    }

    private fun emptyElementEndTag(bytes: ByteArray, lt: Int): Int {
        if (lt + 1 >= bytes.size || bytes[lt + 1] != SLASH) return -1
        var i = tagNameEnd(bytes, lt + 2)
        if (i < 0 || String(bytes, lt + 2, i - lt - 2, Charsets.US_ASCII).lowercase() !in EMPTY_ELEMENTS) return -1
        while (i < bytes.size && bytes[i].toInt().toChar().isWhitespace()) i++
        return if (i < bytes.size && bytes[i] == GREATER_THAN) i else -1
    }

    private fun tagNameEnd(bytes: ByteArray, at: Int): Int {
        if (at >= bytes.size || !bytes[at].toInt().toChar().isAsciiLetter()) return -1
        var i = at + 1
        while (i < bytes.size) {
            val c = bytes[i].toInt().toChar()
            if (!(c.isAsciiLetterOrDigit() || c == '-' || c == '_' || c == '.' || c == ':')) break
            i++
        }
        if (i >= bytes.size) return -1
        val next = bytes[i].toInt().toChar()
        return if (next.isWhitespace() || next == '/' || next == '>') i else -1
    }

    private fun Char.isAsciiLetterOrDigit() = isAsciiLetter() || this in '0'..'9'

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
    private const val GREATER_THAN = '>'.code.toByte()
    private const val SLASH = '/'.code.toByte()
    private const val QUOTE = '"'.code.toByte()
    private const val APOSTROPHE = '\''.code.toByte()

    private val EMPTY_ELEMENTS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr"
    )
    private val IMPLIED_ELEMENTS = setOf("html", "head", "body")
    private val CDATA_OPEN = "<![CDATA[".toByteArray(Charsets.US_ASCII)
    private val CDATA_CLOSE = "]]>".toByteArray(Charsets.US_ASCII)

    private const val MAX_REFERENCE = 32

    private const val EMPTY_HEAD = "<head></head>"
    private const val XHTML_NAMESPACE = "http://www.w3.org/1999/xhtml"
    private val KNOWN_NAMESPACES = mapOf(
        "epub" to "http://www.idpf.org/2007/ops",
        "xlink" to "http://www.w3.org/1999/xlink",
        "svg" to "http://www.w3.org/2000/svg",
        "m" to "http://www.w3.org/1998/Math/MathML"
    )
    private const val XML_DECLARATION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
}
