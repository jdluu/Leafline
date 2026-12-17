package com.jdluu.leafline.opds

import com.jdluu.leafline.JsonNesting
import com.jdluu.leafline.XmlEntityGuard
import com.jdluu.leafline.library.PlainDescription
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedResult
import com.jdluu.leafline.opds.model.OpdsGroup
import com.jdluu.leafline.opds.model.OpdsNavigationLink
import org.readium.r2.opds.OPDS1Parser
import org.readium.r2.opds.OPDS2Parser
import org.readium.r2.shared.opds.Feed
import org.readium.r2.shared.opds.ParseData
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.opds.numberOfItems
import org.readium.r2.shared.util.Url

/**
 * Parser for OPDS 1.x (Atom XML) and OPDS 2.0 (JSON) feeds.
 */
object OpdsParser {

    private const val REL_ACQUISITION = "http://opds-spec.org/acquisition"
    private const val REL_IMAGE = "http://opds-spec.org/image"
    private const val REL_IMAGE_THUMBNAIL = "http://opds-spec.org/image/thumbnail"
    private const val REL_SEARCH = "search"
    private const val REL_NEXT = "next"
    private const val REL_PREVIOUS = "previous"

    fun parse(data: ByteArray, feedUrlString: String, isJson: Boolean = false): OpdsFeedResult {
        val baseUrl = Url(feedUrlString) ?: throw OpdsReadableException("That isn't a web address. Check the catalog's address.")
        // A catalog never declares entities; one that does could expand them until the app runs
        // out of memory, so it reads as no catalog at all.
        if (XmlEntityGuard.declaresEntities(data)) throw OpdsNotAFeedException()
        // Nesting no catalog uses: the XML parser slows with its square and the JSON one
        // recurses once per level, so either would stall or overflow before failing.
        val text = String(data, Charsets.ISO_8859_1)
        val looksLikeJson = text.trimStart('\u00EF', '\u00BB', '\u00BF', ' ', '\t', '\r', '\n').firstOrNull().let { it == '{' || it == '[' }
        if (XmlEntityGuard.nestsTooDeep(data) || (looksLikeJson && JsonNesting.tooDeep(text))) {
            throw OpdsNotAFeedException()
        }

        // Try the format the server named first, then the other: some servers label
        // an Atom feed as JSON or the reverse. When neither reads, the address is a web
        // page or some other document, and the parsers' own errors mean nothing to a reader.
        val parsers = listOf<(ByteArray, Url) -> ParseData>(OPDS2Parser::parse, OPDS1Parser::parse)
            .let { if (isJson) it else it.reversed() }
        val parseData: ParseData = parsers.firstNotNullOfOrNull { parser ->
            runCatching { parser(data, baseUrl) }.getOrNull()
                ?.takeIf { it.feed != null || it.publication != null }
        } ?: throw OpdsNotAFeedException()

        val feed: Feed? = parseData.feed
        val singlePub: Publication? = parseData.publication
        // Only read again when some entry arrives without a description.
        val descriptions = lazy { OpdsAtomDescriptions.fromAtomFeed(data, feedUrlString) }

        return if (feed != null) {
            convertFeedToResult(feed, baseUrl, feedUrlString, data, descriptions)
        } else {
            val book = convertPublicationToBook(checkNotNull(singlePub), baseUrl, feedUrlString, descriptions)
            OpdsFeedResult(
                title = singlePub.metadata.title.orEmpty().ifBlank { "Publication" },
                feedUrl = feedUrlString,
                books = listOf(book)
            )
        }
    }

