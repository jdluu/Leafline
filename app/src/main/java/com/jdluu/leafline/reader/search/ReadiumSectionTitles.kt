package com.jdluu.leafline.reader.search

import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.use
import org.readium.r2.shared.util.resource.InMemoryResource
import org.readium.r2.shared.util.resource.content.HtmlResourceContentExtractor

/** Search section titles for [publication], measured with Readium's own text extraction. */
fun Publication.searchSectionTitles(): suspend (Locator) -> String? {
    val titles = SearchSectionTitles(
        entries = tableOfContents.flatten().map { it.href.toString() to it.title },
        anchorProgressions = { file, fragments ->
            val html = Url(file)?.let { get(it) }?.use { resource -> resource.read().getOrNull() }
                ?.decodeToString()
            html?.let {
                AnchorTextPositions.progressions(it, fragments) { marked ->
                    val resource = InMemoryResource(marked.encodeToByteArray(), PLACEHOLDER_URL)
                    resource.use { r -> HtmlResourceContentExtractor().extractText(r).getOrNull() }
                }
            }
        }
    )
    return { locator ->
        titles.titleFor(locator.href.toString(), locator.locations.progression, locator.title)
    }
}

private fun List<Link>.flatten(): List<Link> = flatMap { listOf(it) + it.children.flatten() }

private val PLACEHOLDER_URL = AbsoluteUrl("file:///search-section.xhtml")!!
