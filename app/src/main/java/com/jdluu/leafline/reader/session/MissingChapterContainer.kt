package com.jdluu.leafline.reader.session

import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.StringResource

/**
 * A book's resources, with a short page standing in for any chapter the EPUB lists in
 * its reading order but does not contain. Without it the reader shows the WebView's own
 * "Webpage not available" error, with an internal address and a network error code,
 * for what is a damaged file. Every other lookup goes to [inner] unchanged.
 */
internal class MissingChapterContainer(
    private val inner: Container<Resource>,
    readingOrder: Collection<Url>,
    message: String
) : Container<Resource> by inner {

    private val readingOrder: Set<Url> = readingOrder.map { it.removeFragment() }.toSet()

    private val page = chapterNoticePage(message)

    override fun get(url: Url): Resource? =
        inner[url] ?: if (url.removeFragment() in readingOrder) StringResource(page) else null
}

/** A chapter-sized page holding only [message], for a chapter the reader cannot show. */
internal fun chapterNoticePage(message: String): String {
    val text = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return """<?xml version="1.0" encoding="utf-8"?>
        |<html xmlns="http://www.w3.org/1999/xhtml"><head><title></title></head>
        |<body><p>$text</p></body></html>""".trimMargin()
}
