package com.jdluu.leafline.library

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor

/**
 * A book description as plain paragraphs. EPUBs and catalogs often write descriptions
 * as HTML (`<p>`, `<br>`, `<b>`, entities), which reads as raw markup in a text view.
 * Paragraphs and line breaks are kept; every tag and entity is turned into text.
 */
object PlainDescription {

    private val PARAGRAPHS = setOf(
        "p", "div", "ul", "ol", "blockquote", "h1", "h2", "h3", "h4", "h5", "h6", "tr", "section", "article"
    )
    private val SPACES = Regex("[ \\t\\u00A0]+")
    private val BLANK_LINES = Regex("\\n{3,}")

    fun of(raw: String?): String? {
        val text = raw?.trim()?.ifEmpty { null } ?: return null
        if ('<' !in text && '&' !in text) return text
        val out = StringBuilder()
        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                when {
                    node is TextNode -> out.append(node.wholeText.replace('\n', ' '))
                    node is Element && node.normalName() == "br" -> out.append('\n')
                    node is Element && node.normalName() == "li" -> out.append("\n• ")
                }
            }

            override fun tail(node: Node, depth: Int) {
                if (node is Element && node.normalName() in PARAGRAPHS) out.append("\n\n")
            }
        }, Jsoup.parseBodyFragment(text).body())
        return out.toString()
            .lines()
            .joinToString("\n") { it.replace(SPACES, " ").trim() }
            .replace(BLANK_LINES, "\n\n")
            .trim()
            .ifEmpty { null }
    }
}
