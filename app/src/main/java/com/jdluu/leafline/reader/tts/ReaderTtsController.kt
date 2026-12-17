package com.jdluu.leafline.reader.tts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ReaderTtsState {
    IDLE,
    PLAYING,
    PAUSED,
    UNAVAILABLE,
    ERROR;

    val isPlaying: Boolean get() = this == PLAYING
    val isPaused: Boolean get() = this == PAUSED
    val isActive: Boolean get() = this == PLAYING || this == PAUSED
}

interface TtsPlayerAdapter {
    fun play(): Boolean

    fun pause()

    fun stop()

    fun setRate(rate: Float) {}

    fun skipPrevious() {}

    fun skipNext() {}
}

class ReaderTtsController(
    initialState: ReaderTtsState = ReaderTtsState.IDLE,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    private val onPlay: () -> Boolean,
    private val onPause: () -> Unit = {},
    private val onStop: () -> Unit = {},
    private val onSetRate: (Float) -> Unit = {},
    private val onSkipPrevious: () -> Unit = {},
    private val onSkipNext: () -> Unit = {},
    private val onError: (String?) -> Unit = {},
    private val startFailedMessage: String = "Read aloud couldn't start. Try again."
) {
    constructor(
        adapter: TtsPlayerAdapter,
        initialState: ReaderTtsState = ReaderTtsState.IDLE,
        scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
        onError: (String?) -> Unit = {}
    ) : this(
        initialState = initialState,
        scope = scope,
        onPlay = { adapter.play() },
        onPause = { adapter.pause() },
        onStop = { adapter.stop() },
        onSetRate = { adapter.setRate(it) },
        onSkipPrevious = { adapter.skipPrevious() },
        onSkipNext = { adapter.skipNext() },
        onError = onError
    )

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<ReaderTtsState> = _state.asStateFlow()

    private val _lastErrorMessage = MutableStateFlow<String?>(null)
    val lastErrorMessage: StateFlow<String?> = _lastErrorMessage.asStateFlow()

    private val _rate = MutableStateFlow(1.0f)
    val rate: StateFlow<Float> = _rate.asStateFlow()

    private val _sleepState = MutableStateFlow(TtsSleepState())
    val sleepState: StateFlow<TtsSleepState> = _sleepState.asStateFlow()

    private var timerJob: Job? = null

    fun setRate(newRate: Float) {
        val clamped = com.jdluu.leafline.reader.clampTtsRate(newRate)
        if (clamped == _rate.value) return
        _rate.value = clamped
        onSetRate(clamped)
    }

    fun resumesAfterRecreation(changingConfigurations: Boolean): Boolean =
        changingConfigurations && _state.value == ReaderTtsState.PLAYING

    fun play() {
        when (_state.value) {
            ReaderTtsState.UNAVAILABLE -> {
                val message = "Text-to-speech is unavailable"
                _lastErrorMessage.value = message
                onError(message)
            }
            ReaderTtsState.PLAYING -> {
            }
            ReaderTtsState.PAUSED,
            ReaderTtsState.IDLE,
            ReaderTtsState.ERROR -> {
                val success = try {
                    onPlay()
                } catch (e: Exception) {
                    false
                }
                if (success) {
                    _lastErrorMessage.value = null
                    _state.value = ReaderTtsState.PLAYING
                } else {
                    val message = startFailedMessage
                    _lastErrorMessage.value = message
                    _state.value = ReaderTtsState.ERROR
                    onError(message)
                }
            }
        }
    }

    fun pause() {
        if (_state.value == ReaderTtsState.PLAYING) {
            onPause()
            _state.value = ReaderTtsState.PAUSED
        }
    }

    fun stop() {
        if (_state.value != ReaderTtsState.UNAVAILABLE) {
            timerJob?.cancel()
            timerJob = null
            _sleepState.value = TtsSleepState(option = TtsSleepOption.OFF)
            onStop()
            _state.value = ReaderTtsState.IDLE
        }
    }

    fun skipPrevious() {
        if (_state.value.isActive) {
            onSkipPrevious()
        }
    }

    fun skipNext() {
        if (_state.value.isActive) {
            onSkipNext()
        }
    }

    fun setSleepTimer(
        option: TtsSleepOption,
        currentChapterHref: String? = null
    ) {
        timerJob?.cancel()
        timerJob = null

        if (option == TtsSleepOption.OFF) {
            _sleepState.value = TtsSleepState(option = TtsSleepOption.OFF)
            return
        }

        if (option == TtsSleepOption.END_OF_CHAPTER) {
            _sleepState.value = TtsSleepState(
                option = TtsSleepOption.END_OF_CHAPTER,
                targetChapterHref = normalizeChapterHref(currentChapterHref)
            )
            return
        }

        val minutes = option.minutes ?: return
        val totalSeconds = minutes * 60L
        _sleepState.value = TtsSleepState(
            option = option,
            remainingSeconds = totalSeconds
        )

        timerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                delay(1000)
                remaining--
                _sleepState.value = _sleepState.value.copy(remainingSeconds = remaining)
            }
            _sleepState.value = TtsSleepState(option = TtsSleepOption.OFF)
            pause()
        }
    }

    fun cancelSleepTimer() {
        setSleepTimer(TtsSleepOption.OFF)
    }

    fun onLocatorChanged(chapterHref: String?) {
        val current = _sleepState.value
        if (current.option != TtsSleepOption.END_OF_CHAPTER) return

        val normalized = normalizeChapterHref(chapterHref) ?: return
        if (current.targetChapterHref == null) {
            _sleepState.value = current.copy(targetChapterHref = normalized)
        } else if (normalized != current.targetChapterHref) {
            _sleepState.value = TtsSleepState(option = TtsSleepOption.OFF)
            pause()
        }
    }

    fun onEngineError(message: String? = null) {
        if (_state.value != ReaderTtsState.UNAVAILABLE) {
            timerJob?.cancel()
            timerJob = null
            _sleepState.value = TtsSleepState(option = TtsSleepOption.OFF)
            onStop()
            _lastErrorMessage.value = message
            _state.value = ReaderTtsState.ERROR
            onError(message)
        }
    }

    fun onPlaybackEnded() {
        if (_state.value != ReaderTtsState.UNAVAILABLE) {
            timerJob?.cancel()
            timerJob = null
            _sleepState.value = TtsSleepState(option = TtsSleepOption.OFF)
            onStop()
            _state.value = ReaderTtsState.IDLE
        }
    }

    fun onExternalPause() {
        if (_state.value == ReaderTtsState.PLAYING) {
            _state.value = ReaderTtsState.PAUSED
        }
    }

    fun onExternalPlay() {
        if (_state.value == ReaderTtsState.PAUSED || _state.value == ReaderTtsState.IDLE) {
            _state.value = ReaderTtsState.PLAYING
        }
    }
}
