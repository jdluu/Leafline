package com.jdluu.leafline.sync

import com.jdluu.leafline.hardcover.HardcoverConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundSyncTest {

    @Test
    fun `nothing configured or everything off needs no job`() {
        assertFalse(isBackgroundSyncNeeded(null, null))
        assertFalse(isBackgroundSyncNeeded(koreader(false), hardcover(false)))
    }

    @Test
    fun `turning KOReader off keeps the job for Hardcover`() {
        assertTrue(isBackgroundSyncNeeded(koreader(false), hardcover(true)))
        assertTrue(isBackgroundSyncNeeded(null, hardcover(true)))
    }

    @Test
    fun `turning Hardcover off keeps the job for KOReader`() {
        assertTrue(isBackgroundSyncNeeded(koreader(true), hardcover(false)))
        assertTrue(isBackgroundSyncNeeded(koreader(true), null))
    }

    private fun koreader(enabled: Boolean) =
        KoreaderSyncConfig("https://sync.example", "reader", "secret", enabled)

    private fun hardcover(enabled: Boolean) = HardcoverConfig(token = "t", enabled = enabled)
}
