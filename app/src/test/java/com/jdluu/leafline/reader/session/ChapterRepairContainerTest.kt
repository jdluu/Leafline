package com.jdluu.leafline.reader.session

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.StringResource
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChapterRepairContainerTest {

    private val withHead = Url("OEBPS/c1.xhtml")!!
    private val headless = Url("OEBPS/c2.xhtml")!!
    private val image = Url("OEBPS/cover.svg")!!
    private val entities = Url("OEBPS/c3.xhtml")!!
    private val damaged = Url("OEBPS/c4.xhtml")!!

    /** Reads like a zip entry whose compressed data is corrupt. */
    private val damagedResource = object : Resource by StringResource("") {
        override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> =
            Try.failure(ReadError.Decoding("invalid bit length repeat"))
    }

    private val resources = mapOf(
        withHead to StringResource("<html><head><title>t</title></head><body>One</body></html>"),
        headless to StringResource("<html><body>Two</body></html>"),
        image to StringResource("<svg><body/></svg>"),
        entities to StringResource("<html><head/><body>A&nbsp;B</body></html>"),
        damaged to damagedResource
    )

    private val inner = object : Container<Resource> {
        override val entries: Set<Url> = resources.keys
        override fun get(url: Url): Resource? = resources[url.removeFragment()]
        override fun close() {}
    }

    private val container = ChapterRepairContainer(
        inner,
        listOf(withHead, headless, entities, damaged),
        unreadableMessage = "Damaged <here> & gone"
    )

    private suspend fun text(url: Url) = container[url]!!.read().getOrNull()!!.decodeToString()

    @Test
    fun aChapterWithAHeadReadsUnchanged() = runTest {
        assertEquals("<html><head><title>t</title></head><body>One</body></html>", text(withHead))
    }

    @Test
    fun aChapterWithoutAHeadGetsOne() = runTest {
        val url = Url("OEBPS/c2.xhtml#part")!!
        assertEquals("<html><head></head><body>Two</body></html>", text(url))
        assertEquals(42L, container[url]!!.length().getOrNull())
    }

    @Test
    fun aResourceOutsideTheHtmlReadingOrderIsTheSameObject() {
        assertSame(resources[image], container[image])
    }

    @Test
    fun aChapterWithEntitiesReadsThemAsNumbers() = runTest {
        assertEquals("<html><head/><body>A&#160;B</body></html>", text(entities))
        assertEquals("&#160;", container[entities]!!.read(20L..25L).getOrNull()!!.decodeToString())
    }

    @Test
    fun aChapterThatCannotBeReadShowsTheNoticeInstead() = runTest {
        val html = text(damaged)
        assertTrue(html, html.contains("<p>Damaged &lt;here&gt; &amp; gone</p>"))
        assertEquals(html.length.toLong(), container[damaged]!!.length().getOrNull())
    }

    @Test
    fun aChapterTooLargeToRepairIsStreamedWithoutBeingReadWhole() = runTest {
        val huge = Url("OEBPS/huge.xhtml")!!
        val body = "<html><body><p>open".encodeToByteArray()
        val hugeResource = object : Resource by StringResource("") {
            override suspend fun length(): Try<Long, ReadError> = Try.success(MAX_REPAIR_BYTES + 1)
            override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> {
                checkNotNull(range) { "the whole chapter was read into memory" }
                return Try.success(body.copyOfRange(range.first.toInt(), range.last.toInt() + 1))
            }
        }
        val hugeContainer = ChapterRepairContainer(
            object : Container<Resource> {
                override val entries: Set<Url> = setOf(huge)
                override fun get(url: Url): Resource? = hugeResource.takeIf { url.removeFragment() == huge }
                override fun close() {}
            },
            listOf(huge),
            unreadableMessage = "gone"
        )

        val start = hugeContainer[huge]!!.read(0L..5L).getOrNull()!!.decodeToString()

        assertEquals("<html>", start)
        assertEquals(MAX_REPAIR_BYTES + 1, hugeContainer[huge]!!.length().getOrNull())
    }
}
