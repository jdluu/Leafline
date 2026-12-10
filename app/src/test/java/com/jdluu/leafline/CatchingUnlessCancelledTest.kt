package com.jdluu.leafline

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatchingUnlessCancelledTest {

    @Test
    fun aValueIsASuccess() {
        assertEquals(Result.success(3), runCatchingUnlessCancelled { 3 })
    }

    @Test
    fun aFailureIsCaught() {
        val result = runCatchingUnlessCancelled { error("broken") }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsRethrown() {
        runCatchingUnlessCancelled { throw CancellationException("gone") }
    }
}
