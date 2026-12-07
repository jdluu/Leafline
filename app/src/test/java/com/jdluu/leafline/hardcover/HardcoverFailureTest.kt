package com.jdluu.leafline.hardcover

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Test

class HardcoverFailureTest {

    @Test
    fun `a 401 means Hardcover did not accept the token`() {
        assertEquals(
            HardcoverFailure.TOKEN_REJECTED,
            hardcoverFailureOf(HardcoverException("Hardcover returned HTTP 401", statusCode = 401))
        )
    }

    @Test
    fun `a 429 means Hardcover is busy`() {
        assertEquals(
            HardcoverFailure.BUSY,
            hardcoverFailureOf(HardcoverException("Hardcover returned HTTP 429", statusCode = 429))
        )
    }

    @Test
    fun `no connection means Hardcover is unreachable, even when wrapped`() {
        assertEquals(HardcoverFailure.UNREACHABLE, hardcoverFailureOf(UnknownHostException("api.hardcover.app")))
        assertEquals(
            HardcoverFailure.UNREACHABLE,
            hardcoverFailureOf(IOException("call failed", SocketTimeoutException("timeout")))
        )
    }

    @Test
    fun `other failures fall through to the caller's sentence`() {
        assertEquals(HardcoverFailure.OTHER, hardcoverFailureOf(HardcoverException("Hardcover returned HTTP 500", statusCode = 500)))
        assertEquals(HardcoverFailure.OTHER, hardcoverFailureOf(IllegalStateException("boom")))
    }
}
