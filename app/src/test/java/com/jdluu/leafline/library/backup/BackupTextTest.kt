package com.jdluu.leafline.library.backup

import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class BackupTextTest {

    @Test
    fun `a backup with leading whitespace and a byte order mark reads as text`() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "\n  {\"version\":1}".toByteArray()
        assertEquals("\n  {\"version\":1}", LibraryBackupSerializer.readBackupText(ByteArrayInputStream(bytes)))
    }

    @Test
    fun `a file that does not start like JSON is rejected from its first bytes`() {
        var served = 0
        val endlessZip = object : InputStream() {
            override fun read(): Int = if (served++ == 0) 'P'.code else 0
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                b.fill('K'.code.toByte(), off, off + len)
                if (served++ == 0) b[off] = 'P'.code.toByte()
                return len
            }
        }
        expectNotABackup { LibraryBackupSerializer.readBackupText(endlessZip) }
        assertEquals("only the first chunk is read", 1, served)
    }

    @Test
    fun `a file larger than any backup is rejected without reading it all`() {
        val huge = object : InputStream() {
            var given = 0
            override fun read(): Int = '{'.code
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                b.fill(' '.code.toByte(), off, off + len)
                if (given == 0) b[off] = '{'.code.toByte()
                given += len
                return len
            }
        }
        expectNotABackup { LibraryBackupSerializer.readBackupText(huge, maxBytes = 64 * 1024) }
    }

    private fun expectNotABackup(block: () -> Unit) {
        try {
            block()
            fail("expected NotABackupException")
        } catch (expected: NotABackupException) {
        }
    }
}
