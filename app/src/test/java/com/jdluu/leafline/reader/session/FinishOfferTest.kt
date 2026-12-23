package com.jdluu.leafline.reader.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinishOfferTest {

    @Test
    fun `a long book offers just before its end`() {
        assertFalse(FinishOffer.isDue(0.97, 485, 500))
        assertTrue(FinishOffer.isDue(0.98, 490, 500))
    }

    @Test
    fun `a short book offers on its last position`() {
        assertFalse(FinishOffer.isDue(0.875, 15, 16))
        assertTrue(FinishOffer.isDue(0.9375, 16, 16))
    }

    @Test
    fun `a book of one position is not finished on opening`() {
        assertFalse(FinishOffer.isDue(0.0, 1, 1))
    }

    @Test
    fun `an unknown place offers nothing`() {
        assertFalse(FinishOffer.isDue(null, null, 0))
    }
}