    private fun convertFeedToResult(
        feed: Feed,
        baseUrl: Url,
        feedUrlString: String,
        data: ByteArray,
        descriptions: Lazy<OpdsAtomDescriptions>
    ): OpdsFeedResult {
        // A feed may list one entry twice; a repeated id would crash the keyed list.
        val books = feed.publications.map { convertPublicationToBook(it, baseUrl, feedUrlString, descriptions) }.distinctBy { it.id }

        val navigationCandidateLinks = feed.navigation + feed.links.filter { link ->
            link.rels.contains("subsection") ||
                link.rels.any { it.contains("subsection") } ||
                link.rels.contains("http://opds-spec.org/sort/new") ||
                link.rels.contains("http://opds-spec.org/sort/popular") ||
                (link.title != null && link.mediaType?.matches("application/atom+xml") == true &&
                    !link.rels.contains("self") && !link.rels.contains(REL_SEARCH) &&
                    !link.rels.contains(REL_NEXT) && !link.rels.contains(REL_PREVIOUS))
        }

        val navigationLinks = navigationCandidateLinks
            .distinctBy { it.href.toString() }
            .map { link ->
                val resolvedUrl = link.href.resolve(baseUrl)?.toString() ?: link.href.toString()
                OpdsNavigationLink(
                    title = link.title ?: "Section",
                    href = resolvedUrl,
                    subtitle = descriptions.value.findShelf(resolvedUrl, feedUrlString),
                    count = link.properties.numberOfItems?.takeIf { it >= 0 }
                )
            }

        val groups = feed.groups.map { group ->
            OpdsGroup(
                title = group.title,
                books = group.publications.map { convertPublicationToBook(it, baseUrl, feedUrlString, descriptions) }.distinctBy { it.id },
                navigationLinks = group.links.map { link ->
                    val resolvedUrl = link.href.resolve(baseUrl)?.toString() ?: link.href.toString()
                    OpdsNavigationLink(
                        title = link.title ?: "Section",
                        href = resolvedUrl,
                        count = link.properties.numberOfItems?.takeIf { it >= 0 }
                    )
                }
            )
        }

        val searchLink = feed.links.firstOrNull { it.rels.contains(REL_SEARCH) }
            ?: feed.links.firstOrNull { it.rels.any { rel -> rel.contains("search") } }

        // Resolving a templated link drops its placeholders, so the template is resolved as text.
        // Readium leaves out an Atom search link with placeholders, so that one is read again.
        val searchTemplateUrl = searchLink?.let { OpdsSearchTemplate.resolve(it.href.toString(), feedUrlString) }
            ?: OpdsSearchTemplate.fromAtomFeed(data, feedUrlString)

        val nextLink = feed.links.firstOrNull { it.rels.contains(REL_NEXT) }
        val nextPageUrl = nextLink?.href?.resolve(baseUrl)?.toString() ?: nextLink?.href?.toString()

        val prevLink = feed.links.firstOrNull { it.rels.contains(REL_PREVIOUS) }
        val prevPageUrl = prevLink?.href?.resolve(baseUrl)?.toString() ?: prevLink?.href?.toString()

        return OpdsFeedResult(
            title = feed.title.ifBlank { "Catalog" },
            feedUrl = feedUrlString,
            books = books,
            navigationLinks = navigationLinks,
            groups = groups,
            searchTemplateUrl = searchTemplateUrl,
            nextPageUrl = nextPageUrl,
            previousPageUrl = prevPageUrl,
            // OPDS 2 `numberOfItems` or OPDS 1 `opensearch:totalResults`. On a shelf of
            // shelves it counts the shelves, so it is kept only where books are listed.
            totalBooks = books.takeIf { it.isNotEmpty() }?.let {
                (feed.metadata.numberOfItems ?: descriptions.value.totalResults)?.takeIf { it > 0 }
            }
        )
    }

