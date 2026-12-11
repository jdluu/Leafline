package com.jdluu.leafline.reader.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Href
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.util.Url
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NavigatorTocTitlesTest {

    private fun link(href: String, title: String?, children: List<Link> = emptyList()) =
        Link(href = Href(Url(href)!!), title = title, children = children)

    /** Readium 3.4.0's EpubNavigatorFragment.tableOfContentsTitleByHref, verbatim. */
    private fun readiumTitles(linkList: List<Link>): Map<Href, String> {
        var result: MutableMap<Href, String> = mutableMapOf()
        for (link in linkList) {
            val title = link.title ?: ""
            if (title.isNotEmpty()) {
                result[link.href] = title
            }
            val subResult = readiumTitles(link.children)
            @Suppress("UNCHECKED_CAST")
            result = (subResult + result) as MutableMap<Href, String>
        }
        return result
    }

    @Test
    fun titlesMatchWhatReadiumWouldBuild() {
        val toc = listOf(
            link("part1.xhtml", "Part One", listOf(
                link("ch1.xhtml", "Chapter 1", listOf(link("ch1.xhtml#s1", "Section"))),
                link("part1.xhtml", "Part One, again"),
                link("ch2.xhtml", ""),
                link("ch3.xhtml", null),
            )),
            link("ch1.xhtml", "Chapter 1, later"),
            link("ch4.xhtml", "Chapter 4", listOf(link("ch2.xhtml", "Nested chapter 2"))),
            link("ch4.xhtml", "Chapter 4, repeated"),
            link("ch5.xhtml", null, listOf(link("ch5.xhtml", "Chapter 5 from below"))),
        )

        assertEquals(readiumTitles(toc), NavigatorTocTitles.titlesByHref(toc))
    }

    @Test
    fun twentyThousandChaptersTakeAMomentNotAMinute() {
        val toc = (1..20_000).map { link("chapter$it.xhtml", "Chapter $it") }

        val started = System.nanoTime()
        val titles = NavigatorTocTitles.titlesByHref(toc)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertEquals(20_000, titles.size)
        assertEquals("Chapter 20000", titles[toc.last().href])
        assertTrue("took $elapsedMs ms", elapsedMs < 1_000)
    }

    @Test
    fun readiumStillKeepsTheMapWhereItIsPrimed() {
        // If a Readium upgrade moves the field, books open with Readium's own slow map; this
        // fails so the upgrade does not quietly bring the freeze back.
        assertTrue(NavigatorTocTitles.canPrime())
    }
}
