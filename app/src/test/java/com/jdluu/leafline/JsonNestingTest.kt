package com.jdluu.leafline

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonNestingTest {

    @Test
    fun `ordinary nesting passes`() {
        assertFalse(JsonNesting.tooDeep("""{"books":[{"tags":["a"],"text":{"before":"x"}}]}"""))
    }

    @Test
    fun `nesting past the limit is caught`() {
        assertTrue(JsonNesting.tooDeep("[".repeat(65) + "]".repeat(65)))
        assertFalse(JsonNesting.tooDeep("[".repeat(64) + "]".repeat(64)))
    }

    @Test
    fun `brackets inside strings do not count`() {
        val quoted = "\"" + "[".repeat(500) + "\\\"{" + "\""
        assertFalse(JsonNesting.tooDeep("""{"note":$quoted}"""))
    }
}
