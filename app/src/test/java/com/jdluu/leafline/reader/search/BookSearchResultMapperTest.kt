package com.jdluu.leafline.reader.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookSearchResultMapperTest {

    @Test
    fun `a short lead-in is kept as it is`() {
        assertEquals("the quick ", BookSearchResultMapper.leadIn("the quick "))
        assertEquals("", BookSearchResultMapper.leadIn(""))
    }

    @Test
    fun `a long lead-in keeps its last whole words next to the match`() {
        val before = "If you are not located in the United States, you will have to check the laws "

        assertEquals("…you will have to check the laws ", BookSearchResultMapper.leadIn(before))
    }

    @Test
    fun `a long lead-in without spaces is still shortened`() {
        val shortened = BookSearchResultMapper.leadIn("漢".repeat(200))

        assertTrue(shortened.startsWith("…"))
        assertTrue(shortened.length < 60)
    }
}
