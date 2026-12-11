package com.jdluu.leafline

/**
 * Spots JSON nested deeper than anything Leafline writes. `org.json` parses each level
 * with another call, so a file of a few hundred kilobytes of brackets overflows the
 * stack, and a StackOverflowError is not an exception any caller catches.
 */
internal object JsonNesting {

    /** Leafline's own JSON nests a handful of levels; this leaves room for any of it. */
    const val MAX_DEPTH = 64

    fun tooDeep(json: String, maxDepth: Int = MAX_DEPTH): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (char in json) {
            when {
                escaped -> escaped = false
                inString && char == '\\' -> escaped = true
                char == '"' -> inString = !inString
                inString -> Unit
                char == '{' || char == '[' -> if (++depth > maxDepth) return true
                char == '}' || char == ']' -> depth--
            }
        }
        return false
    }
}
