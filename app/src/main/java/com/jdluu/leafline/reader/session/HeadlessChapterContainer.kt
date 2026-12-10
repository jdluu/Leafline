package com.jdluu.leafline.reader.session

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.map

/**
 * A book's resources, with an empty `<head>` added to any HTML chapter that has none.
 *
 * The navigator injects its styles and scripts into `<head>` and refuses a chapter
 * without one, so the reader showed the WebView's "Webpage not available" error for
 * text that is otherwise readable. Only the HTML chapters in [htmlReadingOrder] are
 * touched; every other lookup goes to [inner] unchanged.
 */
internal class HeadlessChapterContainer(
    private val inner: Container<Resource>,
    htmlReadingOrder: Collection<Url>
) : Container<Resource> by inner {

    private val chapters: Set<Url> = htmlReadingOrder.map { it.removeFragment() }.toSet()

    override fun get(url: Url): Resource? {
        val resource = inner[url] ?: return null
        if (url.removeFragment() !in chapters) return resource
        return HeadRepairingResource(resource)
    }
}

/**
 * Reads the start of the chapter first and passes it through untouched when a `<head>`
 * is there, which is nearly always; only a chapter without one is read whole and
 * rewritten. A long chapter is then never copied just to be checked.
 */
private class HeadRepairingResource(private val inner: Resource) : Resource by inner {

    private val lock = Mutex()
    private var chosen: Resource? = null

    private suspend fun target(): Resource = lock.withLock {
        chosen ?: run {
            val start = inner.read(0L until ChapterHead.PREFIX_BYTES).getOrElse { return@run inner }
            if (ChapterHead.hasHead(start)) {
                inner
            } else {
                inner.map { bytes -> Try.success(ChapterHead.ensure(bytes)) }
            }
        }.also { chosen = it }
    }

    override suspend fun length(): Try<Long, ReadError> = target().length()

    override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> = target().read(range)

    override fun close() {
        // The mapped resource closes the one it wraps.
        (chosen ?: inner).close()
    }
}

/** Pure, so the repair can be tested without Readium. */
internal object ChapterHead {

    /** Far more than any real chapter puts before its `<head>`. */
    const val PREFIX_BYTES = 64L * 1024

    private val head = Regex("<head[\\s>/]", RegexOption.IGNORE_CASE)
    private val htmlOpen = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE)

    /**
     * Returns [bytes] unchanged when the document has a `<head>`, otherwise with an
     * empty one after the opening `<html>` tag, or at the start when there is none.
     *
     * Read as Latin-1 so every byte maps to one character and back: the tags are ASCII,
     * so a UTF-8 chapter's text passes through untouched.
     */
    fun hasHead(bytes: ByteArray): Boolean = head.containsMatchIn(String(bytes, Charsets.ISO_8859_1))

    fun ensure(bytes: ByteArray): ByteArray {
        val text = String(bytes, Charsets.ISO_8859_1)
        if (head.containsMatchIn(text)) return bytes
        val insertAt = htmlOpen.find(text)?.range?.last?.plus(1) ?: 0
        val repaired = text.substring(0, insertAt) + EMPTY_HEAD + text.substring(insertAt)
        return repaired.toByteArray(Charsets.ISO_8859_1)
    }

    private const val EMPTY_HEAD = "<head></head>"
}
