package com.jdluu.leafline.reader.navigation

import org.readium.r2.shared.publication.Link

fun tocLinkKey(link: Link, index: Int = -1): String {
    val href = link.href.toString()
    val title = link.title ?: ""
    return if (href.isNotEmpty() || title.isNotEmpty()) "$href::$title" else "index_$index"
}

fun uniqueTocItemKeys(links: List<Link>): List<String> {
    val seen = HashMap<String, Int>()
    return links.mapIndexed { index, link ->
        val key = tocLinkKey(link, index)
        val count = (seen[key] ?: 0) + 1
        seen[key] = count
        if (count == 1) key else "$key\u0000$count"
    }
}

fun filterVisibleTocLinks(
    allLinks: List<Pair<Link, Int>>,
    collapsedKeys: Set<String>
): List<Pair<Link, Int>> {
    val visible = mutableListOf<Pair<Link, Int>>()
    var hidingDepth = -1
    for (item in allLinks) {
        val (link, depth) = item
        if (hidingDepth != -1) {
            if (depth > hidingDepth) {
                continue
            } else {
                hidingDepth = -1
            }
        }
        visible.add(item)
        val key = tocLinkKey(link)
        if (link.children.isNotEmpty() && collapsedKeys.contains(key)) {
            hidingDepth = depth
        }
    }
    return visible
}

fun findAncestorKeysForIndex(
    allLinks: List<Pair<Link, Int>>,
    targetIndex: Int
): Set<String> {
    if (targetIndex !in allLinks.indices) return emptySet()
    val ancestors = mutableSetOf<String>()
    var currentDepth = allLinks[targetIndex].second
    for (i in targetIndex - 1 downTo 0) {
        val (link, depth) = allLinks[i]
        if (depth < currentDepth) {
            ancestors.add(tocLinkKey(link))
            currentDepth = depth
            if (depth == 0) break
        }
    }
    return ancestors
}
