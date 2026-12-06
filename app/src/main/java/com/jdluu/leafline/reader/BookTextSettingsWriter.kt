package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import com.jdluu.leafline.library.data.BookTextSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Writes the open book's own text settings off the main thread, in the order they
 * were made. Each write replaces the whole row, so only the latest pending one
 * matters; the [scope] outlives the reader so a change made just before closing
 * still lands.
 * [close] ends the writer once its last write is done.
 */
class BookTextSettingsWriter(
    scope: CoroutineScope,
    private val repository: BookTextSettingsRepository
) {
    private val pending = Channel<Pair<String, BookTextSettings?>>(Channel.CONFLATED)

    init {
        scope.launch {
            for ((bookId, settings) in pending) {
                runCatching { repository.set(bookId, settings) }
            }
        }
    }

    /** Saves [settings] for [bookId], or forgets the book's own settings when null. */
    fun write(bookId: String, settings: BookTextSettings?) {
        pending.trySend(bookId to settings)
    }

    /** Finishes the pending write, then stops; later writes are dropped. */
    fun close() {
        pending.close()
    }
}
