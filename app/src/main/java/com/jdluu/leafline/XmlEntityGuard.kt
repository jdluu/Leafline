package com.jdluu.leafline

/**
 * Spots XML that declares its own entities. Android's pull parser expands them, so a
 * document of a few hundred bytes can nest them into gigabytes and exhaust the app's
 * memory ("billion laughs"). Catalog feeds, OpenSearch descriptions, and an EPUB's
 * container and package files never declare entities, so one that does is refused
 * before any parser sees it. Nesting deep enough to stall a parser is spotted the same way.
 */
internal object XmlEntityGuard {

    fun declaresEntities(xml: ByteArray): Boolean {
        val text = decode(xml)
        val doctype = text.indexOf("<!DOCTYPE")
        return doctype >= 0 && text.indexOf("<!ENTITY", doctype) >= 0
    }

    /** A catalog feed nests a handful of levels; this leaves room for any real one. */
    const val MAX_DEPTH = 256

    /**
     * Spots elements nested deeper than [maxDepth]. The feed parser slows with the square
     * of the nesting, so a few megabytes of nested tags would hold it for hours. One linear
     * pass over the tags; comments, CDATA, declarations, and quoted attribute values are
     * skipped so a `<` or `>` inside them is not taken for a tag.
     */
    fun nestsTooDeep(xml: ByteArray, maxDepth: Int = MAX_DEPTH): Boolean {
        val text = decode(xml)
        // Only a document that starts as XML: a JSON feed's descriptions carry HTML whose
        // unclosed tags (`<br>`) would otherwise count as nesting.
        if (text.trimStart('\uFEFF', '\u00EF', '\u00BB', '\u00BF', ' ', '\t', '\r', '\n').firstOrNull() != '<') return false
        var depth = 0
        var i = text.indexOf('<')
        while (i >= 0 && i < text.length - 1) {
            val next = text[i + 1]
            val end = when {
                text.startsWith("<!--", i) -> text.indexOf("-->", i + 4).let { if (it < 0) -1 else it + 2 }
                text.startsWith("<![CDATA[", i) -> text.indexOf("]]>", i + 9).let { if (it < 0) -1 else it + 2 }
                next == '!' || next == '?' -> text.indexOf('>', i + 2)
                next == '/' -> text.indexOf('>', i + 2).also { depth-- }
                else -> tagEnd(text, i + 1).also { end ->
                    if (end > 0 && text[end - 1] != '/' && ++depth > maxDepth) return true
                }
            }
            if (end < 0) return false
            i = text.indexOf('<', end + 1)
        }
        return false
    }

    /** The `>` closing a start tag, past any quoted attribute value, or -1. */
    private fun tagEnd(text: String, from: Int): Int {
        var quote = 0.toChar()
        for (j in from until text.length) {
            val c = text[j]
            when {
                quote != 0.toChar() -> if (c == quote) quote = 0.toChar()
                c == '"' || c == '\'' -> quote = c
                c == '>' -> return j
            }
        }
        return -1
    }

    /** UTF-16 needs decoding to be searched; anything else is searched byte for byte. */
    private fun decode(xml: ByteArray): String {
        val b0 = xml.getOrNull(0)?.toInt()?.and(0xFF)
        val b1 = xml.getOrNull(1)?.toInt()?.and(0xFF)
        val charset = when {
            b0 == 0xFE && b1 == 0xFF -> Charsets.UTF_16BE
            b0 == 0xFF && b1 == 0xFE -> Charsets.UTF_16LE
            b0 == 0x00 && b1 == '<'.code -> Charsets.UTF_16BE
            b0 == '<'.code && b1 == 0x00 -> Charsets.UTF_16LE
            else -> Charsets.ISO_8859_1
        }
        return String(xml, charset)
    }
}
