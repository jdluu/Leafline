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
    action: String? = null
): String {
    val detail = when {
        code == 401 || code == 403 ->
            "This catalog needs a sign-in. Add it again with your username and password."
        code == 404 -> "Catalog not found. The feed address may have moved."
        code in 500..599 -> "The catalog server had a problem. Try again later."
        serverMessage.isNotBlank() -> serverMessage
        else -> "The catalog rejected the request."
    }
    val prefix = if (action != null) "${action.replaceFirstChar { it.uppercase() }}: " else ""
    return "$prefix$detail (HTTP $code)"
}

/**
 * The sentence a reader sees when a catalog request fails. Network failures arrive as
 * Java exceptions whose own text ("Unable to resolve host ...: No address associated
 * with hostname") is meant for a log, so the common ones are named in plain words.
 * Anything else, including the HTTP messages above, keeps its own text.
 */
internal fun opdsFailureMessage(error: Throwable): String? {
    var cause: Throwable? = error
    while (cause != null) {
        when (cause) {
            is java.net.UnknownHostException ->
                return "Couldn't find this server. Check the address and your connection."
            is java.net.SocketTimeoutException ->
                return "The server took too long to answer. Try again."
            is java.net.ConnectException, is java.net.NoRouteToHostException ->
                return "Couldn't reach the server. Check that it's running and that this phone can reach it."
            is javax.net.ssl.SSLHandshakeException, is javax.net.ssl.SSLPeerUnverifiedException ->
                return "The server's security certificate isn't trusted, so Leafline didn't connect."
        }
        cause = cause.cause?.takeIf { it !== cause }
    }
    return error.message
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
                    throw IllegalStateException(opdsHttpErrorMessage(response.code, response.message))
                }
                val body = response.body ?: throw IllegalStateException("Empty response body from $url")
                val bytes = body.bytes()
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
                    response.body?.bytes()?.let { OpdsSearchTemplate.fromDescription(it, descriptionUrl) }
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
                    throw IllegalStateException(opdsHttpErrorMessage(response.code, response.message, "download failed"))
                }

                val body = response.body ?: throw IllegalStateException("Download body was empty")
                val totalBytes = body.contentLength()
                val inputStream = body.byteStream()

                val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.downloading")
                tempFile.parentFile?.mkdirs()

                try {
                    FileOutputStream(tempFile).use { outputStream ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesCopied: Long = 0
                        var read: Int
                        while (inputStream.read(buffer).also { read = it } != -1) {
                            coroutineContext.ensureActive()
                            outputStream.write(buffer, 0, read)
                            bytesCopied += read
                            if (totalBytes > 0) {
                                val fraction = (bytesCopied.toFloat() / totalBytes).coerceIn(0f, 1f)
                                onProgress(fraction)
                            }
                        }
                        outputStream.flush()
                    }

                    if (tempFile.length() == 0L) {
                        tempFile.delete()
                        throw IllegalStateException("Downloaded file was empty")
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
