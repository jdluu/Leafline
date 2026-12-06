package com.jdluu.leafline.reader.session

import com.jdluu.leafline.library.data.ReadingSessionRepository
import java.lang.reflect.Proxy
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderIdleTimerTest {

    private val scope = TestScope()
    private val idleAt = mutableListOf<Long>()
    private var activeCount = 0
    private val timer = ReaderIdleTimer(
        scope = scope,
        clock = { scope.currentTime },
        timeoutMillis = 1_000L,
        onIdle = { idleAt += it },
        onActive = { activeCount++ }
    )

    @Test
    fun goesIdleOnceAfterTheTimeoutWithTheLastActivityTime() {
        scope.advanceTimeBy(500L)
        timer.onActivity()
        scope.advanceTimeBy(999L)
        scope.runCurrent()
        assertFalse(timer.isIdle)

        scope.advanceTimeBy(2L)
        scope.runCurrent()
        assertTrue(timer.isIdle)
        assertEquals(listOf(500L), idleAt)

        scope.advanceTimeBy(10_000L)
        scope.runCurrent()
        assertEquals(1, idleAt.size)
    }

    @Test
    fun activityRestartsTheCountdown() {
        timer.onActivity()
        scope.advanceTimeBy(800L)
        timer.onActivity()
        scope.advanceTimeBy(800L)
        scope.runCurrent()
        assertFalse(timer.isIdle)
        assertEquals(0, activeCount)
    }

    @Test
    fun activityAfterIdleWakesTheReaderOnce() {
        timer.onActivity()
        scope.advanceTimeBy(1_001L)
        scope.runCurrent()
        assertTrue(timer.isIdle)

        timer.onActivity()
        timer.onActivity()
        assertFalse(timer.isIdle)
        assertEquals(1, activeCount)
    }

    @Test
    fun stopCancelsTheCountdown() {
        timer.onActivity()
        timer.stop()
        scope.advanceTimeBy(5_000L)
        scope.runCurrent()
        assertFalse(timer.isIdle)
        assertTrue(idleAt.isEmpty())
    }
}

class ReadingSessionRecorderIdleTest {

    /** Nothing is flushed in these tests; the persist job never runs. */
    private val unusedRepository = Proxy.newProxyInstance(
        ReadingSessionRepository::class.java.classLoader,
        arrayOf(ReadingSessionRepository::class.java)
    ) { _, method, _ -> error("unexpected repository call: ${method.name}") } as ReadingSessionRepository

    private var now = 0L
    private val recorder = ReadingSessionRecorder(
        repository = unusedRepository,
        scope = TestScope(),
        clock = { now }
    )

    @Test
    fun idleTimeAfterTheLastTouchIsNotCounted() {
        recorder.startSession("book")
        now = 25 * 60_000L
        // Last touch at 15 minutes; the timer noticed ten minutes later.
        recorder.pause(atMillis = 15 * 60_000L)
        now = 60 * 60_000L

        assertEquals(15 * 60_000L, recorder.currentActiveDurationMillis())
    }

    @Test
    fun aBackdatedPauseNeverGoesBeforeTheResume() {
        recorder.startSession("book")
        now = 5 * 60_000L
        recorder.pause()
        now = 20 * 60_000L
        recorder.resume()
        now = 30 * 60_000L
        recorder.pause(atMillis = 10 * 60_000L)

        assertEquals(5 * 60_000L, recorder.currentActiveDurationMillis())
    }
}
