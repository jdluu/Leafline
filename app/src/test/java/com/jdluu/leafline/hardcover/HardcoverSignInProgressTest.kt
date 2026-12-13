package com.jdluu.leafline.hardcover

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HardcoverSignInProgressTest {

    @After
    fun tearDown() = HardcoverSignInProgress.clear()

    @Test
    fun comingBackWithoutAReplySaysSo() {
        HardcoverSignInProgress.started()
        HardcoverSignInProgress.returnedWithoutReply()

        assertEquals(HardcoverSignIn.NoReply, HardcoverSignInProgress.state.value)
    }

    @Test
    fun aRedirectOnItsWayIsNotCalledMissing() {
        HardcoverSignInProgress.started()
        HardcoverSignInProgress.redirectReceived()
        HardcoverSignInProgress.returnedWithoutReply()

        assertEquals(HardcoverSignIn.Finishing, HardcoverSignInProgress.state.value)
    }

    @Test
    fun aFinishedSignInIsNotOverwrittenByTheResume() {
        HardcoverSignInProgress.started()
        HardcoverSignInProgress.redirectReceived()
        HardcoverSignInProgress.connected(userId = 42)
        HardcoverSignInProgress.returnedWithoutReply()

        assertEquals(HardcoverSignIn.Connected(42), HardcoverSignInProgress.state.value)
    }

    @Test
    fun resumingWithNoSignInStartedReportsNothing() {
        HardcoverSignInProgress.returnedWithoutReply()

        assertNull(HardcoverSignInProgress.state.value)
    }

    @Test
    fun aFailureCarriesItsSentence() {
        HardcoverSignInProgress.started()
        HardcoverSignInProgress.failed("Hardcover didn't let Leafline connect. Try connecting again.")

        assertEquals(
            HardcoverSignIn.Failed("Hardcover didn't let Leafline connect. Try connecting again."),
            HardcoverSignInProgress.state.value
        )
    }
}
