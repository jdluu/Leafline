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

    /** A chapter that serves ranges but fails the test if anyone reads it whole. */
    private class LargeChapter(private val bytes: ByteArray, private val reportedLength: Long = bytes.size.toLong()) :
        Resource by StringResource("") {
        var closed = false
        override suspend fun length(): Try<Long, ReadError> = Try.success(reportedLength)
        override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> {
            checkNotNull(range) { "the whole chapter was read into memory" }
            val start = range.first.coerceIn(0L, bytes.size.toLong()).toInt()
            val end = (range.last + 1).coerceIn(start.toLong(), bytes.size.toLong()).toInt()
            return Try.success(bytes.copyOfRange(start, end))
        }
        override fun close() { closed = true }
    }

    private fun containerOf(chapter: Resource): Pair<ChapterRepairContainer, Url> {
        val url = Url("OEBPS/large.xhtml")!!
        return ChapterRepairContainer(
            object : Container<Resource> {
                override val entries: Set<Url> = setOf(url)
                override fun get(url: Url): Resource? = chapter
                override fun close() {}
            },
            listOf(url),
            unreadableMessage = "gone"
        ) to url
    }

    private fun largeChapter(paragraph: String): ByteArray = buildString {
        append("<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>t</title></head><body>")
        while (length <= MAX_REPAIR_BYTES) append(paragraph)
        append("</body></html>")
    }.encodeToByteArray()

    @Test
    fun aWellFormedChapterTooLargeToRepairIsStreamedAsItIs() = runTest {
        val chapter = LargeChapter(largeChapter("<p>The quick brown fox.</p>"))
        val (large, url) = containerOf(chapter)

        assertEquals("<html", large[url]!!.read(0L..4L).getOrNull()!!.decodeToString())
        assertEquals(chapter.length().getOrNull(), large[url]!!.length().getOrNull())
        assertTrue("checking it must not close it", !chapter.closed)
    }

    @Test
    fun aMalformedChapterTooLargeToRepairReadsAsUnreadable() = runTest {
        val (large, url) = containerOf(LargeChapter(largeChapter("<p>The quick brown fox.")))

        assertTrue(large[url]!!.read().getOrNull()!!.decodeToString().contains("gone"))
    }

    @Test
    fun aLargeChapterThatDeclaresEntitiesReadsAsUnreadable() = runTest {
        val declared = largeChapter("<p>fox</p>").decodeToString()
            .replaceFirst("<html", "<?xml version=\"1.0\"?><!DOCTYPE html [<!ENTITY a \"b\">]><html")
        val (large, url) = containerOf(LargeChapter(declared.encodeToByteArray()))

        assertTrue(large[url]!!.read().getOrNull()!!.decodeToString().contains("gone"))
    }

    @Test
    fun aChapterPastWhatReadiumCanHoldReadsAsUnreadableWithoutBeingRead() = runTest {
        val chapter = object : Resource by StringResource("") {
            override suspend fun length(): Try<Long, ReadError> = Try.success(MAX_CHAPTER_BYTES + 1)
            override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> =
                error("a chapter this large is not read at all")
        }
        val (large, url) = containerOf(chapter)

        assertTrue(large[url]!!.read().getOrNull()!!.decodeToString().contains("gone"))
    }

    private fun nested(levels: Int, inner: String = "<p>Innermost.</p>") =
        "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>t</title></head><body>" +
            "<div>".repeat(levels) + inner + "</div>".repeat(levels) + "</body></html>"

    @Test
    fun aChapterNestedPastTheLimitReadsAsUnreadable() = runTest {
        // 10,000 levels crashed the emulator's page renderer on every open.
        val (deep, url) = containerOf(StringResource(nested(10_000)))
        assertTrue(deep[url]!!.read().getOrNull()!!.decodeToString().contains("gone"))

        val (fine, fineUrl) = containerOf(StringResource(nested(MAX_CHAPTER_DEPTH - 10)))
        assertTrue(fine[fineUrl]!!.read().getOrNull()!!.decodeToString().contains("Innermost."))
    }

    @Test
    fun aMalformedChapterIsRepairedNotRefusedForItsOpenTags() = runTest {
        // Each <br> left open counts as a level to a tag scan; the repair closes them.
        val brs = "<html><head><title>t</title></head><body><p>" + "line<br>".repeat(2_000) + "</p></body></html>"
        val (container, url) = containerOf(StringResource(brs))
        val html = container[url]!!.read().getOrNull()!!.decodeToString()
        assertTrue(html.take(200), !html.contains("gone") && html.contains("line<br/>line"))
    }

    @Test
    fun aLargeChapterNestedPastTheLimitReadsAsUnreadable() = runTest {
        val deep = nested(MAX_CHAPTER_DEPTH + 1, inner = String(largeChapter("<p>fox</p>")).substringAfter("<body>").substringBefore("</body>"))
        val (large, url) = containerOf(LargeChapter(deep.encodeToByteArray()))
        assertTrue(large[url]!!.read().getOrNull()!!.decodeToString().contains("gone"))
    }
}
