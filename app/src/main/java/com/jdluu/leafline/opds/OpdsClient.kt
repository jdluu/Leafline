package com.jdluu.leafline.opds

import com.jdluu.leafline.opds.model.OpdsFeedResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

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
        code == 404 && download -> "The catalog doesn't have this book's file anymore. Refresh the catalog and try again."
        code == 404 -> "Catalog not found. The feed address may have moved."
        code in 500..599 -> "The catalog server had a problem. Try again later."
        serverMessage.isNotBlank() -> serverMessage
        else -> "The catalog rejected the request."
    }
    return "$detail (HTTP $code)"
}

internal fun opdsFailureMessage(error: Throwable): String? =
    com.jdluu.leafline.knownNetworkFailure(error)
        ?: com.jdluu.leafline.knownStorageFailure(error)
        ?: (error as? OpdsReadableException)?.message

internal open class OpdsReadableException(message: String) : IllegalStateException(message)

internal class OpdsHttpException(val code: Int, message: String) : OpdsReadableException(message)

internal fun opdsSearchFailureMessage(error: Throwable): String? {
    val message = opdsFailureMessage(error) ?: return null
    val (_, status) = splitHttpStatus(message)
    return if (status == "HTTP 404") {
        "This catalog's search isn't working. You can still browse the catalog. ($status)"
    } else {
        message
    }
}

internal fun splitHttpStatus(message: String): Pair<String, String?> {
    val match = HTTP_SUFFIX.find(message.trim())
        ?: return message.trim() to null
    val detail = message.trim().removeRange(match.range).trim()
    return detail to "HTTP ${match.groupValues[1]}"
}

private val HTTP_SUFFIX = Regex("""\s*\(HTTP (\d{3})\)$""")

const val DOWNLOADING_SUFFIX = ".downloading"

open class OpdsClient(
    internal val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
    private val userAgent: String = "Leafline (Android; OPDS Client)"
) {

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
     * An interrupted transfer keeps [partialFile] only when the server sent a validator, so the
     * next call can ask for the rest and be told if the book has changed in the meantime.
     */
    open suspend fun downloadEpubFile(
        downloadUrl: String,
        destinationFile: File,
        authHeader: String? = null,
        maxBytes: Long = MAX_DOWNLOAD_BYTES,
        partialFile: File = File(destinationFile.parentFile, destinationFile.name + DOWNLOADING_SUFFIX),
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            partialFile.parentFile?.mkdirs()
            val validatorFile = validatorFileOf(partialFile)
            val validator = validatorFile.takeIf { it.isFile }?.readText()?.ifBlank { null }
            val alreadyHave = if (validator != null) partialFile.length() else 0L

            val builder = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", userAgent)
                .header("Accept-Encoding", "identity")
            if (!authHeader.isNullOrBlank()) {
                builder.header("Authorization", authHeader)
            }
            if (validator != null && alreadyHave > 0) {
                builder.header("Range", "bytes=$alreadyHave-").header("If-Range", validator)
            }

            okHttpClient.newCall(builder.build()).executeCancellable { response ->
                val rangeRefused = response.code == HTTP_RANGE_NOT_SATISFIABLE ||
                    (response.code == HTTP_PARTIAL && !continuesAt(response.header("Content-Range"), alreadyHave))
                if (rangeRefused) {
                    deletePartial(partialFile)
                    throw IOException("The server could not continue the download")
                }
                if (!response.isSuccessful) {
                    throw OpdsHttpException(
                        response.code,
                        opdsHttpErrorMessage(
                            response.code,
                            response.message,
                            signedIn = !authHeader.isNullOrBlank(),
                            download = true
                        )
                    )
                }

                val resuming = response.code == HTTP_PARTIAL
                val startAt = if (resuming) alreadyHave else 0L
                val body = response.body ?: throw OpdsReadableException("The catalog sent an empty file. Try again.")
                val totalBytes = body.contentLength().let { if (it >= 0) it + startAt else -1L }
                var resumable = resuming
                try {
                    if (totalBytes > maxBytes) throw OpdsReadableException(TOO_LARGE_TO_DOWNLOAD)
                    if (!resuming) {
                        deletePartial(partialFile)
                        resumeValidator(response)?.let {
                            validatorFile.writeText(it)
                            resumable = true
                        }
                    }
                    val inputStream = body.byteStream()
                    FileOutputStream(partialFile, resuming).use { outputStream ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesCopied = startAt
                        var read: Int
                        var reportedPercent = -1
                        while (inputStream.read(buffer).also { read = it } != -1) {
                            coroutineContext.ensureActive()
                            bytesCopied += read
                            if (bytesCopied > maxBytes) throw OpdsReadableException(TOO_LARGE_TO_DOWNLOAD)
                            outputStream.write(buffer, 0, read)
                            if (totalBytes > 0) {
                                val fraction = (bytesCopied.toFloat() / totalBytes).coerceIn(0f, 1f)
                                val percent = (fraction * 100).toInt()
                                if (percent != reportedPercent) {
                                    reportedPercent = percent
                                    onProgress(fraction)
                                }
                            }
                        }
                        outputStream.flush()
                    }

                    if (partialFile.length() == 0L) {
                        throw OpdsReadableException("The catalog sent an empty file. Try again.")
                    }

                    if (destinationFile.exists()) {
                        destinationFile.delete()
                    }
                    if (!partialFile.renameTo(destinationFile)) {
                        partialFile.copyTo(destinationFile, overwrite = true)
                    }
                    deletePartial(partialFile)
                } catch (e: Throwable) {
                    val canContinue = resumable && (e is IOException || e is CancellationException)
                    if (!canContinue) deletePartial(partialFile)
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

internal fun validatorFileOf(partialFile: File) = File(partialFile.parentFile, partialFile.name + ".validator")

internal fun deletePartial(partialFile: File) {
    partialFile.delete()
    validatorFileOf(partialFile).delete()
}

private fun resumeValidator(response: Response): String? {
    if (response.header("Accept-Ranges")?.trim().equals("none", ignoreCase = true)) return null
    return response.header("ETag")?.takeIf { it.startsWith("\"") } ?: response.header("Last-Modified")
}

private fun continuesAt(contentRange: String?, offset: Long): Boolean =
    contentRange?.trim()?.startsWith("bytes $offset-") == true

private const val HTTP_PARTIAL = 206
private const val HTTP_RANGE_NOT_SATISFIABLE = 416

internal const val MAX_DOWNLOAD_BYTES = 1L * 1024 * 1024 * 1024

private const val TOO_LARGE_TO_DOWNLOAD = "This file is too large to download as a book."

internal const val MAX_FEED_BYTES = 32L * 1024 * 1024

internal const val MAX_SEARCH_DESCRIPTION_BYTES = 1L * 1024 * 1024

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
