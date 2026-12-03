package com.jdluu.leafline

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

object FileHashUtil {
    private const val SHA256_ALGORITHM = "SHA-256"
    private const val MD5_ALGORITHM = "MD5"

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance(SHA256_ALGORITHM)
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var bytesRead = input.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = input.read(buffer)
            }
        }
        val hashBytes = digest.digest()
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * KOReader's `util.partialMD5`, the document key for progress sync: the MD5 of up to
     * twelve 1024-byte samples, at offsets 0, 1024, 4096, 16384 and so on up to 1 GB.
     *
     * KOReader writes the first offset as `lshift(1024, -2)`. LuaJIT uses only the low
     * five bits of a shift, so that is a shift by 30, which overflows 32 bits to 0.
     *
     * Reference: https://github.com/koreader/koreader/blob/master/frontend/util.lua
     */
    fun koreaderHash(file: File): String {
        val digest = MessageDigest.getInstance(MD5_ALGORITHM)
        val buffer = ByteArray(KOREADER_SAMPLE_SIZE)
        RandomAccessFile(file, "r").use { raf ->
            for (i in -1..10) {
                val offset = if (i == -1) 0L else KOREADER_SAMPLE_SIZE.toLong() shl (2 * i)
                if (offset >= raf.length()) break
                raf.seek(offset)
                val length = minOf(buffer.size.toLong(), raf.length() - offset).toInt()
                raf.readFully(buffer, 0, length)
                digest.update(buffer, 0, length)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val KOREADER_SAMPLE_SIZE = 1024
}
