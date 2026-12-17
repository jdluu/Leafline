package com.jdluu.leafline.reader.footnotes

import java.util.regex.Pattern

object FootnoteExtractor {

    private val BLOCK_OPEN_PATTERN = Pattern.compile(
        """<(p|div|li|aside|dd|section)\b[^>]*>""",
        Pattern.CASE_INSENSITIVE
    )

    private val HEADING_PATTERN = Pattern.compile(
        """<h[1-6]\b[^>]*>(.{0,1000}?)</h[1-6]>""",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE
    )

    private val LEADING_SUP_PATTERN = Pattern.compile(
        """^\s*<sup\b[^>]*>(.*?)</sup>""",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE
    )

    private val NUMBER_PATTERN = Pattern.compile("""(\d+)""")

    private val BACKLINK_PATTERNS = listOf(
        Pattern.compile(
            """<a\b[^>]*>(?:\s*(?:↩|↵|&#8617;|&#x21a9;|\^|\[back\]|return to text|back)\s*)</a>""",
            Pattern.CASE_INSENSITIVE
        ),
        Pattern.compile(
            """<a\b[^>]*href=["\x27]#[^"\x27]*(?:ref|back)[^"\x27]*["\x27][^>]*>.{0,500}?</a>""",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        )
    )

    fun extractFootnote(
        html: String,
        fragment: String,
        targetLocatorJson: String? = null
    ): FootnoteContent? {
        val cleanId = fragment.removePrefix("#").trim()
        if (cleanId.isBlank() || html.isBlank()) return null

        val rawInnerHtml = findElementInnerHtml(html, cleanId) ?: return null
        val title = extractTitle(rawInnerHtml, cleanId)
        val text = cleanFootnoteText(rawInnerHtml)

        if (text.isBlank()) return null
        return FootnoteContent(
            id = cleanId,
            title = title,
            text = text,
            targetLocatorJson = targetLocatorJson
        )
    }

    private fun findElementInnerHtml(html: String, targetId: String): String? {
        val exactPattern = Pattern.compile(
            """<([a-zA-Z0-9]+)\b([^>]*\b(?:id|name)=["\x27]${Pattern.quote(targetId)}["\x27][^>]*)>""",
            Pattern.DOTALL
        )
        var matcher = exactPattern.matcher(html)
        if (!matcher.find()) {
            val ciPattern = Pattern.compile(
                """<([a-zA-Z0-9]+)\b([^>]*\b(?:id|name)=["\x27]${Pattern.quote(targetId)}["\x27][^>]*)>""",
                Pattern.DOTALL or Pattern.CASE_INSENSITIVE
            )
            matcher = ciPattern.matcher(html)
            if (!matcher.find()) return null
        }

        val tagName = matcher.group(1)?.lowercase() ?: return null
        val attrs = matcher.group(2) ?: ""
        val startTagEnd = matcher.end()

        val isSelfClosing = attrs.trim().endsWith("/")
        var innerHtml: String? = null

        if (!isSelfClosing) {
            innerHtml = extractBalancedInnerHtml(html, tagName, startTagEnd)
        }

        if ((innerHtml == null || innerHtml.isBlank()) && (tagName == "a" || isSelfClosing)) {
            innerHtml = adjacentBlockInnerHtml(html, startTagEnd)
        }

        return innerHtml
    }

    private fun adjacentBlockInnerHtml(html: String, from: Int): String? {
        val opening = BLOCK_OPEN_PATTERN.matcher(html)
        var searchFrom = from
        while (opening.find(searchFrom) && opening.start() - from < 200) {
            val close = Pattern.compile("</${opening.group(1)}>", Pattern.CASE_INSENSITIVE).matcher(html)
            if (close.find(opening.end())) return html.substring(opening.end(), close.start())
            searchFrom = opening.end()
        }
        return null
    }

    private fun extractBalancedInnerHtml(html: String, tagName: String, innerStart: Int): String {
        var depth = 1
        var pos = innerStart
        val tagPattern = Pattern.compile("""<(/?)(${Pattern.quote(tagName)})\b([^>]*)>""", Pattern.CASE_INSENSITIVE)

        while (pos < html.length) {
            val matcher = tagPattern.matcher(html)
            if (!matcher.find(pos)) {
                return html.substring(innerStart)
            }
            val isClosing = matcher.group(1)?.isNotEmpty() == true
            val attrs = matcher.group(3) ?: ""
            val isSelfClosing = attrs.trim().endsWith("/")

            if (isClosing) {
                depth--
                if (depth == 0) {
                    return html.substring(innerStart, matcher.start())
                }
            } else if (!isSelfClosing) {
                depth++
            }
            pos = matcher.end()
        }
        return html.substring(innerStart)
    }

    private fun extractTitle(innerHtml: String, fragment: String): String {
        val headingMatcher = HEADING_PATTERN.matcher(innerHtml)
        if (headingMatcher.find()) {
            val headingText = stripTags(headingMatcher.group(1).orEmpty()).trim()
            if (headingText.isNotBlank()) return headingText
        }

        val supMatcher = LEADING_SUP_PATTERN.matcher(innerHtml)
        if (supMatcher.find()) {
            val supText = stripTags(supMatcher.group(1).orEmpty()).trim()
            if (supText.isNotBlank()) return "Note $supText"
        }

        val numMatcher = NUMBER_PATTERN.matcher(fragment)
        if (numMatcher.find()) {
            return "Note ${numMatcher.group(1)}"
        }

        return "Footnote"
    }

    private fun cleanFootnoteText(innerHtml: String): String {
        var cleaned = innerHtml

        for (pattern in BACKLINK_PATTERNS) {
            cleaned = pattern.matcher(cleaned).replaceAll("")
        }

        cleaned = cleaned.replace(Regex("""<(?:br|p|div|li|aside|section)[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        cleaned = cleaned.replace(Regex("""</(?:p|div|li|aside|section)>""", RegexOption.IGNORE_CASE), "\n")

        cleaned = stripTags(cleaned)

        cleaned = decodeHtmlEntities(cleaned)

        val lines = cleaned.split("\n")
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotEmpty() }

        return lines.joinToString("\n\n")
    }

    private fun stripTags(input: String): String {
        return input.replace(Regex("""<[^>]+>"""), "")
    }

    private fun decodeHtmlEntities(input: String): String {
        var s = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")

        s = Regex("""&#(\d+);""").replace(s) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) {
                code.toChar().toString()
            } else {
                match.value
            }
        }

        s = Regex("""&#x([0-9a-fA-F]+);""").replace(s) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0xFFFF) {
                code.toChar().toString()
            } else {
                match.value
            }
        }

        return s
    }
}
