package com.jdluu.leafline

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorageFailureTest {

    private val full = "Your phone is out of storage. Free up some space and try again."

    @Test
    fun `a full disk is named in plain words`() {
        assertEquals(full, knownStorageFailure(IOException("write failed: ENOSPC (No space left on device)")))
    }

    @Test
    fun `a full disk is found behind a wrapping exception`() {
        val wrapped = IllegalStateException("copy failed", IOException("No space left on device"))
        assertEquals(full, knownStorageFailure(wrapped))
    }

    @Test
    fun `other errors are left to the caller`() {
        assertNull(knownStorageFailure(IOException("Broken pipe")))
    }
}
