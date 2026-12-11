package com.jdluu.leafline

/**
 * Spots XML that declares its own entities. Android's pull parser expands them, so a
 * document of a few hundred bytes can nest them into gigabytes and exhaust the app's
 * memory ("billion laughs"). Catalog feeds, OpenSearch descriptions, and an EPUB's
 * container and package files never declare entities, so one that does is refused
 * before any parser sees it.
 */
internal object XmlEntityGuard {

    fun declaresEntities(xml: ByteArray): Boolean {
        val text = decode(xml)
        val doctype = text.indexOf("<!DOCTYPE")
        return doctype >= 0 && text.indexOf("<!ENTITY", doctype) >= 0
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
