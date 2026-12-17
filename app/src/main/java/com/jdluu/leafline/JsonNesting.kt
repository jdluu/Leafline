package com.jdluu.leafline

internal object JsonNesting {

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
