package com.jdluu.leafline.hardcover

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HardcoverTrackingStorageTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var prefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        prefs = context.getSharedPreferences("leafline_hardcover_tracking", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    @Test
    fun `a book answer round-trips and is scoped to its own book`() {
        val storage = HardcoverTrackingStorage(prefs)
        storage.setPreference("urn:isbn:9780141439471", HardcoverBookPreference.IGNORE)

        assertEquals(
            HardcoverBookPreference.IGNORE,
            HardcoverTrackingStorage(prefs).preferenceFor("urn:isbn:9780141439471")
        )
        assertNull(storage.preferenceFor("urn:isbn:9780439420891"))
    }

    @Test
    fun `a missing edition is kept apart from the book's answer`() {
        val storage = HardcoverTrackingStorage(prefs)
        storage.setPreference("a", HardcoverBookPreference.TRACK)
        storage.setEditionMissing("a", true)

        assertTrue(HardcoverTrackingStorage(prefs).isEditionMissing("a"))
        assertFalse(storage.isEditionMissing("b"))
        assertEquals(HardcoverBookPreference.TRACK, storage.preferenceFor("a"))

        storage.setEditionMissing("a", false)
        assertFalse(HardcoverTrackingStorage(prefs).isEditionMissing("a"))
    }

    @Test
    fun `only a stored Off mode from an earlier version reads as off`() {
        assertFalse(HardcoverTrackingStorage(prefs).legacyModeWasOff())
        listOf("ALL_BOOKS", "ASK_EACH_BOOK", "NOT_A_MODE").forEach { mode ->
            prefs.edit().putString("mode", mode).commit()
            assertFalse(mode, HardcoverTrackingStorage(prefs).legacyModeWasOff())
        }

        prefs.edit().putString("mode", "OFF").commit()
        assertTrue(HardcoverTrackingStorage(prefs).legacyModeWasOff())
    }

    @Test
    fun `clearing the old mode keeps every book answer`() {
        val storage = HardcoverTrackingStorage(prefs)
        prefs.edit().putString("mode", "ASK_EACH_BOOK").commit()
        storage.setPreference("a", HardcoverBookPreference.IGNORE)

        storage.clearLegacyMode()

        assertFalse(prefs.contains("mode"))
        assertEquals(HardcoverBookPreference.IGNORE, storage.preferenceFor("a"))
    }
}
