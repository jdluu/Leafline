package com.jdluu.leafline.library.cover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Size
import java.io.ByteArrayOutputStream
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.coverFitting

/**
 * Extracts a cover bitmap from an already opened Readium publication and
 * stores it through a [CoverCache], keyed by book id.
 */
object PublicationCoverWriter {

    val maxCoverSize = Size(600, 900)

    private const val JPEG_QUALITY = 85

    /** Far above any real cover; a larger image named as one is skipped. */
    private const val MAX_FALLBACK_BYTES = 16L * 1024 * 1024

    suspend fun extractAndStore(
        publication: Publication,
        bookId: String,
        cache: CoverCache
    ): String? {
        return try {
            val bitmap = publication.coverFitting(maxCoverSize)
                ?: namedCover(publication)
                ?: return null
            storeBitmap(bitmap, bookId, cache)
        } catch (e: Exception) {
            null
        }
    }

    /** Stores [bitmap] as the cover of [bookId]; null when it could not be written. */
    fun storeBitmap(bitmap: Bitmap, bookId: String, cache: CoverCache): String? {
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
        return cache.storeCoverBytes(bookId, bytes)
    }

    /**
     * Readium finds a cover only where the package declares one. Many older EPUBs never
     * do, yet ship an image called `cover.jpg` or similar, which other readers show.
     */
    private suspend fun namedCover(publication: Publication): Bitmap? {
        val link = coverNamedImage(publication.resources + publication.readingOrder) ?: return null
        val resource = publication.get(link) ?: return null
        val bytes = try {
            val length = resource.length().getOrNull()
            if (length != null && length > MAX_FALLBACK_BYTES) return null
            resource.read().getOrNull() ?: return null
        } finally {
            resource.close()
        }
        if (bytes.size > MAX_FALLBACK_BYTES) return null
        return decodeFitting(bytes, maxCoverSize)
    }

    /** The first bitmap whose file name says it is the cover, such as `images/Cover.jpg`. */
    internal fun coverNamedImage(links: List<Link>): Link? = links.firstOrNull { link ->
        val isImage = link.mediaType?.isBitmap == true ||
            link.href.toString().substringBefore('?').substringAfterLast('.').lowercase() in IMAGE_EXTENSIONS
        isImage && link.href.toString().substringBefore('?').substringAfterLast('/').lowercase().contains("cover")
    }

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp")

    private fun decodeFitting(bytes: ByteArray, max: Size): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= max.width && bounds.outHeight / (sample * 2) >= max.height) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
