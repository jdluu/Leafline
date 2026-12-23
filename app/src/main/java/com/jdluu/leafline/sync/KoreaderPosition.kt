package com.jdluu.leafline.sync

import org.json.JSONObject
import org.json.JSONTokener
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.IOException
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

/**
 * The position format KOReader understands. Its renderer turns each spine item into a
 * numbered DocFragment, and names a place inside it by the path of its element.
 *
 * KOReader answers a path it cannot find by going to the first page of the book, so a path
 * is only sent when the chapter as the book holds it has that element.
 */
object KoreaderPosition {

    /** Where the path of the first element on the page is kept in a saved locator. */
    const val LOCATION_KEY = "koreaderPath"

    private val path = Regex("(/[a-z][a-z0-9]*\\[[1-9][0-9]{0,6}])+")

    val PATH_SCRIPT = """
        (function() {
            if (document.readyState !== 'complete') return null;
            var blocks = /^(div|section|article|main|header|footer|aside|nav|blockquote|figure|ul|ol|li|dl|dt|dd|table|tbody|tr|td|p|pre|h[1-6])$/;
            var root = getComputedStyle(document.documentElement), style = getComputedStyle(document.body);
            var leftward = [root, style].some(function(s) { return s.direction === 'rtl' || s.writingMode === 'vertical-rl'; });
            function reached(box) {
                if (!box.width && !box.height) return false;
                return box.bottom > 1 && (leftward ? box.left < window.innerWidth - 1 : box.right > 1);
            }
            function boxOf(node) {
                if (node.nodeType === 1) return node.getBoundingClientRect();
                var range = document.createRange();
                range.selectNodeContents(node);
                return range.getBoundingClientRect();
            }
            var path = '', parent = document.body;
            while (parent) {
                var counts = {}, next = null, before = '';
                for (var node = parent.firstChild; node; node = node.nextSibling) {
                    var element = node.nodeType === 1;
                    if (element) counts[node.localName] = (counts[node.localName] || 0) + 1;
                    if (!element && !(node.nodeType === 3 && node.data.trim())) continue;
                    var block = element && blocks.test(node.localName);
                    var step = block ? '/' + node.localName + '[' + counts[node.localName] + ']' : '';
                    if (!reached(boxOf(node))) {
                        before = step || before;
                        continue;
                    }
                    if (block) next = node;
                    path += block ? step : before;
                    break;
                }
                parent = next;
            }
            return path || null;
        })();
    """.trimIndent()

    fun chapterStart(index: Int): String = "/body/DocFragment[${index + 1}].0"

    fun inChapter(index: Int, path: String): String = "/body/DocFragment[${index + 1}]/body[1]$path"

    fun pathFromScript(result: String?): String? =
        result?.let { runCatching { JSONTokener(it).nextValue() as? String }.getOrNull() }?.takeIf(path::matches)

    fun pathFromLocator(locatorJson: String): String? = runCatching {
        JSONObject(locatorJson).optJSONObject("locations")?.optString(LOCATION_KEY)
    }.getOrNull()?.takeIf(path::matches)

    /** Whether [chapter] parses as XML, the only markup both renderers read alike, and has [path]. */
    fun exists(path: String, chapter: ByteArray): Boolean {
        val steps = ("/html[1]/body[1]$path").removePrefix("/").split('/')
        var found = false
        val handler = object : DefaultHandler() {
            private var depth = 0
            private var matched = 0
            private val seen = IntArray(steps.size)

            override fun startElement(uri: String?, localName: String, qName: String?, attributes: Attributes?) {
                if (depth == matched && matched < steps.size && localName == steps[matched].substringBefore('[')) {
                    if ("$localName[${++seen[matched]}]" == steps[matched] && ++matched == steps.size) found = true
                }
                depth++
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                depth--
                if (matched > depth && !found) {
                    matched = depth
                    seen.fill(0, depth + 1)
                }
            }
        }
        return try {
            val reader = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().xmlReader
            reader.setEntityResolver { _, _ -> InputSource(StringReader("")) }
            reader.contentHandler = handler
            reader.parse(InputSource(chapter.inputStream()))
            found
        } catch (_: SAXException) {
            false
        } catch (_: IOException) {
            false
        }
    }
}
