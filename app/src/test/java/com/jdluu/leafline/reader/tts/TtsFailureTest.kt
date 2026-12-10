package com.jdluu.leafline.reader.tts

import com.jdluu.leafline.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.navigator.media.tts.TtsNavigatorFactory
import org.readium.navigator.media.tts.android.AndroidTtsEngine
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.util.DebugError
import org.readium.r2.shared.util.Language

@OptIn(ExperimentalReadiumApi::class)
class TtsFailureTest {

    @Test
    fun `a missing voice asks the reader to install one`() {
        val error = TtsNavigator.Error.EngineError<AndroidTtsEngine.Error>(AndroidTtsEngine.Error.LanguageMissingData(Language("fr")))
        assertEquals(R.string.reader_tts_voice_missing, ttsFailureMessage(error))
    }

    @Test
    fun `a voice still installing says to try again soon`() {
        val error = TtsNavigator.Error.EngineError<AndroidTtsEngine.Error>(AndroidTtsEngine.Error.NotInstalledYet)
        assertEquals(R.string.reader_tts_voice_installing, ttsFailureMessage(error))
    }

    @Test
    fun `a network voice without a connection says it needs one`() {
        assertEquals(
            R.string.reader_tts_voice_offline,
            ttsFailureMessage(TtsNavigator.Error.EngineError<AndroidTtsEngine.Error>(AndroidTtsEngine.Error.Network))
        )
        assertEquals(
            R.string.reader_tts_voice_offline,
            ttsFailureMessage(TtsNavigator.Error.EngineError<AndroidTtsEngine.Error>(AndroidTtsEngine.Error.NetworkTimeout))
        )
    }

    @Test
    fun `text the book cannot supply is named as unreadable`() {
        val error = TtsNavigator.Error.ContentError(DebugError("broken resource"))
        assertEquals(R.string.reader_tts_content_unreadable, ttsFailureMessage(error))
    }

    @Test
    fun `any other engine error says reading stopped`() {
        assertEquals(
            R.string.reader_tts_stopped,
            ttsFailureMessage(TtsNavigator.Error.EngineError<AndroidTtsEngine.Error>(AndroidTtsEngine.Error.Synthesis))
        )
        assertEquals(R.string.reader_tts_stopped, ttsFailureMessage(null))
    }

    @Test
    fun `no speech engine points to the phone's settings instead of a retry`() {
        assertEquals(R.string.reader_tts_no_engine, ttsStartFailureMessage(TtsNavigatorFactory.Error.EngineInitialization()))
    }

    @Test
    fun `a book with nothing to read says so`() {
        assertEquals(R.string.reader_tts_book_unsupported, ttsStartFailureMessage(TtsNavigatorFactory.Error.UnsupportedPublication()))
    }

    @Test
    fun `an unknown start failure still offers a retry`() {
        assertEquals(R.string.reader_tts_start_failed, ttsStartFailureMessage(null))
    }
}
