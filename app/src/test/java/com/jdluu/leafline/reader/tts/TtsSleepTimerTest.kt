package com.jdluu.leafline.reader.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsSleepTimerTest {

    @Test
    fun `default sleep state is inactive`() {
        val state = TtsSleepState()
        assertEquals(TtsSleepOption.OFF, state.option)
        assertNull(state.remainingSeconds)
        assertNull(state.targetChapterHref)
        assertFalse(state.isActive)
    }

    @Test
    fun `options include 5 and 10 minutes presets`() {
        assertEquals(5, TtsSleepOption.MINUTES_5.minutes)
        assertTrue(TtsSleepOption.MINUTES_5.isTimed)

        assertEquals(10, TtsSleepOption.MINUTES_10.minutes)
        assertTrue(TtsSleepOption.MINUTES_10.isTimed)
    }

    @Test
    fun `end of chapter option is active but not timed`() {
        val state = TtsSleepState(option = TtsSleepOption.END_OF_CHAPTER)
        assertTrue(state.isActive)
        assertFalse(state.option.isTimed)
    }

    @Test
    fun `countdown formatting`() {
        assertEquals("15:00", formatSleepCountdown(900))
        assertEquals("14:59", formatSleepCountdown(899))
        assertEquals("00:45", formatSleepCountdown(45))
        assertEquals("1:00:00", formatSleepCountdown(3600))
        assertEquals("1:01:05", formatSleepCountdown(3665))
    }

    @Test
    fun `normalize chapter href strips anchors and queries`() {
        assertNull(normalizeChapterHref(null))
        assertEquals("chapter1.xhtml", normalizeChapterHref("chapter1.xhtml"))
        assertEquals("chapter1.xhtml", normalizeChapterHref("/chapter1.xhtml"))
        assertEquals("text/chapter1.xhtml", normalizeChapterHref("text/chapter1.xhtml#section-2"))
        assertEquals("text/chapter1.xhtml", normalizeChapterHref("/text/chapter1.xhtml?query=param#hash"))
    }
}
