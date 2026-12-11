package com.jdluu.leafline.reader.session

import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.publication.Href
import org.readium.r2.shared.publication.Link

/**
 * The chapter titles Readium's EPUB navigator puts on every location it reports, built
 * without its cost.
 *
 * Readium 3.4.0 builds this map on the main thread the first time a page settles, and it
 * copies the whole map once per contents entry. A book with 20,000 chapters froze the reader
 * for about 40 seconds, long enough for any touch to end in an "app not responding" dialog.
 */
internal object NavigatorTocTitles {

    /** Readium's lazily built map; R8 keeps the name (see proguard-rules.pro). */
    private const val FIELD = "tableOfContentsTitleByHref\$delegate"

    /**
     * The same map Readium builds: an entry's own title wins over its descendants', and a
     * later sibling's title replaces an earlier one for the same href. Each entry is copied
     * once per level above it, not once per entry before it.
     */
    fun titlesByHref(toc: List<Link>): Map<Href, String> {
        val result = HashMap<Href, String>()
        for (link in toc) {
            val title = link.title.orEmpty()
            if (title.isNotEmpty()) result[link.href] = title
            for ((href, childTitle) in titlesByHref(link.children)) {
                result.putIfAbsent(href, childTitle)
            }
        }
        return result
    }

    /**
     * Hands [navigator] a map built off the main thread. Call it before the navigator reports
     * its first location. Returns false, leaving Readium to build its own, if the field moved.
     */
    fun prime(navigator: EpubNavigatorFragment, titles: Map<Href, String>): Boolean = runCatching {
        EpubNavigatorFragment::class.java.getDeclaredField(FIELD).apply {
            isAccessible = true
            set(navigator, lazyOf(titles))
        }
        true
    }.getOrDefault(false)

    /** True while Readium still keeps the map where [prime] writes it. */
    fun canPrime(): Boolean = runCatching {
        EpubNavigatorFragment::class.java.getDeclaredField(FIELD).type == Lazy::class.java
    }.getOrDefault(false)
}
