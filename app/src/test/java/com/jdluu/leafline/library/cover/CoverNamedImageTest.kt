package com.jdluu.leafline.library.cover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType

@RunWith(RobolectricTestRunner::class)
class CoverNamedImageTest {

    private fun link(href: String, type: MediaType? = null) = Link(href = Url(href)!!, mediaType = type)

    @Test
    fun anImageNamedCoverIsFound() {
        val links = listOf(
            link("text/chapter1.xhtml", MediaType.XHTML),
            link("images/map.jpg", MediaType.JPEG),
            link("images/Cover-front.JPG")
        )
        assertEquals("images/Cover-front.JPG", PublicationCoverWriter.coverNamedImage(links)?.href.toString())
    }

    @Test
    fun aPageNamedCoverIsNotAnImage() {
        val links = listOf(link("text/cover.xhtml", MediaType.XHTML), link("images/plate.png", MediaType.PNG))
        assertNull(PublicationCoverWriter.coverNamedImage(links))
    }

    @Test
    fun onlyTheFileNameCounts() {
        assertNull(PublicationCoverWriter.coverNamedImage(listOf(link("covers/page1.png", MediaType.PNG))))
    }
}
