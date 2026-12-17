package com.jdluu.leafline

internal object XmlEntityGuard {

    fun declaresEntities(xml: ByteArray): Boolean {
        val text = decode(xml)
        val doctype = text.indexOf("<!DOCTYPE")
        return doctype >= 0 && text.indexOf("<!ENTITY", doctype) >= 0
    }

    const val MAX_DEPTH = 256

    fun nestsTooDeep(xml: ByteArray, maxDepth: Int = MAX_DEPTH): Boolean {
        val text = decode(xml)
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
