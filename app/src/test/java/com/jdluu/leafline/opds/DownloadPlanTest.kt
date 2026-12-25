package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPlanTest {

    private val gigabyte = 1024L * 1024 * 1024

    private fun plan(count: Int, bytesEach: Long? = 1_000_000, free: Long = 10 * gigabyte, metered: Boolean = false, wifiOnly: Boolean = false) =
        DownloadPlan.of(
            (1..count).map { OpdsBook(id = "$it", title = "$it", sizeBytes = bytesEach) },
            freeBytes = free,
            onMeteredNetwork = metered,
            wifiOnly = wifiOnly
        )

    @Test
    fun `a handful of books on wifi needs no question`() {
        assertFalse(plan(5).needsConfirmation)
    }

    @Test
    fun `a big batch, a big download, or mobile data asks first`() {
        assertTrue(plan(DownloadPlan.CONFIRM_FROM).needsConfirmation)
        assertTrue(plan(3, bytesEach = gigabyte / 4).needsConfirmation)
        assertTrue(plan(2, metered = true).needsConfirmation)
        assertFalse("They wait for wifi anyway", plan(2, metered = true, wifiOnly = true).needsConfirmation)
    }

    @Test
    fun `books that don't fit always ask`() {
        val plan = plan(2, bytesEach = 100_000_000, free = 100_000_000)
        assertFalse(plan.fits)
        assertTrue(plan.needsConfirmation)
    }

    @Test
    fun `books without a size are counted apart`() {
        val plan = plan(4, bytesEach = null)
        assertEquals(0, plan.knownBytes)
        assertEquals(4, plan.unsizedCount)
        assertTrue(plan.fits)
    }
}
