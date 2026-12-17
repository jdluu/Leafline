package com.jdluu.leafline.reader.footnotes

import java.util.regex.Pattern

object FootnoteDetector {

    private val FOOTNOTE_FRAGMENT_PATTERNS = listOf(
        Pattern.compile("""^fn[-_0-9].*""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""^footnote[-_0-9]?.*""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""^note[-_0-9]?.*""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""^endnote[-_0-9]?.*""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""^n[0-9]+$""", Pattern.CASE_INSENSITIVE),
        Pattern.compile(""".*[-_](?:fn|footnote|note|endnote)[-_0-9]?.*""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""^noteref[-_0-9]?.*""", Pattern.CASE_INSENSITIVE),
        Pattern.compile("""^ref[-_0-9].*""", Pattern.CASE_INSENSITIVE)
    )

    fun isLikelyFootnoteTarget(fragment: String?): Boolean {
        if (fragment.isNullOrBlank()) return false
        val clean = fragment.removePrefix("#").trim()
        if (isBacklinkTarget(clean)) return false
        return FOOTNOTE_FRAGMENT_PATTERNS.any { it.matcher(clean).matches() }
    }

    fun isBacklinkTarget(fragment: String?): Boolean {
        if (fragment.isNullOrBlank()) return false
        val clean = fragment.removePrefix("#").trim().lowercase()
        return clean.startsWith("fnref") ||
            clean.startsWith("back") ||
            clean.contains("refback") ||
            clean.endsWith("-back")
    }

    fun isLikelyFootnoteLink(
        urlPath: String?,
        fragment: String?,
        rels: Set<String> = emptySet()
    ): Boolean {
        if (rels.any { it.equals("footnote", ignoreCase = true) }) return true
        if (rels.any { it.equals("backlink", ignoreCase = true) }) return false
        if (fragment.isNullOrBlank()) return false
        if (isBacklinkTarget(fragment)) return false
        if (isLikelyFootnoteTarget(fragment)) return true

        val lowerPath = urlPath?.lowercase().orEmpty()
        if (lowerPath.contains("footnote") || lowerPath.contains("endnote") || lowerPath.contains("notes.")) {
            return true
        }

        return false
    }
}
