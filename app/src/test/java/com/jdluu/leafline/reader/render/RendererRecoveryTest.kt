package com.jdluu.leafline.reader.render

import org.junit.Assert.assertEquals
import org.junit.Test

class RendererRecoveryTest {

    @Test
    fun `a first lost renderer reopens the reader`() {
        assertEquals(RendererRecovery.Reopen, rendererRecovery(crashed = true, nowMillis = 100_000, lastReopenMillis = null))
    }

    @Test
    fun `a renderer that crashes again soon after reopening closes the reader`() {
        assertEquals(RendererRecovery.Close, rendererRecovery(crashed = true, nowMillis = 110_000, lastReopenMillis = 100_000))
    }

    @Test
    fun `a renderer that crashes long after the last reopen reopens again`() {
        assertEquals(RendererRecovery.Reopen, rendererRecovery(crashed = true, nowMillis = 200_000, lastReopenMillis = 100_000))
    }

    @Test
    fun `a renderer Android reclaimed always reopens, however recently`() {
        assertEquals(RendererRecovery.Reopen, rendererRecovery(crashed = false, nowMillis = 101_000, lastReopenMillis = 100_000))
    }
}
