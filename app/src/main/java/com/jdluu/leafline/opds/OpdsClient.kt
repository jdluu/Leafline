package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsFeedResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Turns a bare status code into something a reader can act on. OkHttp reports an empty
 * message for HTTP/2 responses, which used to surface as a trailing "HTTP 401:".
 */
internal fun opdsHttpErrorMessage(
    code: Int,
    serverMessage: String,
    signedIn: Boolean = false,
    download: Boolean = false
): String {
    val detail = when {
        (code == 401 || code == 403) && signedIn ->
            "The catalog didn't accept your sign-in. Edit the catalog to check it."
        code == 401 || code == 403 ->
            "This catalog needs a sign-in. Edit the catalog to add your username and password."
        // The catalog loaded, so a missing download is the book's file, not the catalog.
        code == 404 && download -> "The catalog doesn't have this book's file anymore. Refresh the catalog and try again."
        code == 404 -> "Catalog not found. The feed address may have moved."
        code in 500..599 -> "The catalog server had a problem. Try again later."
        serverMessage.isNotBlank() -> serverMessage
        else -> "The catalog rejected the request."
    }
    return "$detail (HTTP $code)"
}

/**
 * The sentence a reader sees when a catalog request fails: a common network failure
 * or a full phone in plain words, or else the error's own text, which for HTTP errors is written above.
 */
internal fun opdsFailureMessage(error: Throwable): String? =
    com.jdluu.leafline.knownNetworkFailure(error)
        ?: com.jdluu.leafline.knownStorageFailure(error)
        ?: (error as? OpdsReadableException)?.message

/**
 * A catalog failure whose message Leafline wrote for the reader. Any other exception's text is
 * a library's, such as OkHttp's "unexpected end of stream on" followed by the whole address, and
 * a catalog address can carry an API key, so only these messages are ever shown.
 */
internal open class OpdsReadableException(message: String) : IllegalStateException(message)

/**
 * The sentence for a failed catalog search. A search that is not found means the catalog's
 * search address is broken, not the catalog, which the reader can still browse; the general
 * "catalog not found" sentence would send them to re-add a catalog that works.
 */
internal fun opdsSearchFailureMessage(error: Throwable): String? {
    val message = opdsFailureMessage(error) ?: return null
    val (_, status) = splitHttpStatus(message)
    return if (status == "HTTP 404") {
        "This catalog's search isn't working. You can still browse the catalog. ($status)"
    } else {
        message
    }
}

/**
 * Splits the trailing "(HTTP nnn)" off a message. The code is real information for a
 * bug report, but it is not the sentence a reader needs first, so the UI shows the
 * detail as the message and the code as a caption under the actions.
 */
internal fun splitHttpStatus(message: String): Pair<String, String?> {
    val match = HTTP_SUFFIX.find(message.trim())
        ?: return message.trim() to null
    val detail = message.trim().removeRange(match.range).trim()
    return detail to "HTTP ${match.groupValues[1]}"
}

private val HTTP_SUFFIX = Regex("""\s*\(HTTP (\d{3})\)$""")

/** Marks a catalog download in progress; [com.jdluu.leafline.library.StagingFileSweep] removes abandoned ones. */
const val DOWNLOADING_SUFFIX = ".downloading"

/**
 * HTTP client for fetching OPDS catalog feeds, searching feeds, and downloading EPUB publications.
 */
