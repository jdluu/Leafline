package com.jdluu.leafline.reader.tts

import androidx.annotation.StringRes
import com.jdluu.leafline.R
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.navigator.media.tts.TtsNavigatorFactory
import org.readium.navigator.media.tts.android.AndroidTtsEngine
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * The plain sentence a reader sees when reading aloud stops on an error. Readium's own
 * messages name the engine ("Language data is missing.", "Failed to initialize TTS
 * engine."), which says nothing about what the reader can do next.
 */
@OptIn(ExperimentalReadiumApi::class)
@StringRes
internal fun ttsFailureMessage(error: TtsNavigator.Error?): Int {
    val engineError = (error as? TtsNavigator.Error.EngineError<*>)?.cause
    return when {
        engineError is AndroidTtsEngine.Error.LanguageMissingData -> R.string.reader_tts_voice_missing
        engineError is AndroidTtsEngine.Error.NotInstalledYet -> R.string.reader_tts_voice_installing
        engineError is AndroidTtsEngine.Error.Network ||
            engineError is AndroidTtsEngine.Error.NetworkTimeout -> R.string.reader_tts_voice_offline
        error is TtsNavigator.Error.ContentError -> R.string.reader_tts_content_unreadable
        else -> R.string.reader_tts_stopped
    }
}

/**
 * The sentence a reader sees when reading aloud cannot start at all. "Try again" only
 * fits a failure that might pass: with no speech engine set up on the phone, or a book
 * with nothing to read, trying again changes nothing.
 */
@StringRes
internal fun ttsStartFailureMessage(error: TtsNavigatorFactory.Error?): Int = when (error) {
    is TtsNavigatorFactory.Error.EngineInitialization -> R.string.reader_tts_no_engine
    is TtsNavigatorFactory.Error.UnsupportedPublication -> R.string.reader_tts_book_unsupported
    else -> R.string.reader_tts_start_failed
}
