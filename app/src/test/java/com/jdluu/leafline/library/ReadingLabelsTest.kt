package com.jdluu.leafline.library

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ReadingLabelsTest {

    private val resources: Resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun percentRead() {
        assertEquals("42% read", percentReadLabel(42, resources))
    }

    @Test
    fun readingDurations() {
        assertEquals("0 min", formatReadingDuration(0L, resources))
        assertEquals("< 1 min", formatReadingDuration(30_000L, resources))
        assertEquals("25 min", formatReadingDuration(25 * 60_000L, resources))
        assertEquals("2h", formatReadingDuration(120 * 60_000L, resources))
        assertEquals("1h 5m", formatReadingDuration(65 * 60_000L, resources))
    }

    @Test
    fun timeLeft() {
        assertEquals("< 1 min left", timeLeftLabel(0L, resources))
        assertEquals("~30 min left", timeLeftLabel(30L, resources))
        assertEquals("~8h left", timeLeftLabel(480L, resources))
        assertEquals("~1h 30m left", timeLeftLabel(90L, resources))
    }

    @Test
    fun countsUseTheirPluralForms() {
        assertEquals("1 book", resources.getQuantityString(com.jdluu.leafline.R.plurals.library_book_count, 1, 1))
        assertEquals("3 books", resources.getQuantityString(com.jdluu.leafline.R.plurals.library_book_count, 3, 3))
        assertEquals(
            "25 min • 1 session",
            resources.getQuantityString(com.jdluu.leafline.R.plurals.reading_insights_session_count, 1, "25 min", 1)
        )
    }

    @Test
    fun estimatesStandAloneWithoutRepeatingLeft() {
        assertEquals("< 1 min", estimatedDurationLabel(0L, resources))
        assertEquals("~30 min", estimatedDurationLabel(30L, resources))
        assertEquals("~2h", estimatedDurationLabel(120L, resources))
        assertEquals("~70h 30m", estimatedDurationLabel(70 * 60L + 30L, resources))
    }
}