    private fun convertPublicationToBook(
        pub: Publication,
        baseUrl: Url,
        feedUrlString: String,
        descriptions: Lazy<OpdsAtomDescriptions>
    ): OpdsBook {
        val title = pub.metadata.title.orEmpty().ifBlank { "Untitled" }
        val authors = pub.metadata.authors
            .mapNotNull { it.name.trim().ifBlank { null } }
            .distinctBy { it.lowercase() }
        val author = authors.joinToString(", ").ifBlank { null }

        val imageSubcollectionLinks = pub.subcollections["images"]
            ?.flatMap { it.links }
            .orEmpty()

        val coverLink = imageSubcollectionLinks.firstOrNull()
            ?: pub.linkWithRel(REL_IMAGE)
            ?: pub.linkWithRel(REL_IMAGE_THUMBNAIL)
            ?: pub.linkWithRel("cover")
            ?: pub.links.firstOrNull {
                it.rels.contains(REL_IMAGE) ||
                    it.rels.contains(REL_IMAGE_THUMBNAIL) ||
                    it.rels.contains("cover")
            } ?: pub.links.firstOrNull { it.mediaType?.isBitmap == true }

        val acquisitionLink = epubLink(pub.links)

        val downloadUrl = acquisitionLink?.href?.let { href ->
            href.resolve(baseUrl)?.toString() ?: href.toString()
        }

        // Readium drops some cover links it cannot read; the feed itself still has them.
        val coverUrl = coverLink?.href?.let { href ->
            href.resolve(baseUrl)?.toString() ?: href.toString()
        } ?: descriptions.value.findCover(pub.metadata.identifier, downloadUrl, feedUrlString)

        // The catalog list is keyed by id, so an entry without one needs a fallback
        // that two different books cannot share: a title alone repeats too often.
        val id = pub.metadata.identifier?.ifBlank { null }
            ?: downloadUrl
            ?: "title:$title|author:${author.orEmpty()}"

        // Catalogs pass EPUB descriptions on as they are, HTML and all.
        val summary = PlainDescription.of(pub.metadata.description)
            ?: descriptions.value.find(pub.metadata.identifier, downloadUrl, feedUrlString)?.let(PlainDescription::of)

        // A category without a label (Grimmory writes only `term`) is named by its term.
        val categories = pub.metadata.subjects
            .mapNotNull { it.name.trim().ifBlank { null } ?: it.code?.trim()?.ifBlank { null } }
            .distinctBy { it.lowercase() }
            .ifEmpty { descriptions.value.findCategories(pub.metadata.identifier, downloadUrl, feedUrlString) }

        val series = pub.metadata.belongsToSeries.firstOrNull { it.name.isNotBlank() }
            ?.let { it.name.trim() to it.position }
            ?: descriptions.value.findSeries(pub.metadata.identifier, downloadUrl, feedUrlString)

        return OpdsBook(
            id = id,
            title = title,
            author = author,
            summary = summary,
            coverUrl = coverUrl,
            downloadUrl = downloadUrl,
            categories = categories,
            authors = authors,
            series = series?.first,
            seriesPosition = series?.second,
            publisher = pub.metadata.publishers.mapNotNull { it.name.trim().ifBlank { null } }
                .distinct().joinToString(", ").ifBlank { null },
            language = pub.metadata.languages.firstOrNull()?.trim()?.ifBlank { null },
            publishedYear = pub.metadata.published?.let {
                java.time.Instant.ofEpochSecond(it.epochSeconds).atZone(java.time.ZoneOffset.UTC).year
            }
        )
    }

    /**
     * The link to download, or null when the catalog has no EPUB of the book. Servers list
     * one link per format in any order, so a declared EPUB wins over a link with no format,
     * and a link that declares another format is never used. A sample is not the book.
     */
    private fun epubLink(links: List<Link>): Link? {
        val candidates = links.filterNot { link ->
            link.rels.any { it.startsWith("$REL_ACQUISITION/sample") || it == "preview" }
        }
        return candidates.firstOrNull { it.mediaType?.toString()?.contains("epub", ignoreCase = true) == true }
            ?: candidates.firstOrNull { it.href.toString().substringBefore('?').endsWith(".epub", ignoreCase = true) }
            ?: candidates.firstOrNull { link ->
                link.rels.any { it.contains("acquisition") } &&
                    (link.mediaType == null || link.mediaType?.toString() == "application/octet-stream")
            }
    }
}

/** The address answered, but with a web page or other document instead of a catalog feed. */
internal class OpdsNotAFeedException : OpdsReadableException(
    "This address doesn't lead to a catalog. Check the catalog's OPDS address, which often ends in /opds."
)
