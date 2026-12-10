package com.jdluu.leafline

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

/**
 * The EPUB another app handed over with Open with (VIEW) or Share (SEND), or null.
 *
 * Only `content:` addresses are read: they come with a read grant, and Android forbids
 * passing `file:` paths between apps. An intent replayed from Recents is ignored, so
 * reopening the app from there does not import and open the same book again.
 */
internal fun incomingEpubUri(intent: Intent?): Uri? {
    if (intent == null) return null
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val uri = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        else -> null
    }
    return uri?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
}
