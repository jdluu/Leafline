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

/** Chapters are a few hundred kilobytes; this leaves room for long ones and no more. */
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

/** Pure, so the repairs can be tested without Readium. */
internal object ChapterMarkup {

    private val head = Regex("<head[\\s>/]", RegexOption.IGNORE_CASE)
    private val htmlOpen = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE)

    /**
     * Returns [bytes] itself when nothing needed repairing. The byte-level fixes come
     * first; a chapter the XML parser still refuses, such as one with a `<p>` or `<div>`
     * left open, is parsed as HTML and written out again as XHTML.
     */
    fun repair(bytes: ByteArray): ByteArray {
        // Declared entities can nest into a "billion laughs": the XML parser spends seconds on
        // one before refusing it, or older ones never refuse it. A chapter has no use for its
        // own, since HTML's named ones become numeric references below, so they are dropped.
        val withoutEntities = if (XmlEntityGuard.declaresEntities(bytes)) withoutInternalSubset(bytes) else bytes
        val repaired = ensureHead(strayCharacters(withoutEntities))
        // Text the subset could not be found in, such as UTF-16, is rebuilt as HTML instead,
        // which leaves entities inert.
        if (XmlEntityGuard.declaresEntities(repaired)) return reserialize(repaired) ?: repaired
        return if (isWellFormed(repaired)) repaired else reserialize(repaired) ?: repaired
    }

    private val internalSubset = Regex("<!DOCTYPE([^\\[>]*)\\[[\\s\\S]*?]\\s*>", RegexOption.IGNORE_CASE)

    /** [bytes] with the doctype's internal subset, where entities are declared, removed. */
    internal fun withoutInternalSubset(bytes: ByteArray): ByteArray {
        // Latin-1 maps every byte to one character and back, so other bytes pass through as they are.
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

    /**
     * Whether [bytes] nests more than [MAX_CHAPTER_DEPTH] elements. The tag scan can only
     * overcount, as an HTML `<br>` left open counts as a level, so the parser confirms the
     * few it flags; one the parser refuses outright is taken at the scan's word.
     */
    fun nestsTooDeep(bytes: ByteArray): Boolean =
        XmlEntityGuard.nestsTooDeep(bytes, MAX_CHAPTER_DEPTH) &&
            !isWellFormed(java.io.ByteArrayInputStream(bytes), MAX_CHAPTER_DEPTH)

    /** False when [input] is not well-formed or nests more than [maxDepth] elements. */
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

    /**
     * Whether [resource] is well-formed and no deeper than [MAX_CHAPTER_DEPTH], read in pieces
     * so a chapter too large to hold is checked all the same. One that declares entities is
     * not, as [repair] would drop them.
     */
    suspend fun streamsWellFormed(resource: Readable): Boolean {
        val start = resource.read(0L until ENTITY_SCAN_BYTES).getOrNull() ?: return false
        if (XmlEntityGuard.declaresEntities(start)) return false
        // Closing Readium's stream closes what it reads, and the chapter is still to be served.
        val unclosable = object : Readable by resource {
            override fun close() {}
        }
        return java.io.BufferedInputStream(unclosable.asInputStream(), 64 * 1024).use { isWellFormed(it, MAX_CHAPTER_DEPTH) }
    }

    /** A doctype comes before any markup, so its entities are declared well within this. */
    private const val ENTITY_SCAN_BYTES = 64L * 1024

    /**
     * Parses [bytes] the way a browser parses HTML, which closes what was left open,
     * and writes the result as UTF-8 XHTML. Null when even that fails.
     */
    fun reserialize(bytes: ByteArray): ByteArray? = try {
        // XML names are case-sensitive: keep SVG's viewBox and linearGradient as written.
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
     *    `x <= 5`, becomes `&lt;`;
     *  - an HTML empty element left open, such as `<br>` or `<img src="a.png">`, is
     *    closed (`<br/>`), and an end tag for one (`</br>`) is dropped, since `<br></br>`
     *    is the one element already. Any other unclosed tag is left to [repair], which
     *    parses such a chapter as HTML;
     *  - any other element closed with `/>`, such as Project Gutenberg's `<a id="ch1"/>`,
     *    is written out as `<a id="ch1"></a>`. The same element to XML, but an HTML
     *    parser has no self-closing `<a/>` and leaves it open around the rest of the
     *    chapter, which read aloud and search parse the chapter with, so read aloud could
     *    not find the paragraph on screen and started at the top of the chapter.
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

        // A change due inside the open tag being scanned: closing an empty element's `>`
        // as `/>`, or writing out another element's `/>` as `></name>`.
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
                        // Inside the open tag being changed, as in an attribute value.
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
     * The index of the `>` ending the open tag whose name ends at [nameEnd], or -1 when
     * the tag never ends. Quoted attribute values may hold `>` or `/`.
     */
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

    /**
     * Declares on [html] every namespace prefix the chapter uses but never declares, such
     * as the `epub` in `epub:type`, which XML refuses unbound.
     */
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

    /** The index of the `>` ending an end tag at [lt] for an HTML empty element, or -1. */
    private fun emptyElementEndTag(bytes: ByteArray, lt: Int): Int {
        if (lt + 1 >= bytes.size || bytes[lt + 1] != SLASH) return -1
        var i = tagNameEnd(bytes, lt + 2)
        if (i < 0 || String(bytes, lt + 2, i - lt - 2, Charsets.US_ASCII).lowercase() !in EMPTY_ELEMENTS) return -1
        while (i < bytes.size && bytes[i].toInt().toChar().isWhitespace()) i++
        return if (i < bytes.size && bytes[i] == GREATER_THAN) i else -1
    }

    /**
     * Where the ASCII element name starting at [at] ends, when it is followed by
     * whitespace, `/` or `>`; otherwise -1.
     */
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
    private const val GREATER_THAN = '>'.code.toByte()
    private const val SLASH = '/'.code.toByte()
    private const val QUOTE = '"'.code.toByte()
    private const val APOSTROPHE = '\''.code.toByte()

    /** HTML's empty elements: they have no content, so HTML writes them without a close. */
    private val EMPTY_ELEMENTS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr"
    )
    /**
     * Elements an HTML parser opens and closes around the content anyway, so `<head/>`,
     * common in generated XHTML, is left as it is and keeps the chapter uncopied.
     */
    private val IMPLIED_ELEMENTS = setOf("html", "head", "body")
    private val CDATA_OPEN = "<![CDATA[".toByteArray(Charsets.US_ASCII)
    private val CDATA_CLOSE = "]]>".toByteArray(Charsets.US_ASCII)

    /** Longer than any entity name or code point a real reference uses. */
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
