package com.jdluu.leafline.reader.session

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinishOfferTest {

    @Test
    fun `a long book offers just before its end`() = runTest {
        assertFalse(isDue(0.97, inLastChapter = false, nothingLeft = false))
        assertTrue(isDue(0.98, inLastChapter = false, nothingLeft = false))
    }

    @Test
    fun `a short last chapter offers on its last page and not before`() = runTest {
        assertFalse(isDue(0.5, inLastChapter = true, nothingLeft = false))
        assertTrue(isDue(0.5, inLastChapter = true, nothingLeft = true))
    }

    @Test
    fun `the last page of an earlier chapter offers nothing`() = runTest {
        assertFalse(isDue(0.5, inLastChapter = false, nothingLeft = true))
    }

    @Test
    fun `a book of one position is not finished on opening`() = runTest {
        assertFalse(isDue(0.0, inLastChapter = true, nothingLeft = true, positionCount = 1))
    }

    @Test
    fun `an unknown place offers nothing`() = runTest {
        assertFalse(isDue(null, inLastChapter = false, nothingLeft = false))
    }

    private suspend fun isDue(
        totalProgression: Double?,
        inLastChapter: Boolean,
        nothingLeft: Boolean,
        positionCount: Int = 16
    ) = FinishOffer.isDue(totalProgression, inLastChapter, positionCount) { nothingLeft }
}
