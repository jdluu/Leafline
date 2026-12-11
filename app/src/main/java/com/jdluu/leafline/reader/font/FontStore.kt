package com.jdluu.leafline.reader.font

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Manages user-imported custom fonts in internal storage.
 */
class FontStore(private val context: Context) {

    /** Where imported fonts live; the reader serves them to pages from here. */
    val fontsDir: File
        get() = File(context.filesDir, "fonts").apply { if (!exists()) mkdirs() }

    private val metadataFile: File
        get() = File(fontsDir, "fonts_metadata.json")

    /**
     * Lists all custom fonts currently imported and available.
     */
    fun getCustomFonts(): List<CustomFont> {
        val metadata = loadMetadata()
        val files = fontsDir.listFiles { file ->
            file.isFile && (file.name.endsWith(".ttf", ignoreCase = true) || file.name.endsWith(".otf", ignoreCase = true))
        } ?: return emptyList()

        return files.mapNotNull { file ->
            val name = metadata[file.name]?.let(FontParser::plainFamilyName)
                ?: FontParser.extractFontName(file)
                ?: file.nameWithoutExtension
            CustomFont(name = name, fileName = file.name, file = file)
        }.sortedBy { it.name.lowercase() }
    }

    /**
     * Finds a custom font by its family name.
     */
    fun findByName(name: String): CustomFont? {
        return getCustomFonts().firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

    /**
     * Imports a font file from a content URI. Fails, keeping nothing, when the file is not a
     * TrueType or OpenType font. Reads and writes files, so call it off the main thread.
     */
    fun importFont(uri: Uri, originalFileName: String?): Result<CustomFont> = runCatching {
        val extension = when {
            originalFileName?.endsWith(".otf", ignoreCase = true) == true -> ".otf"
            else -> ".ttf"
        }

        val baseName = originalFileName?.substringBeforeLast(".")
            ?.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            ?.takeIf { it.isNotBlank() } ?: "custom_font"

        var targetFile = File(fontsDir, "$baseName$extension")
        var counter = 1
        while (targetFile.exists()) {
            targetFile = File(fontsDir, "${baseName}_$counter$extension")
            counter++
        }

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                // The picker offers any document, so a video or an archive is turned away by
                // its first bytes instead of being copied whole, and nothing past any real
                // font's size is copied at all.
                val header = readUpTo(input, 4)
                if (!FontParser.startsLikeFont(header)) throw IllegalArgumentException("Not a TrueType or OpenType font")
                FileOutputStream(targetFile).use { output ->
                    output.write(header)
                    val buffer = ByteArray(64 * 1024)
                    var total = header.size.toLong()
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_FONT_BYTES) throw IllegalArgumentException("Larger than any font")
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Could not open input stream from URI: $uri")
        } catch (e: Exception) {
            // A copy cut short still ends in .ttf, so it would be listed as a font.
            targetFile.delete()
            throw e
        }
        // The picker also offers other documents; an EPUB or a zip renamed .ttf is no font.
        if (!FontParser.isFont(targetFile)) {
            targetFile.delete()
            throw IllegalArgumentException("Not a TrueType or OpenType font")
        }

        val parsedName = FontParser.extractFontName(targetFile)
        val finalName = parsedName ?: baseName.replace("_", " ").trim()

        val metadata = loadMetadata().toMutableMap()
        metadata[targetFile.name] = finalName
        saveMetadata(metadata)

        CustomFont(name = finalName, fileName = targetFile.name, file = targetFile)
    }

    /**
     * Deletes a custom font.
     */
    fun deleteFont(font: CustomFont): Boolean {
        val deleted = font.file.delete()
        if (deleted) {
            val metadata = loadMetadata().toMutableMap()
            metadata.remove(font.fileName)
            saveMetadata(metadata)
        }
        return deleted
    }

    private fun loadMetadata(): Map<String, String> {
        if (!metadataFile.exists()) return emptyMap()
        return try {
            val json = JSONObject(metadataFile.readText())
            val map = mutableMapOf<String, String>()
            json.keys().forEach { key ->
                map[key] = json.getString(key)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveMetadata(map: Map<String, String>) {
        try {
            val json = JSONObject()
            map.forEach { (k, v) -> json.put(k, v) }
            metadataFile.writeText(json.toString())
        } catch (_: Exception) {
            // Ignore write failures
        }
    }

    private fun readUpTo(input: java.io.InputStream, count: Int): ByteArray {
        val bytes = ByteArray(count)
        var filled = 0
        while (filled < count) {
            val read = input.read(bytes, filled, count - filled)
            if (read < 0) break
            filled += read
        }
        return bytes.copyOf(filled)
    }

    companion object {
        /** CJK families, the largest fonts, are a few tens of megabytes. */
        const val MAX_FONT_BYTES = 64L * 1024 * 1024
    }
}
