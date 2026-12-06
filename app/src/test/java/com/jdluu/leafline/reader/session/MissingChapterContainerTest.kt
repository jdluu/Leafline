package com.jdluu.leafline.reader.session

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.StringResource
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MissingChapterContainerTest {

    private val present = Url("OEBPS/c1.xhtml")!!
    private val missing = Url("OEBPS/c2.xhtml")!!
    private val presentResource = StringResource("<p>One</p>")

    private val inner = object : Container<Resource> {
        override val entries: Set<Url> = setOf(present)
        override fun get(url: Url): Resource? = if (url == present) presentResource else null
        override fun close() {}
    }

    private val container = MissingChapterContainer(inner, listOf(present, missing), "Missing <here> & gone")

    @Test
    fun aChapterInTheFileIsServedUnchanged() {
        assertSame(presentResource, container[present])
    }

    @Test
    fun aListedChapterMissingFromTheFileGetsAPageThatSaysSo() = runTest {
        val page = container[missing]
        assertNotNull(page)
        val html = page!!.read().getOrNull()!!.decodeToString()
        assertTrue(html, html.contains("Missing &lt;here&gt; &amp; gone"))
    }

    @Test
    fun aLinkWithAFragmentStillFindsTheStandInPage() {
        assertNotNull(container[Url("OEBPS/c2.xhtml#part")!!])
    }

    @Test
    fun aMissingFileOutsideTheReadingOrderStaysMissing() {
        assertNull(container[Url("OEBPS/images/gone.png")!!])
    }
}
