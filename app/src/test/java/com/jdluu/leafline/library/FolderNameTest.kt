package com.jdluu.leafline.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderNameTest {

    @Test
    fun `the last folder in the path names it`() {
        assertEquals("Fiction", folderNameFromTreeDocumentId("primary:Books/Fiction"))
        assertEquals("Download", folderNameFromTreeDocumentId("primary:Download"))
        assertEquals("Books", folderNameFromTreeDocumentId("1234-ABCD:Books/"))
    }

    @Test
    fun `a storage root has no folder name`() {
        assertNull(folderNameFromTreeDocumentId("primary:"))
    }

    @Test
    fun `an id without a volume prefix still yields its last segment`() {
        assertEquals("Books", folderNameFromTreeDocumentId("Books"))
    }
}
