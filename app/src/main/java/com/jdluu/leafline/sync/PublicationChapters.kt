package com.jdluu.leafline.sync

import android.content.Context
import java.io.File
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.indexOfFirstWithHref
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

/**
 * Where the chapter of a saved position comes in the reading order, or null if unknown.
 *
 * Readium leaves spine items marked `linear="no"` out of the reading order and KOReader
 * counts them, so in a book that has one the number is too low for later chapters.
 */
fun Publication.chapterIndexOf(locatorJson: String): Int? {
    val locator = runCatching { Locator.fromJSON(JSONObject(locatorJson)) }.getOrNull() ?: return null
    return readingOrder.indexOfFirstWithHref(locator.href)
}

/** Finds the chapter of a saved position for a book that is not open. */
class ClosedBookChapters(private val context: Context) {

    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
    private val publicationOpener = PublicationOpener(
        DefaultPublicationParser(context, httpClient, assetRetriever, pdfFactory = null)
    )

    suspend fun chapterIndexOf(filePath: String, locatorJson: String): Int? {
        val asset = assetRetriever.retrieve(File(filePath)).getOrElse { return null }
        val publication = publicationOpener.open(asset, allowUserInteraction = false).getOrElse { return null }
        return try {
            publication.chapterIndexOf(locatorJson)
        } finally {
            runCatching { publication.close() }
        }
    }
}
