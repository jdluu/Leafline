package com.jdluu.leafline

import java.io.FileNotFoundException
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

    @Test
    fun `a revoked folder or file grant asks the reader to choose it again`() {
        val expected = "Leafline no longer has access to that file or folder. Choose it again."
        assertEquals(expected, knownStorageFailure(SecurityException("Permission Denial: opening provider")))
        assertEquals(expected, knownStorageFailure(FileNotFoundException("/storage/x.json: open failed: EACCES (Permission denied)")))
    }

    @Test
    fun `a file that moved or was deleted says so`() {
        assertEquals(
            "That file or folder is no longer there. Choose it again.",
            knownStorageFailure(FileNotFoundException("open failed: ENOENT (No such file or directory)"))
        )
    }

    @Test
    fun `a read-only location asks for another`() {
        assertEquals(
            "That location can't be written to. Choose another one.",
            knownStorageFailure(IOException("open failed: EROFS (Read-only file system)"))
        )
    }

    @Test
    fun `a full phone wins over the missing file that wraps it`() {
        assertEquals(full, knownStorageFailure(FileNotFoundException("copy").apply { initCause(IOException("ENOSPC")) }))
    }
}
