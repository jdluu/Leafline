package com.jdluu.leafline.reader.session

import com.jdluu.leafline.library.data.ReadingSessionRepository
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class ReadingSessionRecorderPaceTest {

    /** Pace never touches storage; any repository call fails the test. */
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
    fun pageTurnsCountButJumpsDoNot() {
        recorder.startSession("book", initialProgression = 0.10)
        recorder.updateLocation(null, 0.11)
        recorder.updateLocation(null, 0.12)
        recorder.updateLocation(null, 0.50) // jump through the contents
        recorder.updateLocation(null, 0.51)
        recorder.updateLocation(null, 0.40) // jump back
        now = 10 * 60_000L

        val pace = recorder.currentPace()

        assertEquals(3.0, pace.progressPercent, 1e-9)
        assertEquals(10 * 60_000L, pace.activeMillis)
    }

    @Test
    fun newSessionStartsWithNoPace() {
        recorder.startSession("a", initialProgression = 0.1)
        recorder.updateLocation(null, 0.12)
        recorder.startSession("b", initialProgression = 0.5)

        assertEquals(0.0, recorder.currentPace().progressPercent, 1e-9)
    }
}
