package com.jdluu.leafline.opds

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.jdluu.leafline.library.cover.BitmapMemoryCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Downloads and caches remote book covers from OPDS feeds. The files on disk are kept
 * under [MAX_CACHE_BYTES], dropping the covers looked at least recently first.
 */
object OpdsCoverLoader {

    internal const val CACHE_PREFIX = "opds_cover_"
    internal const val MAX_CACHE_BYTES = 40L * 1024 * 1024

    /** Far above any real cover; a larger file linked as one is skipped. */
    internal const val MAX_COVER_BYTES = 16L * 1024 * 1024

    private val defaultHttpClient by lazy {
        OkHttpClient.Builder().build()
    }

    @Volatile
    private var sharedHttpClient: OkHttpClient? = null

    private val httpClient: OkHttpClient
        get() = sharedHttpClient ?: defaultHttpClient

    fun configureHttpClient(client: OkHttpClient) {
        sharedHttpClient = client
    }

    internal fun currentHttpClientForTesting(): OkHttpClient = httpClient

    suspend fun loadCover(
        coverUrl: String,
        cacheDir: File,
        authHeader: String? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        val memoryCached = BitmapMemoryCache.get(coverUrl)
        if (memoryCached != null) return@withContext memoryCached

        val hash = sha256(coverUrl)
        val cachedDiskFile = File(cacheDir, "$CACHE_PREFIX$hash.jpg")

        if (cachedDiskFile.exists() && cachedDiskFile.length() > 0) {
            val bitmap = decodeSampled(cachedDiskFile.absolutePath)
            if (bitmap != null) {
                cachedDiskFile.setLastModified(System.currentTimeMillis())
                BitmapMemoryCache.put(coverUrl, bitmap)
                return@withContext bitmap
            }
        }

        try {
            val builder = Request.Builder().url(coverUrl)
            if (!authHeader.isNullOrBlank()) {
                builder.header("Authorization", authHeader)
            }
            httpClient.newCall(builder.build()).executeCancellable { response ->
                if (!response.isSuccessful) return@executeCancellable null
                val body = response.body ?: return@executeCancellable null
                // A catalog can link any file as a cover. Stream it to disk and give up
                // past the cap, so a huge or endless one never fills memory or storage.
                if (body.contentLength() > MAX_COVER_BYTES) return@executeCancellable null

                cacheDir.mkdirs()
                val partial = File(cacheDir, "${cachedDiskFile.name}.part")
                val complete = body.byteStream().use { input ->
                    FileOutputStream(partial).use { output -> copyAtMost(input, output, MAX_COVER_BYTES) }
                }
                if (!complete || !partial.renameTo(cachedDiskFile)) {
                    partial.delete()
                    return@executeCancellable null
                }
                trimCache(cacheDir, keep = cachedDiskFile)

                val bitmap = decodeSampled(cachedDiskFile.absolutePath)
                if (bitmap != null) {
                    BitmapMemoryCache.put(coverUrl, bitmap)
                }
                bitmap
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Copies [input] to [output] and returns true, or stops and returns false once more
     * than [maxBytes] have arrived.
     */
    internal fun copyAtMost(input: java.io.InputStream, output: java.io.OutputStream, maxBytes: Long): Boolean {
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return true
            total += read
            if (total > maxBytes) return false
            output.write(buffer, 0, read)
        }
    }

    /** Deletes the least recently used covers until the rest fit in [maxBytes]. [keep] stays. */
    internal fun trimCache(cacheDir: File, keep: File? = null, maxBytes: Long = MAX_CACHE_BYTES) {
        val covers = cacheDir.listFiles { file -> file.isFile && file.name.startsWith(CACHE_PREFIX) }
            ?.map { Triple(it, it.lastModified(), it.length()) }
            ?: return
        var total = covers.sumOf { it.third }
        for ((file, _, size) in covers.sortedBy { it.second }) {
            if (total <= maxBytes) break
            if (file == keep) continue
            if (file.delete()) total -= size
        }
    }

    private fun decodeSampled(path: String, maxDim: Int = 360): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(path, options)
        val origW = options.outWidth
        val origH = options.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (origW / (sampleSize * 2) >= maxDim && origH / (sampleSize * 2) >= maxDim) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeFile(path, decodeOptions)
    }

    private fun sha256(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Composable helper to asynchronously load a remote OPDS cover image.
 */
@Composable
fun rememberOpdsCoverBitmap(url: String?, authHeader: String? = null): Bitmap? {
    if (url == null) return null
    val context = androidx.compose.ui.platform.LocalContext.current
    val cached = remember(url) { BitmapMemoryCache.get(url) }
    if (cached != null) return cached

    return produceState<Bitmap?>(initialValue = null, url, authHeader) {
        value = OpdsCoverLoader.loadCover(url, context.cacheDir, authHeader)
    }.value
}
