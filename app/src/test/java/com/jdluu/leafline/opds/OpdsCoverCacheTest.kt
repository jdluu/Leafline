package com.jdluu.leafline.opds

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OpdsCoverCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun cover(name: String, bytes: Int, lastUsed: Long): File =
        File(tempFolder.root, "${OpdsCoverLoader.CACHE_PREFIX}$name.jpg").apply {
            writeBytes(ByteArray(bytes))
            setLastModified(lastUsed)
        }

    @Test
    fun `the covers looked at longest ago go first`() {
        cover("old", 400, 1_000_000L)
        cover("middle", 400, 2_000_000L)
        cover("new", 400, 3_000_000L)

        OpdsCoverLoader.trimCache(tempFolder.root, maxBytes = 900)

        assertEquals(setOf("middle", "new"), remaining())
    }

    @Test
    fun `the cover just saved stays even when it is the oldest`() {
        val saved = cover("saved", 600, 1_000_000L)
        cover("other", 600, 2_000_000L)

        OpdsCoverLoader.trimCache(tempFolder.root, keep = saved, maxBytes = 700)

        assertEquals(setOf("saved"), remaining())
    }

    @Test
    fun `other files in the cache are left alone`() {
        val other = File(tempFolder.root, "library-cover.jpg").apply { writeBytes(ByteArray(5000)) }
        cover("one", 400, 1_000_000L)

        OpdsCoverLoader.trimCache(tempFolder.root, maxBytes = 100)

        assertTrue(other.exists())
        assertEquals(emptySet<String>(), remaining())
    }

    private fun remaining(): Set<String> =
        tempFolder.root.listFiles()!!
            .filter { it.name.startsWith(OpdsCoverLoader.CACHE_PREFIX) }
            .map { it.name.removePrefix(OpdsCoverLoader.CACHE_PREFIX).removeSuffix(".jpg") }
            .toSet()
}
