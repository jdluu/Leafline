package com.jdluu.leafline.reader

import com.jdluu.leafline.library.data.BookTextSettings
import com.jdluu.leafline.library.data.BookTextSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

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

    fun write(bookId: String, settings: BookTextSettings?) {
        pending.trySend(bookId to settings)
    }

    fun close() {
        pending.close()
    }
}
