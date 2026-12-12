package com.jdluu.leafline.reader.session

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeferredCloseTest {

    @Test
    fun closesOnlyAfterTheGracePeriod() = runTest {
        var closed = false
        DeferredClose.schedule(scope = this, close = { closed = true })

        advanceTimeBy(DeferredClose.GRACE_MILLIS - 1)
        runCurrent()
        assertFalse("a fetch still running must find the book open", closed)

        advanceTimeBy(1)
        runCurrent()
        assertTrue(closed)
    }

    @Test
    fun aFailedCloseIsReportedNotThrown() = runTest {
        val failure = IllegalStateException("already closed")
        var reported: Exception? = null
        DeferredClose.schedule(
            scope = this,
            close = { throw failure },
            onError = { reported = it }
        )

        advanceTimeBy(DeferredClose.GRACE_MILLIS)
        runCurrent()

        assertEquals(failure, reported)
    }
}
