package com.jdluu.leafline.reader.tts

import android.app.Activity
import android.util.Log
import com.jdluu.leafline.R
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import org.readium.navigator.media.common.MediaNavigator
import org.readium.navigator.media.tts.AndroidTtsNavigator
import org.readium.navigator.media.tts.AndroidTtsNavigatorFactory
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.navigator.media.tts.android.AndroidTtsEngine
import org.readium.navigator.media.tts.android.AndroidTtsPreferences
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/**
 * Runs Readium's text-to-speech navigator for the open book: starts it from the first
 * visible sentence, highlights and follows the sentence being read, and reports playback
 * changes to the [ReaderTtsController] from [controller].
 *
 * @param onUtterance called with each new sentence, for the notification and media session.
 * @param onFollow called before the page moves to follow the voice, so the move is not
 *   taken for a jump the reader made.
 */
@OptIn(ExperimentalReadiumApi::class)
class ReaderTtsPlayback(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val factory: AndroidTtsNavigatorFactory,
    private val navigatorProvider: () -> EpubNavigatorFragment?,
    private val controller: () -> ReaderTtsController,
    private val onUtterance: (Locator) -> Unit,
    private val onFollow: (Locator) -> Unit
) {
    private var ttsNavigator: AndroidTtsNavigator? = null
    private var startJob: Job? = null
    private val observeJobs = mutableListOf<Job>()

    private val audioBecomingNoisyReceiver = AudioBecomingNoisyReceiver { controller().pause() }
    private val otherAudioWatcher = OtherAudioWatcher(activity) { controller().pause() }

    fun play(): Boolean {
        // Audio focus is owned by Readium's TTS navigator (org.readium...tts.session
        // .AudioFocusManager requests it when playback starts). Claiming it here as well
        // produced two competing GAIN requests: the navigator's request took focus back
        // and the system delivered AUDIOFOCUS_LOSS to us ~100ms after play, so every
        // resume paused itself immediately.
        audioBecomingNoisyReceiver.register(activity)
        otherAudioWatcher.start()

        val nav = ttsNavigator
        if (nav != null) {
            Log.d(TAG, "Resuming TTS playback")
            nav.play()
            return true
        }

        Log.d(TAG, "Initializing TTS navigator from factory")
        startJob?.cancel()
        startJob = scope.launch {
            try {
                val navigator = navigatorProvider()
                val initialLocator = (navigator as? VisualNavigator)?.firstVisibleElementLocator()
                    ?: navigator?.currentLocator?.value
                Log.d(TAG, "Starting TTS from initial locator: $initialLocator")

                val listener = object : TtsNavigator.Listener {
                    override fun onStopRequested() {
                        Log.d(TAG, "TTS stop requested by listener")
                        controller().stop()
                    }
                }

                val result = factory.createNavigator(
                    listener = listener,
                    initialLocator = initialLocator,
                    initialPreferences = AndroidTtsPreferences(speed = controller().rate.value.toDouble())
                )

                val newNavigator = result.getOrNull()
                if (newNavigator == null) {
                    val failure = result.failureOrNull()
                    Log.e(TAG, "Failed to create TTS navigator: $failure")
                    controller().onEngineError(activity.getString(ttsStartFailureMessage(failure)))
                    return@launch
                }

                ttsNavigator = newNavigator
                observe(newNavigator)
                Log.d(TAG, "TTS navigator created; starting playback")
                newNavigator.play()
            } catch (e: CancellationException) {
                // Stopping while the voice starts up cancels this job; that is not a failure.
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error starting TTS playback", e)
                controller().onEngineError(activity.getString(R.string.reader_tts_start_failed))
            }
        }
        return true
    }

    fun pause() {
        Log.d(TAG, "Pausing TTS playback")
        audioBecomingNoisyReceiver.unregister(activity)
        otherAudioWatcher.stop()
        ttsNavigator?.pause()
    }

    fun stop() {
        Log.d(TAG, "Stopping TTS playback")
        audioBecomingNoisyReceiver.unregister(activity)
        otherAudioWatcher.stop()
        startJob?.cancel()
        startJob = null
        observeJobs.forEach { it.cancel() }
        observeJobs.clear()
        scope.launch {
            try {
                navigatorProvider()?.applyDecorations(emptyList(), DECORATION_GROUP)
            } catch (e: Exception) {
                Log.w(TAG, "Could not clear TTS decorations", e)
            }
        }
        ttsNavigator?.close()
        ttsNavigator = null
    }

    fun setRate(rate: Float) {
        ttsNavigator?.submitPreferences(AndroidTtsPreferences(speed = rate.toDouble()))
    }

    fun skipPrevious() {
        ttsNavigator?.skipToPreviousUtterance()
    }

    fun skipNext() {
        ttsNavigator?.skipToNextUtterance()
    }

    /** Lets go of the engine and the headphone receiver when the reader closes. */
    fun release() {
        audioBecomingNoisyReceiver.unregister(activity)
        otherAudioWatcher.stop()
        ttsNavigator?.close()
        ttsNavigator = null
    }

    private fun observe(nav: AndroidTtsNavigator) {
        observeJobs.forEach { it.cancel() }
        observeJobs.clear()

        observeJobs += scope.launch {
            nav.playback.collect { playback ->
                when (val state = playback.state) {
                    is MediaNavigator.State.Ended -> {
                        Log.d(TAG, "TTS playback ended")
                        controller().onPlaybackEnded()
                    }
                    is TtsNavigator.State.Failure -> {
                        val error = state.error
                        val engineError = (error as? TtsNavigator.Error.EngineError<*>)?.cause
                        Log.w(TAG, "TTS playback failure: $error")
                        if (engineError is AndroidTtsEngine.Error.LanguageMissingData) {
                            Log.i(TAG, "TTS missing voice data; requesting install")
                            AndroidTtsEngine.requestInstallVoice(activity)
                        }
                        controller().onEngineError(activity.getString(ttsFailureMessage(error)))
                    }
                    is MediaNavigator.State.Failure -> {
                        Log.w(TAG, "TTS media failure")
                        controller().onEngineError(activity.getString(R.string.reader_tts_stopped))
                    }
                    is MediaNavigator.State.Ready -> {
                        if (playback.playWhenReady) {
                            controller().onExternalPlay()
                        } else {
                            controller().onExternalPause()
                        }
                    }
                    else -> {}
                }
            }
        }

        observeJobs += scope.launch {
            nav.location
                .mapNotNull { it.utteranceLocator }
                .distinctUntilChanged()
                .collect { utteranceLocator ->
                    val decoration = Decoration(
                        id = UTTERANCE_DECORATION_ID,
                        locator = utteranceLocator,
                        style = Decoration.Style.Highlight(tint = UTTERANCE_TINT)
                    )
                    try {
                        navigatorProvider()?.applyDecorations(listOf(decoration), DECORATION_GROUP)
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not apply TTS utterance decoration", e)
                    }
                    onUtterance(utteranceLocator)
                }
        }

        observeJobs += scope.launch {
            nav.location
                .throttleLatest(1.seconds)
                .mapNotNull { it.tokenLocator ?: it.utteranceLocator }
                .distinctUntilChanged()
                .collect { locator ->
                    onFollow(locator)
                    navigatorProvider()?.go(locator, animated = false)
                }
        }
    }

    private companion object {
        const val TAG = "ReaderTts"
        const val DECORATION_GROUP = "leafline-tts"
        const val UTTERANCE_DECORATION_ID = "tts-utterance"
        val UTTERANCE_TINT = 0x55E65100.toInt()
    }
}
