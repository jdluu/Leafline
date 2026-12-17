package com.jdluu.leafline.export

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.jdluu.leafline.library.data.Annotation
import com.jdluu.leafline.library.data.LocatorIdentity
import com.jdluu.leafline.sync.ReadingProgressMath
import com.jdluu.leafline.theme.HIGHLIGHT_TINTS
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object NotesExportFormatter {

    data class ParsedHighlight(
        val id: Long,
        val excerpt: String,
        val note: String?,
        val colorHex: String,
        val colorLabel: String,
        val chapterTitle: String?,
        val progressFraction: Double?,
        val createdAtEpochMillis: Long
    )

    private val isoDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private val humanDateFormat = SimpleDateFormat("MMM d, yyyy", Locale.US)
    private val frontmatterDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val readwiseDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun parseHighlight(annotation: Annotation): ParsedHighlight {
        var excerpt = ""
        var chapterTitle: String? = null
        var progressFraction: Double? = null

        try {
            val element = com.google.gson.JsonParser.parseString(annotation.locatorJson)
            if (element.isJsonObject) {
                val root = element.asJsonObject
                if (root.has("text") && root.get("text").isJsonObject) {
                    val textObj = root.getAsJsonObject("text")
                    val exact = if (textObj.has("exact") && !textObj.get("exact").isJsonNull) textObj.get("exact").asString.takeIf { it.isNotBlank() } else null
                    val highlight = if (textObj.has("highlight") && !textObj.get("highlight").isJsonNull) textObj.get("highlight").asString.takeIf { it.isNotBlank() } else null
                    excerpt = exact ?: highlight ?: ""
                }

                val title = if (root.has("title") && !root.get("title").isJsonNull) root.get("title").asString.takeIf { it.isNotBlank() } else null
                val href = if (root.has("href") && !root.get("href").isJsonNull) root.get("href").asString.takeIf { it.isNotBlank() } else null
                chapterTitle = title ?: href?.substringAfterLast('/')?.substringBefore('#')?.takeIf { it.isNotBlank() }

                if (root.has("locations") && root.get("locations").isJsonObject) {
                    val locations = root.getAsJsonObject("locations")
                    val totalProg = if (locations.has("totalProgression") && !locations.get("totalProgression").isJsonNull) locations.get("totalProgression").asDouble else null
                    val prog = if (locations.has("progression") && !locations.get("progression").isJsonNull) locations.get("progression").asDouble else null
                    if (totalProg != null && !totalProg.isNaN()) progressFraction = totalProg.coerceIn(0.0, 1.0)
                    else if (prog != null && !prog.isNaN()) progressFraction = prog.coerceIn(0.0, 1.0)
                }
            }
        } catch (_: Exception) {}

        if (excerpt.isBlank()) {
            excerpt = LocatorIdentity.displayTitle(annotation.locatorJson) ?: "Highlight"
        }

        return ParsedHighlight(
            id = annotation.id,
            excerpt = excerpt.trim(),
            note = annotation.note?.trim()?.takeIf { it.isNotEmpty() },
            colorHex = annotation.colorHex,
            colorLabel = colorLabelFor(annotation.colorHex),
            chapterTitle = chapterTitle,
            progressFraction = progressFraction,
            createdAtEpochMillis = annotation.createdAt
        )
    }

    fun formatSingleBookMarkdown(data: BookExportData): String = buildString {
        val now = Date()
        val parsedHighlights = data.annotations.map(::parseHighlight)

        appendLine("---")
        appendLine("title: ${escapeYamlString(data.book.title)}")
        if (data.book.authors.isNotEmpty()) {
            appendLine("authors:")
            data.book.authors.forEach { author ->
                appendLine("  - ${escapeYamlString(author)}")
            }
        }
        if (data.collections.isNotEmpty()) {
            appendLine("collections:")
            data.collections.forEach { col ->
                appendLine("  - ${escapeYamlString(col)}")
            }
        }
        appendLine("reading_status: ${data.book.readingStatus.name.lowercase(Locale.US)}")

        val progressPercent = ReadingProgressMath.percentageFromLocator(data.book.lastLocatorJson)
        if (progressPercent != null) {
            appendLine("progress: \"${Math.round(progressPercent)}%\"")
        }
        if (data.book.rating != null) {
            appendLine("rating: ${data.book.rating}")
        }
        if (data.book.pageCount != null && data.book.pageCount > 0) {
            appendLine("page_count: ${data.book.pageCount}")
        }
        if (data.book.lastReadAtEpochMillis != null) {
            appendLine("last_read: ${frontmatterDateFormat.format(Date(data.book.lastReadAtEpochMillis))}")
        }
        appendLine("highlights_count: ${parsedHighlights.size}")
        appendLine("exported_at: ${isoDateFormat.format(now)}")
        appendLine("---")
        appendLine()

        appendLine("# ${data.book.title}")
        if (data.book.authors.isNotEmpty()) {
            appendLine("*By ${data.book.authors.joinToString(", ")}*")
        }
        appendLine()

        if (!data.book.description.isNullOrBlank()) {
            appendLine("> ${data.book.description.trim().replace("\n", "\n> ")}")
            appendLine()
        }

        appendLine("## Highlights & Notes")
        appendLine()

        if (parsedHighlights.isEmpty()) {
            appendLine("*No highlights or notes recorded for this book.*")
        } else {
            parsedHighlights.forEachIndexed { index, highlight ->
                if (!highlight.chapterTitle.isNullOrBlank()) {
                    appendLine("### ${highlight.chapterTitle}")
                    appendLine()
                }

                val formattedExcerpt = highlight.excerpt.replace("\n", "\n> ")
                appendLine("> $formattedExcerpt")
                appendLine()

                if (!highlight.note.isNullOrBlank()) {
                    appendLine("**Note:** ${highlight.note}")
                    appendLine()
                }

                val dateStr = humanDateFormat.format(Date(highlight.createdAtEpochMillis))
                val progressStr = highlight.progressFraction?.let { " • ${Math.round(it * 100)}% read" } ?: ""
                val colorStr = " • Color: ${highlight.colorLabel}"
                appendLine("*Highlighted on $dateStr$progressStr$colorStr*")

                if (index < parsedHighlights.lastIndex) {
                    appendLine()
                    appendLine("---")
                    appendLine()
                }
            }
        }
    }

    fun formatSingleBookJson(data: BookExportData): String {
        val root = JsonObject()
        root.addProperty("version", 1)
        root.addProperty("exportedAt", isoDateFormat.format(Date()))

        val bookObj = JsonObject()
        bookObj.addProperty("stableId", data.book.stableId)
        bookObj.addProperty("title", data.book.title)

        val authorsArray = JsonArray()
        data.book.authors.forEach { authorsArray.add(it) }
        bookObj.add("authors", authorsArray)

        val colArray = JsonArray()
        data.collections.forEach { colArray.add(it) }
        bookObj.add("collections", colArray)

        bookObj.addProperty("readingStatus", data.book.readingStatus.name.lowercase(Locale.US))
        data.book.rating?.let { bookObj.addProperty("rating", it) }
        ReadingProgressMath.percentageFromLocator(data.book.lastLocatorJson)?.let {
            bookObj.addProperty("progressPercentage", it)
        }
        data.book.pageCount?.let { bookObj.addProperty("pageCount", it) }
        data.book.lastReadAtEpochMillis?.let { bookObj.addProperty("lastReadAt", it) }
        root.add("book", bookObj)

        val parsed = data.annotations.map(::parseHighlight)
        root.addProperty("highlightsCount", parsed.size)

        val highlightsArray = JsonArray()
        parsed.forEach { highlight ->
            val hObj = JsonObject()
            hObj.addProperty("id", highlight.id)
            hObj.addProperty("excerpt", highlight.excerpt)
            highlight.note?.let { hObj.addProperty("note", it) }
            hObj.addProperty("colorHex", highlight.colorHex)
            hObj.addProperty("colorLabel", highlight.colorLabel)
            highlight.chapterTitle?.let { hObj.addProperty("chapter", it) }
            highlight.progressFraction?.let { hObj.addProperty("progressFraction", it) }
            hObj.addProperty("createdAt", highlight.createdAtEpochMillis)
            hObj.addProperty("createdAtFormatted", humanDateFormat.format(Date(highlight.createdAtEpochMillis)))
            highlightsArray.add(hObj)
        }
        root.add("highlights", highlightsArray)

        return GsonBuilder().setPrettyPrinting().create().toJson(root)
    }

    fun formatBatchCombinedMarkdown(booksData: List<BookExportData>): String = buildString {
        val now = Date()
        val totalHighlights = booksData.sumOf { it.annotations.size }

        appendLine("---")
        appendLine("title: \"Leafline Library Notes Export\"")
        appendLine("books_count: ${booksData.size}")
        appendLine("highlights_count: $totalHighlights")
        appendLine("exported_at: ${isoDateFormat.format(now)}")
        appendLine("---")
        appendLine()
        appendLine("# Leafline Library Notes")
        appendLine("*Exported on ${humanDateFormat.format(now)} • ${booksData.size} books, $totalHighlights highlights*")
        appendLine()

        appendLine("## Table of Contents")
        booksData.forEach { data ->
            val authorPart = if (data.book.authors.isNotEmpty()) " by ${data.book.authors.joinToString(", ")}" else ""
            val count = data.annotations.size
            appendLine("- [${data.book.title}$authorPart](#${slugify(data.book.title)}) ($count highlights)")
        }
        appendLine()
        appendLine("---")
        appendLine()

        booksData.forEachIndexed { index, data ->
            appendLine(formatSingleBookMarkdown(data))
            if (index < booksData.lastIndex) {
                appendLine()
                appendLine("---")
                appendLine()
            }
        }
    }

    fun formatBatchJson(booksData: List<BookExportData>): String {
        val root = JsonObject()
        root.addProperty("version", 1)
        root.addProperty("exportedAt", isoDateFormat.format(Date()))
        root.addProperty("booksCount", booksData.size)
        root.addProperty("highlightsCount", booksData.sumOf { it.annotations.size })

        val booksArray = JsonArray()
        booksData.forEach { data ->
            val bookJson = formatSingleBookJson(data)
            val parsedObj = com.google.gson.JsonParser.parseString(bookJson).asJsonObject
            booksArray.add(parsedObj)
        }
        root.add("books", booksArray)

        return GsonBuilder().setPrettyPrinting().create().toJson(root)
    }

    fun formatSingleBookReadwiseCsv(data: BookExportData): String = buildString {
        appendLine("Highlight,Book Title,Book Author,URL,Note,Location,Date")
        val parsed = data.annotations.map(::parseHighlight)
        parsed.forEach { highlight ->
            append(escapeCsvField(highlight.excerpt)).append(',')
            append(escapeCsvField(data.book.title)).append(',')
            append(escapeCsvField(data.book.authors.joinToString(", "))).append(',')
            append(',').append(escapeCsvField(highlight.note.orEmpty())).append(',')
            val location = highlight.chapterTitle ?: highlight.progressFraction?.let { "${Math.round(it * 100)}%" }.orEmpty()
            append(escapeCsvField(location)).append(',')
            append(escapeCsvField(readwiseDateFormat.format(Date(highlight.createdAtEpochMillis))))
            appendLine()
        }
    }

    fun formatBatchReadwiseCsv(booksData: List<BookExportData>): String = buildString {
        appendLine("Highlight,Book Title,Book Author,URL,Note,Location,Date")
        booksData.forEach { data ->
            val parsed = data.annotations.map(::parseHighlight)
            parsed.forEach { highlight ->
                append(escapeCsvField(highlight.excerpt)).append(',')
                append(escapeCsvField(data.book.title)).append(',')
                append(escapeCsvField(data.book.authors.joinToString(", "))).append(',')
                append(',').append(escapeCsvField(highlight.note.orEmpty())).append(',')
                val location = highlight.chapterTitle ?: highlight.progressFraction?.let { "${Math.round(it * 100)}%" }.orEmpty()
                append(escapeCsvField(location)).append(',')
                append(escapeCsvField(readwiseDateFormat.format(Date(highlight.createdAtEpochMillis))))
                appendLine()
            }
        }
    }

    fun buildVaultZip(booksData: List<BookExportData>): ByteArray {
        val byteOut = ByteArrayOutputStream()
        ZipOutputStream(byteOut).use { zip ->
            val usedFilenames = mutableSetOf("index.md")

            val bookEntries = mutableListOf<Pair<String, BookExportData>>()
            booksData.forEach { data ->
                val baseName = sanitizeFileName(
                    if (data.book.authors.isNotEmpty()) {
                        "${data.book.title} - ${data.book.authors.first()}"
                    } else {
                        data.book.title
                    }
                )

                var finalName = "$baseName.md"
                var counter = 2
                while (usedFilenames.contains(finalName.lowercase(Locale.US))) {
                    finalName = "$baseName ($counter).md"
                    counter++
                }
                usedFilenames.add(finalName.lowercase(Locale.US))
                bookEntries.add(finalName to data)

                val markdownContent = formatSingleBookMarkdown(data)
                zip.putNextEntry(ZipEntry(finalName))
                zip.write(markdownContent.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val indexContent = buildString {
                val now = Date()
                val totalHighlights = booksData.sumOf { it.annotations.size }

                appendLine("---")
                appendLine("title: \"Leafline Reading Vault\"")
                appendLine("books_count: ${booksData.size}")
                appendLine("highlights_count: $totalHighlights")
                appendLine("exported_at: ${isoDateFormat.format(now)}")
                appendLine("---")
                appendLine()
                appendLine("# Leafline Reading Vault")
                appendLine("*Exported on ${humanDateFormat.format(now)} • ${booksData.size} books, $totalHighlights highlights*")
                appendLine()
                appendLine("## Books")
                appendLine()
                bookEntries.forEach { (fileName, data) ->
                    val noteName = fileName.removeSuffix(".md")
                    val authors = if (data.book.authors.isNotEmpty()) " by ${data.book.authors.joinToString(", ")}" else ""
                    val count = data.annotations.size
                    appendLine("- [[$noteName]]$authors — $count highlights")
                }
            }

            zip.putNextEntry(ZipEntry("Index.md"))
            zip.write(indexContent.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        return byteOut.toByteArray()
    }

    fun sanitizeFileName(name: String): String {
        val sanitized = name
            .replace(Regex("""\p{Cntrl}+"""), " ")
            .replace(Regex("""[\\\\/:*?\"<>|#^\[\]]"""), "_")
            .trim()
        if (sanitized.all { it == '_' || it.isWhitespace() }) {
            return "Untitled"
        }
        val cut = sanitized.take(100).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
        return cut.trimEnd(' ', '.').ifEmpty { "Untitled" }
    }

        fun defaultSingleFilename(bookTitle: String, format: ExportFormat): String {
        val clean = sanitizeFileName(bookTitle)
        return "$clean-Notes.${format.extension}"
    }

    fun defaultBatchFilename(format: ExportFormat): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        return "Leafline-Notes-$date.${format.extension}"
    }

    private fun colorLabelFor(hex: String): String {
        val direct = HIGHLIGHT_TINTS.firstOrNull { it.hex.equals(hex, ignoreCase = true) }
        if (direct != null) return direct.label
        val stripped = hex.removePrefix("#")
        val match = HIGHLIGHT_TINTS.firstOrNull { tint ->
            val tintStripped = tint.hex.removePrefix("#")
            tintStripped.endsWith(stripped, ignoreCase = true) || stripped.endsWith(tintStripped, ignoreCase = true)
        }
        return match?.label ?: "Highlight"
    }

    private fun escapeYamlString(value: String): String {
        val escaped = buildString {
            for (c in value) {
                when {
                    c == '\\' -> append("\\\\")
                    c == '"' -> append("\\\"")
                    c == '\n' -> append("\\n")
                    c == '\r' -> append("\\r")
                    c == '\t' -> append("\\t")
                    c < ' ' || c == '\u007F' -> append("\\x%02X".format(Locale.US, c.code))
                    else -> append(c)
                }
            }
        }
        return "\"$escaped\""
    }

    private fun slugify(text: String): String {
        return text.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s-]"), "")
            .replace(Regex("\\s+"), "-")
    }

    fun escapeCsvField(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }
}