open class OpdsClient(
    internal val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
    private val userAgent: String = "Leafline (Android; OPDS Client)"
) {

    /**
     * Fetches and parses an OPDS catalog feed from the given [url].
     */
    open suspend fun fetchFeed(
        url: String,
        authHeader: String? = null
    ): Result<OpdsFeedResult> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/atom+xml, application/opds+json, application/json, text/xml, */*")

            if (!authHeader.isNullOrBlank()) {
                builder.header("Authorization", authHeader)
            }

            val request = builder.build()
            okHttpClient.newCall(request).executeCancellable { response ->
                if (!response.isSuccessful) {
                    throw OpdsReadableException(opdsHttpErrorMessage(response.code, response.message, signedIn = !authHeader.isNullOrBlank()))
                }
                val body = response.body ?: throw OpdsReadableException("The catalog sent an empty page. Try again.")
                val bytes = body.byteStream().use { readAtMost(it, MAX_FEED_BYTES) }
                    ?: throw OpdsReadableException("This catalog page is too large to open.")
                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                val isJson = contentType.contains("json")

                OpdsParser.parse(
                    data = bytes,
                    feedUrlString = response.request.url.toString(),
                    isJson = isJson
                )
            }
        }.onFailure { error ->
            if (error is CancellationException) throw error
        }
    }

    /** Reads the search template from the OpenSearch description at [descriptionUrl], if it is one. */
    private suspend fun fetchSearchTemplate(descriptionUrl: String, authHeader: String?): String? =
        withContext(Dispatchers.IO) {
            try {
                val builder = Request.Builder()
                    .url(descriptionUrl)
                    .header("User-Agent", userAgent)
                if (!authHeader.isNullOrBlank()) {
                    builder.header("Authorization", authHeader)
                }
                okHttpClient.newCall(builder.build()).executeCancellable { response ->
                    if (!response.isSuccessful) return@executeCancellable null
                    response.body?.byteStream()?.use { readAtMost(it, MAX_SEARCH_DESCRIPTION_BYTES) }
                        ?.let { OpdsSearchTemplate.fromDescription(it, descriptionUrl) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

    /**
     * Searches a catalog. [searchTemplateUrl] is a template, or the address of an OpenSearch
     * description that holds one.
     *
     * [authHeader] belongs to the origin of [searchTemplateUrl]. A search description can name
     * a results address on any host, so the header is dropped when the search leaves that origin.
     */
    open suspend fun searchFeed(
        searchTemplateUrl: String,
        query: String,
        authHeader: String? = null
    ): Result<OpdsFeedResult> {
        val template = if (OpdsSearchTemplate.isTemplate(searchTemplateUrl)) {
            searchTemplateUrl
        } else {
            fetchSearchTemplate(searchTemplateUrl, authHeader) ?: searchTemplateUrl
        }
        val targetUrl = OpdsSearchTemplate.expand(template, query)
        return fetchFeed(targetUrl, OpdsAuthScope.headerFor(targetUrl, searchTemplateUrl, authHeader))
    }

    /**
     * Downloads an EPUB file from [downloadUrl] directly to [destinationFile],
     * invoking [onProgress] with values from 0.0 to 1.0.
     */
    open suspend fun downloadEpubFile(
        downloadUrl: String,
        destinationFile: File,
        authHeader: String? = null,
        maxBytes: Long = MAX_DOWNLOAD_BYTES,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", userAgent)

            if (!authHeader.isNullOrBlank()) {
                builder.header("Authorization", authHeader)
            }

            val request = builder.build()

            okHttpClient.newCall(request).executeCancellable { response ->
                if (!response.isSuccessful) {
                    throw OpdsReadableException(
                        opdsHttpErrorMessage(
                            response.code,
                            response.message,
                            signedIn = !authHeader.isNullOrBlank(),
                            download = true
                        )
                    )
                }

                val body = response.body ?: throw OpdsReadableException("The catalog sent an empty file. Try again.")
                val totalBytes = body.contentLength()
                if (totalBytes > maxBytes) throw OpdsReadableException(TOO_LARGE_TO_DOWNLOAD)
                val inputStream = body.byteStream()

                val tempFile = File(destinationFile.parentFile, destinationFile.name + DOWNLOADING_SUFFIX)
                tempFile.parentFile?.mkdirs()

                try {
                    FileOutputStream(tempFile).use { outputStream ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesCopied: Long = 0
                        var read: Int
                        var reportedPercent = -1
                        while (inputStream.read(buffer).also { read = it } != -1) {
                            coroutineContext.ensureActive()
                            bytesCopied += read
                            // A server that never stops sending would otherwise fill the phone.
                            if (bytesCopied > maxBytes) throw OpdsReadableException(TOO_LARGE_TO_DOWNLOAD)
                            outputStream.write(buffer, 0, read)
                            if (totalBytes > 0) {
                                val fraction = (bytesCopied.toFloat() / totalBytes).coerceIn(0f, 1f)
                                // Each report redraws the catalog; a whole percent is as fine as a bar shows.
                                val percent = (fraction * 100).toInt()
                                if (percent != reportedPercent) {
                                    reportedPercent = percent
                                    onProgress(fraction)
                                }
                            }
                        }
                        outputStream.flush()
                    }

                    if (tempFile.length() == 0L) {
                        tempFile.delete()
                        throw OpdsReadableException("The catalog sent an empty file. Try again.")
                    }

                    if (destinationFile.exists()) {
                        destinationFile.delete()
                    }
                    if (!tempFile.renameTo(destinationFile)) {
                        tempFile.copyTo(destinationFile, overwrite = true)
                        tempFile.delete()
                    }
                } catch (e: Throwable) {
                    tempFile.delete()
                    throw e
                }

                onProgress(1f)
                destinationFile
            }
        }.onFailure { error ->
            if (error is CancellationException) throw error
        }
    }
}

/** Far past any EPUB, even one full of illustrations. */
internal const val MAX_DOWNLOAD_BYTES = 1L * 1024 * 1024 * 1024

private const val TOO_LARGE_TO_DOWNLOAD = "This file is too large to download as a book."

/** A catalog page past this is not a feed Leafline can show; Calibre and Kavita page theirs. */
internal const val MAX_FEED_BYTES = 32L * 1024 * 1024

/** An OpenSearch description is a few hundred bytes. */
internal const val MAX_SEARCH_DESCRIPTION_BYTES = 1L * 1024 * 1024

/**
 * Reads [input] whole, or returns null once more than [maxBytes] have arrived, so a
 * huge or endless response never fills memory.
 */
internal fun readAtMost(input: java.io.InputStream, maxBytes: Long): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return out.toByteArray()
        total += read
        if (total > maxBytes) return null
        out.write(buffer, 0, read)
    }
}
